#Requires -Version 5.1
[CmdletBinding()]
param(
    [ValidateSet('Remaining', 'FirstCreateTimeout', 'WorkerCrash', 'DatabaseWriteRecovery', 'BrowserWrites')][string]$Case = 'Remaining',
    [ValidatePattern('^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,63}$')][string]$Version = 'local-v1',
    [ValidateRange(1024, 65535)][int]$WebPort = 28091,
    [ValidateRange(1024, 65535)][int]$WireMockPort = 29090,
    [ValidateRange(1024, 65535)][int]$DebugPort = 25005,
    [switch]$PauseForScreenshots,
    [ValidateRange(0, 900)][int]$ReviewSeconds = 0
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$caseIds = [ordered]@{
    WorkerCrash = 'failure-injection/F04-CRASH'
    DatabaseWriteRecovery = 'failure-injection/FI-DB-WRITE'
    BrowserWrites = 'system/SYS-BROWSER-WRITES'
    FirstCreateTimeout = 'failure-injection/F01-CREATE-LIVE'
}
if ($Case -ne 'FirstCreateTimeout' -and ($PauseForScreenshots -or $ReviewSeconds)) {
    throw 'Manual review is available only for FirstCreateTimeout. The remaining suites collect evidence automatically.'
}
if ($Case -eq 'Remaining') {
    # Use separate processes so one suite's failure or Compose environment cannot interrupt the next.
    $powershell = Join-Path $env:SystemRoot 'System32/WindowsPowerShell/v1.0/powershell.exe'
    $batchEncoding = [Console]::OutputEncoding
    try {
        [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
        $outcomes = foreach ($suite in 'WorkerCrash','DatabaseWriteRecovery','BrowserWrites') {
            try {
                & $powershell -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $PSCommandPath `
                    -Case $suite -Version $Version -WebPort $WebPort -WireMockPort $WireMockPort -DebugPort $DebugPort | Out-Host
                $suiteExit = $LASTEXITCODE
            } catch {
                $suiteExit = 1
                Write-Warning "$suite could not start: $($_.Exception.Message)"
            }
            [pscustomobject]@{
                Case = $suite
                ExitCode = $suiteExit
                Evidence = "results/$($caseIds[$suite])/latest/summary.json"
            }
        }
    } finally { [Console]::OutputEncoding = $batchEncoding }
    $outcomes | Format-Table -AutoSize | Out-Host
    if (@($outcomes | Where-Object ExitCode -ne 0).Count) { exit 1 }
    exit 0
}

$utf8 = [System.Text.UTF8Encoding]::new($false)
$run = 'acceptance-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + "-$PID"
$casePath = $caseIds[$Case]
$caseId = Split-Path -Leaf $casePath
$resultKey = "$casePath/latest"
$resultTool = Join-Path $repo 'scripts/test_result_paths.py'
$evidence = Join-Path $repo "results/$resultKey"
$evidenceActive = $false
$lab = Join-Path $repo ".local/$run"
$project = "hb-$run"
$compose = @()
$startupAttempted = $false
$mappingId = $null
$savedComposeEnvironment = @{}
$adminUrl = "http://127.0.0.1:$WireMockPort/__admin"
$origin = "http://localhost:$WebPort"
$loginUrl = "$origin/login/customer"
$reviewOrders = [Collections.Generic.List[object]]::new()
$workerProbe = $null
$previousConsoleEncoding = [Console]::OutputEncoding

function Save-Text($Path, $Text) {
    [IO.File]::WriteAllText($Path, ($Text -join [Environment]::NewLine) + [Environment]::NewLine, $utf8)
}

function Save-Json($Path, $Value) {
    Save-Text $Path (ConvertTo-Json -InputObject $Value -Depth 8)
}

function New-TestSecret {
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    ([BitConverter]::ToString($bytes) -replace '-', '').ToLowerInvariant()
}

function Invoke-FaultDocker {
    param([string[]]$Arguments, [string]$Log, [string]$InputText)

    # Windows PowerShell can turn native stderr into an error record even with a zero exit code.
    $ErrorActionPreference = 'Continue'
    if ($PSBoundParameters.ContainsKey('InputText')) {
        $output = @($InputText | & docker @Arguments 2>&1 | ForEach-Object { $_.ToString() })
    } elseif ($Log) {
        $output = @(& docker @Arguments 2>&1 | ForEach-Object {
            $line = $_.ToString()
            Write-Host $line
            $line
        })
    } else {
        $output = @(& docker @Arguments 2>&1 | ForEach-Object { $_.ToString() })
    }
    $exitCode = $LASTEXITCODE
    if ($Log) { Save-Text $Log $output }
    if ($exitCode -ne 0) {
        throw "Docker command failed (exit $exitCode): $($output -join [Environment]::NewLine)"
    }
    if (-not $Log) { $output }
}

function New-FaultConfig {
    $settings = [ordered]@{
        APP_VERSION = $Version
        WEB_PORT = $WebPort
        DEMO_DATA_ENABLED = 'false'
        SESSION_COOKIE_SECURE = 'false'
        MYSQL_ROOT_PASSWORD = (New-TestSecret)
        MYSQL_PASSWORD = (New-TestSecret)
        BOOTSTRAP_ADMIN_EMAIL = 'acceptance-admin@example.test'
        BOOTSTRAP_ADMIN_PASSWORD = 'Aa9!' + (New-TestSecret)
        WIREMOCK_CALLBACK_SECRET = (New-TestSecret)
        WIREMOCK_CALLBACK_PREVIOUS_SECRET = ''
        WALLET_PIN_PEPPER = (New-TestSecret)
        WALLET_PIN_PREVIOUS_PEPPER = ''
        TRUSTED_EDGE_SECRET = (New-TestSecret)
        MAIL_HOST = 'disabled.invalid'
        MAIL_FROM = 'acceptance@example.test'
        MAIL_USERNAME = 'acceptance@example.test'
        MAIL_PASSWORD = 'unused'
    }
    # Compose gives process environment variables precedence over --env-file.
    foreach ($name in $settings.Keys) {
        $previous = [Environment]::GetEnvironmentVariable($name)
        if ($null -ne $previous) {
            $savedComposeEnvironment[$name] = $previous
            [Environment]::SetEnvironmentVariable($name, $null)
        }
    }
    Save-Text (Join-Path $lab 'fault.env') @($settings.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" })
    $script:labAdminPassword = $settings.BOOTSTRAP_ADMIN_PASSWORD

    $jobs = 'false'
    $jobDelay = 3600000
    $debug = ''
    if ($Case -eq 'BrowserWrites') { $jobs = 'true'; $jobDelay = 1000 }
    if ($Case -eq 'WorkerCrash') {
        $jobs = 'true'
        $debug = @"
      JAVA_TOOL_OPTIONS: "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
    ports:
      - "127.0.0.1:${DebugPort}:5005"
"@
    }
    # Use log mail and expose journal/debug ports only on the loopback interface of this lab.
    Save-Text (Join-Path $lab 'fault.yaml') @"
services:
  backend:
    restart: "no"
    environment:
      EMAIL_MODE: log
      JOBS_ENABLED: "$jobs"
      BOOKING_JOB_DELAY_MS: "$jobDelay"
$debug
  wiremock:
    command:
      - --global-response-templating
      - --permitted-system-keys
      - CALLBACK_ORIGIN
      - --proxy-timeout
      - "8000"
      - --disable-request-logging
    ports:
      - "127.0.0.1:${WireMockPort}:8080"
"@
}

function Read-FaultSql($Sql) {
    Invoke-FaultDocker -Arguments ($compose + @('exec','-T','mysql','sh','-c',
        'MYSQL_PWD=$MYSQL_PASSWORD mysql --default-character-set=utf8mb4 -N -B --raw -uholiday_booking holiday_booking')) -InputText $Sql
}

function Invoke-LabApi {
    param([string]$Path, [string]$Method = 'GET', [hashtable]$Body, [switch]$Idempotent,
        [string]$Key, $CachedCsrf, [int[]]$ExpectedError = @())

    $headers = @{ Accept = 'application/json' }
    if ($Method -ne 'GET') {
        $csrf = if ($CachedCsrf) { $CachedCsrf } else { Invoke-LabApi '/auth/csrf' }
        $headers[$csrf.headerName] = $csrf.token
    }
    if ($Idempotent) { $headers['Idempotency-Key'] = [guid]::NewGuid().ToString() }
    if ($Key) { $headers['Idempotency-Key'] = $Key }
    $request = @{
        Uri = "$origin/api/v1$Path"; Method = $Method; Headers = $headers; WebSession = $session
        UseBasicParsing = $true; TimeoutSec = 20; ErrorAction = 'Stop'
    }
    if ($PSBoundParameters.ContainsKey('Body')) {
        $request.ContentType = 'application/json'
        $request.Body = ConvertTo-Json $Body -Depth 8 -Compress
    }
    $timer = [Diagnostics.Stopwatch]::StartNew()
    $entry = [ordered]@{ utc = [DateTime]::UtcNow.ToString('o'); method = $Method; path = $Path }
    try {
        $response = Invoke-WebRequest @request
        $entry.httpStatus = [int]$response.StatusCode
        $payload = $response.Content | ConvertFrom-Json
        $entry.traceId = $payload.traceId
        if ($ExpectedError.Count) { throw [IO.InvalidDataException]::new("Unexpected HTTP success for $Method $Path. Expected $($ExpectedError -join '/').") }
        $payload.data
    } catch {
        if ($_.Exception -is [IO.InvalidDataException]) { throw }
        $entry.httpStatus = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { $null }
        try { $errorBody = $_.ErrorDetails.Message | ConvertFrom-Json -ErrorAction Stop } catch { $errorBody = $null }
        $entry.errorCode = $errorBody.code
        $entry.traceId = $errorBody.traceId
        if ($ExpectedError -contains $entry.httpStatus) { return [pscustomobject]$entry }
        if ($ExpectedError.Count -and $null -ne $entry.httpStatus) {
            throw [IO.InvalidDataException]::new("Unexpected HTTP $($entry.httpStatus) for $Method $Path. Expected $($ExpectedError -join '/').")
        }
        throw "Lab API $Method $Path failed. HTTP='$($entry.httpStatus)' code='$($entry.errorCode)' trace='$($entry.traceId)'."
    } finally {
        $entry.durationMs = $timer.ElapsedMilliseconds
        $line = ConvertTo-Json $entry -Compress
        [IO.File]::AppendAllText((Join-Path $evidence 'http-actions.jsonl'), $line + [Environment]::NewLine, $utf8)
    }
}

function Initialize-LabCustomer {
    $script:session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $script:customerEmail = "fault-$run@example.test"
    $script:customerPassword = 'Aa9!' + (New-TestSecret)
    $random = (New-TestSecret).Substring(0,8)
    $script:walletPin = ([int]([Convert]::ToUInt32($random,16) % 1000000)).ToString('D6')
    [void](Invoke-LabApi '/auth/register' -Method POST -Body @{
        email = $customerEmail; password = $customerPassword; displayName = 'Fault acceptance customer'
    })
    $identity = Invoke-LabApi '/auth/login' -Method POST -Body @{
        email = $customerEmail; password = $customerPassword; portalRole = 'CUSTOMER'
    }
    Assert-Observed ($identity.role -eq 'CUSTOMER') 'The synthetic account did not log in as a customer.'
    $wallet = Invoke-LabApi '/sandbox/wallet/setup' -Method POST -Body @{
        loginPassword = $customerPassword; pin = $walletPin; confirmation = $walletPin
    }
    Assert-Observed ($wallet.configured -and [decimal]$wallet.balance -eq 0) 'Initial PIN setup did not return an empty configured wallet.'
    $wallet = Invoke-LabApi '/sandbox/wallet/credits' -Method POST -Idempotent -Body @{ amount = '10000.00'; pin = $walletPin }
    Assert-Observed ([decimal]$wallet.balance -eq 10000) 'Unexpected synthetic wallet balance after funding.'
}

function New-LabQuote($DaysAhead) {
    $hotelZone = [TimeZoneInfo]::FindSystemTimeZoneById('China Standard Time')
    $today = [TimeZoneInfo]::ConvertTimeFromUtc([DateTime]::UtcNow, $hotelZone).Date
    $checkIn = $today.AddDays($DaysAhead).ToString('yyyy-MM-dd')
    $checkOut = $today.AddDays($DaysAhead + 1).ToString('yyyy-MM-dd')
    $available = @(Invoke-LabApi "/availability?checkIn=$checkIn&checkOut=$checkOut&guestsPerRoom=2&rooms=1" |
        Where-Object availableRooms -gt 0)
    if ($available.Count -eq 0) { throw "No synthetic rooms available on $checkIn after seeding." }
    $roomType = $available[0].roomType.id
    $quote = Invoke-LabApi '/quotes' -Method POST -Body @{
        checkIn = $checkIn; checkOut = $checkOut
        rooms = @(@{ roomTypeId = $roomType; rooms = 1; guestsPerRoom = 2 })
    }
    [pscustomobject]@{ id = $quote.id; amount = $quote.totalAmount; roomTypeId = $roomType; checkIn = $checkIn; checkOut = $checkOut }
}

function New-LabBooking($Tag, $DaysAhead) {
    $quote = New-LabQuote $DaysAhead
    $booking = Invoke-LabApi '/bookings' -Method POST -Idempotent -Body @{
        quoteId = $quote.id; contactName = 'Fault acceptance customer'; contactEmail = $customerEmail; contactPhone = '13800000000'
    }
    Assert-Observed ($booking.status -eq 'PENDING_PAYMENT' -and $booking.totalAmount -eq $quote.amount -and $booking.paymentOrderId) `
        'The new booking did not preserve the quote and pending payment state.'
    Save-Json (Join-Path $evidence "$Tag-booking-input.json") ([ordered]@{
        roomTypeId = $quote.roomTypeId; checkIn = $quote.checkIn; checkOut = $quote.checkOut; rooms = 1; guestsPerRoom = 2
        quoteId = $quote.id; bookingId = $booking.id; orderId = $booking.paymentOrderId; amount = $quote.amount
    })
    $booking
}

function Start-LabPayment($Order) {
    $payment = Invoke-LabApi "/payment-orders/$($Order.id)/attempts" -Method POST -Idempotent -Body @{
        amount = [string]$Order.amount; method = 'Alipay'
    }
    $attempts = @($payment.attempts | Where-Object { $null -ne $_ })
    Assert-Observed ($attempts.Count -eq 1) 'The API did not return one payment attempt.'
    $attempt = $attempts[0]
    Assert-Observed ($attempt.provider -eq 'WIREMOCK' -and
        [long]$attempt.id -gt 0 -and $attempt.outTradeNo -match '^[A-Za-z0-9_-]{1,64}$') 'The API did not return one identifiable WireMock payment attempt.'
    $attempt
}

function Get-TradeSnapshot($Trade, $File) {
    $rows = @(Read-FaultSql @"
SELECT JSON_OBJECT(
  'observedUtc', UTC_TIMESTAMP(6), 'trade', a.out_trade_no, 'orderId', p.id, 'bookingId', b.id,
  'attemptId', a.id, 'amount', p.amount, 'payment', p.status, 'attempt', a.status, 'channel', m.state,
  'booking', b.status, 'event', e.state, 'deliveries', e.attempts, 'leaseUntil', e.lease_until,
  'walletBalance', w.balance,
  'debits', (SELECT COUNT(*) FROM sandbox_wallet_entry WHERE reference_no=CONCAT('PAYMENT:',a.out_trade_no) AND kind='PAYMENT'),
  'netDebit', (SELECT COALESCE(SUM(amount),0) FROM sandbox_wallet_entry WHERE reference_no=CONCAT('PAYMENT:',a.out_trade_no) AND kind='PAYMENT'),
  'attemptCount', (SELECT COUNT(*) FROM payment_attempt WHERE payment_order_id=p.id),
  'heldNights', (SELECT COUNT(*) FROM room_night WHERE booking_id=b.id AND state='HELD'),
  'bookedNights', (SELECT COUNT(*) FROM room_night WHERE booking_id=b.id AND state='BOOKED'),
  'notificationCount', (SELECT COUNT(*) FROM notification_task WHERE booking_id=b.id))
FROM payment_attempt a JOIN payment_order p ON p.id=a.payment_order_id
JOIN booking b ON b.id=p.booking_id LEFT JOIN mock_payment m ON m.out_trade_no=a.out_trade_no
LEFT JOIN sandbox_payment_event e ON e.out_trade_no=a.out_trade_no
LEFT JOIN sandbox_wallet w ON w.user_id=p.user_id WHERE a.out_trade_no='$Trade';
"@)
    Save-Text (Join-Path $evidence $File) $rows
    if ($rows.Count -ne 1) { throw "Trade $Trade was not found as a booking payment in this lab." }
    $snapshot = $rows[0] | ConvertFrom-Json
    if ([long]$snapshot.attemptId -lt 1) { throw "The database snapshot for trade $Trade has no payment attempt ID." }
    $snapshot
}

function Get-WireMockJournal($Trade) {
    $journal = Invoke-RestMethod "$adminUrl/requests" -TimeoutSec 8
    foreach ($item in $journal.requests) {
        $request = $item.request
        if ($request.url -notin '/channel/create','/channel/query','/api/v1/payment-callbacks/wiremock') { continue }
        try { $body = $request.body | ConvertFrom-Json -ErrorAction Stop } catch { continue }
        if ($body.outTradeNo -ne $Trade) { continue }
        $stub = $item.stubMapping.id
        if (-not $stub) { $stub = $item.mapping.id }
        [pscustomobject]@{
            url = $request.url
            trade = $Trade
            loggedDate = $request.loggedDateString
            mappingId = $stub
            httpStatus = $item.response.status
            timing = $item.timing
        }
    }
}

function Assert-Observed($Condition, $Message) {
    if (-not $Condition) { throw [System.IO.InvalidDataException]::new($Message) }
}

function Assert-PaidOnce($State) {
    Assert-Observed ($State.payment -eq 'SUCCEEDED' -and $State.booking -eq 'CONFIRMED' -and
        $State.attempt -eq 'SUCCEEDED' -and $State.channel -eq 'PAID' -and $State.attemptCount -eq 1 -and
        $State.debits -eq 1 -and [decimal]$State.netDebit -eq -[decimal]$State.amount -and
        $State.heldNights -eq 0 -and $State.bookedNights -gt 0) 'Payment, booking, inventory or debit did not reconcile exactly once.'
}

function Save-PublicOutcome($State, $Tag) {
    $payment = Invoke-LabApi "/payment-orders/$($State.orderId)"
    $booking = Invoke-LabApi "/bookings/$($State.bookingId)"
    $wallet = Invoke-LabApi '/sandbox/wallet'
    Save-Json (Join-Path $evidence "$Tag-public-outcome.json") ([ordered]@{
        orderId = $payment.id; paymentStatus = $payment.status; trade = $State.trade
        bookingId = $booking.id; bookingStatus = $booking.status; walletBalance = $wallet.balance
    })
    Assert-Observed ($payment.status -eq 'SUCCEEDED' -and $booking.status -eq 'CONFIRMED' -and
        [decimal]$wallet.balance -eq [decimal]$State.walletBalance) 'The public API disagrees with the persisted payment, booking or wallet.'
    $reviewOrders.Add($State)
}

function Wait-EvidenceScreenshot($Name, $State, $Caption) {
    if (-not $PauseForScreenshots) { return }
    $pausedAt = [DateTime]::UtcNow.ToString('o')
    $file = Join-Path $evidence "$Name.png"
    Write-Host $Caption
    Write-Host "Login: $loginUrl"
    Write-Host "Synthetic email: $customerEmail"
    Write-Host "Synthetic password: $customerPassword"
    Write-Host "Payment: $origin/customer/payments/$($State.orderId)"
    Write-Host "Booking: $origin/customer/bookings/$($State.bookingId)"
    Write-Host "Save the optional PNG: $file"
    [void](Read-Host 'After taking the screenshot, press Enter to continue automation')

    $image = Get-Item -LiteralPath $file -ErrorAction SilentlyContinue
    $saved = $image -and $image.Length -gt 0
    $record = [ordered]@{
        checkpoint = $Name; trade = $State.trade; orderId = $State.orderId
        pausedUtc = $pausedAt; resumedUtc = [DateTime]::UtcNow.ToString('o')
        screenshot = if ($saved) { $image.Name } else { $null }
        sha256 = if ($saved) { (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash } else { $null }
    }
    [IO.File]::AppendAllText((Join-Path $evidence 'screenshot-checkpoints.jsonl'),
        (ConvertTo-Json $record -Compress) + [Environment]::NewLine, $utf8)
    if (-not $saved) { Write-Warning "No PNG found for $Name; continuing with automatic evidence." }
}

function Test-FirstCreateTimeout {
    Write-Host 'Creating the first-timeout booking and starting the delayed channel request.'
    $booking = New-LabBooking 'first-create' 14
    $order = Invoke-LabApi "/payment-orders/$($booking.paymentOrderId)"
    Assert-Observed ($order.status -eq 'PENDING' -and @($order.attempts | Where-Object { $null -ne $_ }).Count -eq 0) `
        'The first-create experiment requires a pending order without any payment attempts.'

    $script:mappingId = [guid]::NewGuid().ToString()
    $mapping = @{
        id = $mappingId
        priority = 1
        request = @{ method = 'POST'; urlPath = '/channel/create' }
        response = @{
            status = 200
            fixedDelayMilliseconds = 15000
            headers = @{ 'Content-Type' = 'application/json' }
            jsonBody = @{
                operation = 'create'
                outTradeNo = '{{jsonPath request.body ''$.outTradeNo''}}'
                decision = 'ACCEPTED'
            }
            transformers = @('response-template')
        }
    }
    Save-Json (Join-Path $evidence 'create-delay-mapping.json') $mapping
    Invoke-RestMethod "$adminUrl/mappings" -Method Post -ContentType 'application/json' `
        -Body (ConvertTo-Json $mapping -Depth 5) -TimeoutSec 8 | Out-Null

    $initial = Start-LabPayment $order
    $trade = $initial.outTradeNo
    $timedOut = Get-TradeSnapshot $trade 'after-first-timeout.json'
    Assert-Observed ([long]$initial.id -eq [long]$timedOut.attemptId -and $initial.status -eq 'UNKNOWN') `
        'The start API and database did not return the same UNKNOWN attempt.'
    $logPrefix = "Payment channel deferred attempt=$($timedOut.attemptId) reason="
    $messages = @(Invoke-FaultDocker -Arguments ($compose + @('logs','--no-color','backend')) |
        Select-String -SimpleMatch $logPrefix |
        ForEach-Object { $_.Line })
    Save-Text (Join-Path $evidence 'backend-timeout.log') $messages

    $deadline = (Get-Date).AddSeconds(25)
    do {
        $first = @(Get-WireMockJournal $trade | Where-Object url -eq '/channel/create')
        if ($first.Count -gt 1 -or ($first.Count -eq 1 -and $null -ne $first[0].timing.addedDelay)) { break }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    Save-Json (Join-Path $evidence 'wiremock-first-create.json') $first
    if ($first.Count -ne 1 -or $first[0].mappingId -ne $mappingId) {
        throw 'The journal did not capture exactly one initial create request matching the delay mapping.'
    }
    if ($first[0].timing.addedDelay -ne $mapping.response.fixedDelayMilliseconds) {
        throw "The WireMock journal did not record the configured delay for trade $trade. See wiremock-first-create.json."
    }
    Assert-Observed ($timedOut.attempt -eq 'UNKNOWN' -and $timedOut.payment -eq 'PENDING' -and
        $timedOut.booking -eq 'PENDING_PAYMENT') "Expected UNKNOWN attempt, PENDING payment and PENDING_PAYMENT booking. Observed $($timedOut.attempt), $($timedOut.payment), $($timedOut.booking)."
    Assert-Observed ($null -eq $timedOut.channel -and $timedOut.attemptCount -eq 1 -and
        $timedOut.debits -eq 0 -and $timedOut.heldNights -gt 0) "Expected no channel row, one attempt, no debits and held nights. Observed channel='$($timedOut.channel)', attempts=$($timedOut.attemptCount), debits=$($timedOut.debits), held nights=$($timedOut.heldNights)."
    if ($messages.Count -eq 0) {
        throw "The trade is recoverable, but no gateway warning was found for attempt $($timedOut.attemptId). See backend-timeout.log."
    }
    Assert-Observed (@($messages | Select-String -SimpleMatch "${logPrefix}UNAVAILABLE").Count -gt 0) `
        "Expected gateway reason UNAVAILABLE for attempt $($timedOut.attemptId). See backend-timeout.log."
    Invoke-RestMethod "$adminUrl/mappings/$mappingId" -Method Delete -TimeoutSec 8 | Out-Null
    $left = @((Invoke-RestMethod "$adminUrl/mappings" -TimeoutSec 8).mappings | Where-Object id -eq $mappingId)
    Save-Text (Join-Path $evidence 'remaining-test-mappings.txt') $left.Count
    Assert-Observed ($left.Count -eq 0) 'The delay mapping is still installed.'
    $script:mappingId = $null

    Wait-EvidenceScreenshot 'f01-unknown' $timedOut 'First request timed out. View the payment without clicking Query payment result or Authorize.'
    if ($PauseForScreenshots -and $order.expiresAt -and [DateTimeOffset]::UtcNow -ge [DateTimeOffset]::Parse($order.expiresAt)) {
        throw 'The order expired during the screenshot pause. Start a new run and resume while it is payable.'
    }
    Write-Host "Observed timeout on $trade. Recovering the same payment attempt."
    [void](Invoke-LabApi "/payment-orders/$($order.id)/refresh" -Method POST)
    $recovered = Get-TradeSnapshot $trade 'after-refresh.json'
    Assert-Observed ($recovered.orderId -eq $timedOut.orderId -and $recovered.attemptId -eq $timedOut.attemptId -and
        $recovered.trade -eq $timedOut.trade -and $recovered.attemptCount -eq 1 -and $recovered.channel -eq 'PENDING' -and
        $recovered.debits -eq 0) 'Refresh did not recover the same attempt without debiting the wallet.'

    [void](Invoke-LabApi "/sandbox/payment-attempts/$($initial.id)/authorize" -Method POST -Body @{ pin = $walletPin })
    [void](Invoke-LabApi "/payment-orders/$($order.id)/refresh" -Method POST)
    [void](Invoke-LabApi "/payment-orders/$($order.id)/refresh" -Method POST)
    $paid = Get-TradeSnapshot $trade 'after-payment.json'
    Save-Json (Join-Path $evidence 'wiremock-recovery.json') @(Get-WireMockJournal $trade)
    Assert-PaidOnce $paid
    Assert-Observed ([decimal]$paid.walletBalance -eq ([decimal]$timedOut.walletBalance - [decimal]$paid.amount)) 'Wallet balance did not decrease by exactly the order amount.'
    Save-PublicOutcome $paid 'first-create'
    Wait-EvidenceScreenshot 'f01-recovered' $paid 'Recovery succeeded. Capture the confirmed payment and booking.'
}

function Wait-WorkerArtifact($Process, $Path, $Seconds) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Path -LiteralPath $Path) { return }
        if ($Process.HasExited) { throw "Worker probe exited ($($Process.ExitCode)) before writing $([IO.Path]::GetFileName($Path)). See the probe stderr log." }
        Start-Sleep -Milliseconds 250
    }
    throw "Timed out waiting for $([IO.Path]::GetFileName($Path)). See the worker probe logs."
}

function Resolve-WorkerJava {
    # Start-Process requires one executable path. PATH can contain multiple Java installations.
    $compiler = Get-Command javac.exe -CommandType Application -All -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path (Split-Path -Parent $_.Source) 'java.exe') -PathType Leaf } |
        Select-Object -First 1
    if (-not $compiler) { throw 'A JDK with javac.exe and java.exe in the same bin directory is required for the worker probe.' }
    Join-Path (Split-Path -Parent $compiler.Source) 'java.exe'
}

function Test-WorkerCrash {
    $source = Join-Path $repo 'backend/src/main/java/com/holidaybooking/backend/payment/infrastructure/SandboxEventDispatcher.java'
    $lineA = (Select-String -Path $source -SimpleMatch 'boolean success = false;').LineNumber
    $lineB = (Select-String -Path $source -SimpleMatch 'String state = success ?').LineNumber
    if (-not $lineA -or -not $lineB) { throw 'Could not locate both frame boundaries in the matching worker source.' }
    $breakpoints = [ordered]@{ A = $lineA; B = $lineB }
    Save-Json (Join-Path $evidence 'breakpoints.json') $breakpoints
    $java = Resolve-WorkerJava
    $probeSource = Join-Path $repo 'scripts/FaultWorkerBreakpoint.java'
    $deadline = (Get-Date).AddSeconds(90)
    do {
        $queued = Read-FaultSql "SELECT COUNT(*) FROM sandbox_payment_event WHERE state IN ('READY','SENDING');"
        if ($queued -eq '0') { break }
        Start-Sleep -Seconds 3
    } while ((Get-Date) -lt $deadline)
    if ($queued -ne '0') { throw 'Demo events are still queued. The exact breakpoint test cannot start.' }

    $proofResults = @()
    foreach ($phase in $breakpoints.Keys) {
        Write-Host "Phase $phase. Creating a new payment and arming the exact worker breakpoint."
        $daysAhead = if ($phase -eq 'A') { 14 } else { 16 }
        $booking = New-LabBooking $phase $daysAhead
        $order = Invoke-LabApi "/payment-orders/$($booking.paymentOrderId)"
        $attempt = Start-LabPayment $order
        $trade = $attempt.outTradeNo
        $before = Get-TradeSnapshot $trade "$phase-before-authorize.json"
        if ($before.payment -ne 'PENDING' -or $before.channel -ne 'PENDING' -or
            $before.debits -ne 0 -or $null -ne $before.event) { throw 'Choose an unsubmitted payment attempt.' }

        $armedPath = Join-Path $evidence "$phase-breakpoint-armed.txt"
        $hitPath = Join-Path $evidence "$phase-breakpoint.txt"
        $probeArgs = @('--add-modules','jdk.jdi',"`"$probeSource`"",$DebugPort,$breakpoints[$phase],$phase,$trade,
            "`"$armedPath`"","`"$hitPath`"")
        $script:workerProbe = Start-Process -FilePath $java -ArgumentList $probeArgs -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput (Join-Path $evidence "$phase-probe-stdout.log") `
            -RedirectStandardError (Join-Path $evidence "$phase-probe-stderr.log")
        Wait-WorkerArtifact $workerProbe $armedPath 30
        [void](Invoke-LabApi "/sandbox/payment-attempts/$($attempt.id)/authorize" -Method POST -Body @{ pin = $walletPin })
        Wait-WorkerArtifact $workerProbe $hitPath 45
        $hit = Get-Content -LiteralPath $hitPath
        if ($hit -notcontains "trade=$trade" -or $hit -notcontains 'workerSuspended=true' -or $workerProbe.HasExited) {
            throw 'The probe did not leave the worker suspended for the selected trade.'
        }
        if ($phase -eq 'B' -and $hit -notcontains 'success=true') { throw 'The Phase B callback had not returned HTTP 204.' }

        $paused = Get-TradeSnapshot $trade "$phase-before-kill.json"
        $entries = @(Get-WireMockJournal $trade)
        Save-Json (Join-Path $evidence "$phase-wiremock-before-kill.json") $entries
        $callbacks = @($entries | Where-Object url -eq '/api/v1/payment-callbacks/wiremock')
        if ($paused.event -ne 'SENDING' -or $paused.deliveries -ne 1 -or -not $paused.leaseUntil) {
            throw 'The target event is not stopped in the first claimed lease window.'
        }
        if ($phase -eq 'A') {
            if ($callbacks.Count) { throw 'A callback already ran. Phase A must pause before posting it.' }
            Assert-Observed ($paused.payment -eq 'PENDING' -and $paused.booking -eq 'PENDING_PAYMENT' -and
                $paused.channel -eq 'PAID' -and $paused.debits -eq 1) 'Phase A did not preserve the committed debit and pending booking.'
        } else {
            if ($callbacks.Count -ne 1 -or $callbacks[0].httpStatus -ne 204) {
                throw 'Phase B requires exactly one callback that returned HTTP 204 before the crash.'
            }
            Assert-PaidOnce $paused
        }

        # Restart only this disposable backend after proving the intended fault window.
        $backend = Invoke-FaultDocker -Arguments ($compose + @('ps','-q','backend'))
        if (-not $backend -or @($backend).Count -ne 1) { throw 'The isolated backend container was not found.' }
        Assert-Observed (-not $workerProbe.HasExited) 'The probe exited before the backend was killed.'
        Save-Text (Join-Path $evidence "$phase-kill-utc.txt") ([DateTime]::UtcNow.ToString('o'))
        Invoke-FaultDocker -Arguments @('kill','--signal','KILL',$backend) -Log (Join-Path $evidence "$phase-kill.log")
        $exit = Invoke-FaultDocker -Arguments @('inspect','--format','{{.State.ExitCode}} {{.State.OOMKilled}} {{.State.FinishedAt}}',$backend)
        Save-Text (Join-Path $evidence "$phase-exit-state.txt") $exit
        Assert-Observed ($exit -match '^137 false ') 'The backend did not stop with the expected hard-kill exit.'
        # Docker confirms the hard kill. A host JDWP socket can linger after the container exits.
        $probeExited = $workerProbe.WaitForExit(10000)
        $probeExitCode = if ($probeExited) { $workerProbe.ExitCode } else { $null }
        Save-Json (Join-Path $evidence "$phase-probe-after-kill.json") ([ordered]@{
            exitedWithinTenSeconds = $probeExited; exitCode = $probeExitCode; dockerExit = $exit
        })
        if (-not $probeExited) {
            try { $workerProbe.Kill() }
            catch { if (-not $workerProbe.HasExited) { throw } }
            if (-not $workerProbe.WaitForExit(5000)) { throw 'The local debugger process could not be stopped.' }
        }
        $script:workerProbe = $null
        [void](Get-TradeSnapshot $trade "$phase-while-stopped.json")

        Write-Host 'Restarting the isolated backend and waiting for the worker to redeliver the original event.'
        Invoke-FaultDocker -Arguments ($compose + @('start','backend')) -Log (Join-Path $evidence "$phase-restart.log")
        $recoveryLog = Join-Path $evidence "$phase-lease-recovery.log"
        $deadline = (Get-Date).AddSeconds(180)
        do {
            $event = Read-FaultSql "SELECT CONCAT(state,':',attempts) FROM sandbox_payment_event WHERE out_trade_no='$trade';"
            Add-Content -LiteralPath $recoveryLog -Encoding UTF8 -Value "$([DateTime]::UtcNow.ToString('o')) $event"
            if ($event -eq 'SENT:2') { break }
            Start-Sleep -Seconds 5
        } while ((Get-Date) -lt $deadline)
        $done = Get-TradeSnapshot $trade "$phase-after-recovery.json"
        $entries = @(Get-WireMockJournal $trade)
        Save-Json (Join-Path $evidence "$phase-wiremock-after-recovery.json") $entries
        $callbacks = @($entries | Where-Object url -eq '/api/v1/payment-callbacks/wiremock')
        Save-Text (Join-Path $evidence "$phase-backend.log") (Invoke-FaultDocker -Arguments ($compose + @('logs','--no-color','backend')))
        Assert-PaidOnce $done
        $expectedCallbacks = if ($phase -eq 'A') { 1 } else { 2 }
        Assert-Observed ($done.event -eq 'SENT' -and $done.deliveries -eq 2 -and -not $done.leaseUntil -and
            $callbacks.Count -eq $expectedCallbacks -and @($callbacks | Where-Object httpStatus -ne 204).Count -eq 0 -and
            $done.walletBalance -eq $paused.walletBalance) 'Recovery did not redeliver the event exactly once without a second debit.'
        if ($phase -eq 'B') {
            Assert-Observed ($done.notificationCount -eq $paused.notificationCount) 'Callback replay changed the number of booking notifications.'
        }
        Save-PublicOutcome $done $phase
        Write-Host "Phase $phase recovered. Booking $($done.bookingId), one debit."
        $proofResults += Invoke-AcceptanceBrowser @{
            proof = "worker-$($phase.ToLowerInvariant())-recovered"
            bookingId = [string]$done.bookingId
            customer = @{ email = $customerEmail; password = $customerPassword }
        }
    }
    Assert-Observed (1 -notin $proofResults) 'A recovered booking screenshot failed. See the worker browser reports.'
    if (2 -in $proofResults) { throw 'A recovered booking screenshot was blocked. See the worker browser reports.' }
}

function Test-DatabaseWriteRecovery {
    $quote = New-LabQuote 14
    if ($quote.id -notmatch '^[0-9]+$') { throw 'Quote did not return a numeric ID.' }
    $writeKey = [guid]::NewGuid().ToString()
    $body = @{ quoteId = $quote.id; contactName = 'Database recovery fixture'; contactEmail = $customerEmail; contactPhone = '13800000000' }
    $csrf = Invoke-LabApi '/auth/csrf'
    Save-Json (Join-Path $evidence 'write-input.json') @{ quote = $quote; idempotencyKey = $writeKey; method = 'POST'; path = '/api/v1/bookings' }
    $mysql = Invoke-FaultDocker -Arguments ($compose + @('ps','-q','mysql'))
    if (-not $mysql -or @($mysql).Count -ne 1) { throw 'Could not identify the disposable MySQL container.' }
    $countSql = "SELECT COUNT(*) FROM booking WHERE quote_id=$($quote.id);"
    $originalCount = Read-FaultSql $countSql
    Assert-Observed ($originalCount -eq '0') 'The outage experiment requires a new quote with no booking.'

    Invoke-FaultDocker -Arguments ($compose + @('stop','mysql')) -Log (Join-Path $evidence 'mysql-stop.log')
    try {
        $during = Invoke-LabApi '/bookings' -Method POST -Body $body -Key $writeKey -CachedCsrf $csrf -ExpectedError @(500,502,503,504)
        Save-Json (Join-Path $evidence 'write-during-outage.json') $during
    } finally {
        Invoke-FaultDocker -Arguments ($compose + @('start','mysql')) -Log (Join-Path $evidence 'mysql-start.log')
    }
    $deadline = (Get-Date).AddSeconds(120)
    do {
        $health = Invoke-FaultDocker -Arguments @('inspect','--format','{{.State.Health.Status}}',$mysql)
        Add-Content -LiteralPath (Join-Path $evidence 'mysql-health.log') -Value "$([DateTime]::UtcNow.ToString('o')) $health"
        if ($health -eq 'healthy') { break }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    if ($health -ne 'healthy') { throw 'The isolated MySQL did not recover before the deadline.' }

    $beforeReplay = Read-FaultSql $countSql
    Assert-Observed ($beforeReplay -eq '0') 'The failed write unexpectedly created a booking.'
    $created = Invoke-LabApi '/bookings' -Method POST -Body $body -Key $writeKey
    $replayed = Invoke-LabApi '/bookings' -Method POST -Body $body -Key $writeKey
    $changed = $body.Clone()
    $changed.contactName = 'Changed database recovery fixture'
    $rejected = Invoke-LabApi '/bookings' -Method POST -Body $changed -Key $writeKey -ExpectedError @(409)
    $counts = (Read-FaultSql @"
SELECT JSON_OBJECT(
  'bookings',(SELECT COUNT(*) FROM booking WHERE quote_id=$($quote.id)),
  'paymentOrders',(SELECT COUNT(*) FROM payment_order p JOIN booking b ON b.id=p.booking_id WHERE b.quote_id=$($quote.id)),
  'heldNights',(SELECT COUNT(*) FROM room_night n JOIN booking b ON b.id=n.booking_id WHERE b.quote_id=$($quote.id) AND n.state='HELD'));
"@) | ConvertFrom-Json
    Save-Json (Join-Path $evidence 'write-recovery.json') ([ordered]@{
        beforeOutage = $originalCount; beforeReplay = $beforeReplay; firstBooking = $created.id
        replayBooking = $replayed.id; firstPayment = $created.paymentOrderId; replayPayment = $replayed.paymentOrderId
        changedBodyHttp = $rejected.httpStatus; counts = $counts
    })
    Assert-Observed ($created.id -and $created.id -eq $replayed.id -and $created.paymentOrderId -eq $replayed.paymentOrderId -and
        $counts.bookings -eq 1 -and $counts.paymentOrders -eq 1 -and $counts.heldNights -eq 1) `
        'The database replay did not preserve one booking, one payment order and one held night.'
}

function Invoke-AcceptanceBrowser($Scenario) {
    $fixture = Join-Path $lab 'browser-fixture.json'
    $Scenario.origin = $origin
    $Scenario.evidence = $evidence
    Save-Json $fixture $Scenario
    try {
        & node (Join-Path $repo 'scripts/Test-AcceptanceBrowser.cjs') $fixture | Out-Host
        if ($LASTEXITCODE -in 0,1,2) { return $LASTEXITCODE }
        return 2
    } finally {
        [IO.File]::Delete($fixture)
    }
}

function Test-BrowserWrites {
    $browserExit = Invoke-AcceptanceBrowser @{ adminPassword = $labAdminPassword; run = $run }
    if ($browserExit -eq 2) { throw 'Browser setup is blocked. See browser-results.json.' }
    Assert-Observed ($browserExit -eq 0) 'One or more browser write assertions failed. See browser-results.json.'
}

Push-Location $repo
$started = [DateTime]::UtcNow.ToString('o')
$status = 'BLOCKED'
$message = 'Run did not reach an acceptance result.'
$exitCode = 1
try {
    [Console]::OutputEncoding = $utf8
    $OutputEncoding = $utf8
    & python $resultTool begin $resultKey $run | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the evidence directory.' }
    $evidenceActive = $true
    New-Item -ItemType Directory -Path $lab -ErrorAction Stop | Out-Null
    Write-Host "Evidence: $evidence"
    Write-Host "Project: $project"
    $ports = @($WebPort, $WireMockPort)
    if ($Case -eq 'WorkerCrash') { $ports += $DebugPort }
    if (@($ports | Select-Object -Unique).Count -ne $ports.Count) { throw 'Choose distinct ports for all lab services.' }
    Get-Command docker -ErrorAction Stop | Out-Null
    Invoke-FaultDocker -Arguments @('info','--format','engine={{.ServerVersion}} os={{.OSType}} arch={{.Architecture}}') `
        -Log (Join-Path $evidence 'docker-engine.log')
    if ($Case -eq 'WorkerCrash') { [void](Resolve-WorkerJava) }
    if ($Case -in 'WorkerCrash','BrowserWrites') { Get-Command node -CommandType Application -ErrorAction Stop | Out-Null }
    New-FaultConfig
    $compose = @('compose','-p',$project,'--env-file',(Join-Path $lab 'fault.env'),
        '-f','config/compose.yaml','-f',(Join-Path $lab 'fault.yaml'))
    Invoke-FaultDocker -Arguments ($compose + @('config','--quiet')) | Out-Null
    $images = @(Invoke-FaultDocker -Arguments ($compose + @('config','--images')))
    Invoke-FaultDocker -Arguments (@('image','inspect','--format','{{.RepoTags}} {{.Id}}') + $images) `
        -Log (Join-Path $evidence 'images.txt')
    $startupAttempted = $true
    Invoke-FaultDocker -Arguments ($compose + @('up','-d','--no-build','--pull','never','--wait','--wait-timeout','300')) `
        -Log (Join-Path $evidence 'startup.log')
    Invoke-FaultDocker -Arguments ($compose + @('run','--rm','--no-deps','-T','--interactive=false','-e','JAVA_TOOL_OPTIONS=',
        '-e','SPRING_PROFILES_ACTIVE=local','-e','PAYMENT_MODE=mock','-e','EMAIL_MODE=log','-e','JOBS_ENABLED=false',
        '-e','DEMO_DATA_ENABLED=true','-e','DEMO_EXIT_AFTER_SEED=true','backend')) -Log (Join-Path $evidence 'seed.log')
    Invoke-RestMethod "$adminUrl/mappings" -TimeoutSec 8 | Out-Null
    if ($Case -ne 'BrowserWrites') { Initialize-LabCustomer }
    switch ($Case) {
        'FirstCreateTimeout' { Test-FirstCreateTimeout }
        'WorkerCrash' { Test-WorkerCrash }
        'DatabaseWriteRecovery' { Test-DatabaseWriteRecovery }
        'BrowserWrites' { Test-BrowserWrites }
    }
    $status = 'PASS'
    $message = 'Automated acceptance checks passed. See the API, database, WireMock and worker evidence in this run.'
    $exitCode = 0
    if ($ReviewSeconds -gt 0 -and -not $PauseForScreenshots) {
        Write-Host "Optional browser review ($ReviewSeconds seconds): $loginUrl"
        Write-Host "Synthetic login: $customerEmail"
        Write-Host "Synthetic password: $customerPassword"
        foreach ($order in $reviewOrders) {
            Write-Host "Booking: $origin/customer/bookings/$($order.bookingId)"
            Write-Host "Payment: $origin/customer/payments/$($order.orderId)"
        }
        Start-Sleep -Seconds $ReviewSeconds
    }
} catch {
    if ($_.Exception -is [System.IO.InvalidDataException]) { $status = 'FAIL' }
    $message = $_.Exception.Message
    Write-Host "[$status] $message" -ForegroundColor Red
} finally {
    if ($workerProbe -and -not $workerProbe.HasExited) {
        try { $workerProbe.Kill() } catch { Write-Warning 'The test debugger could not be stopped.' }
    }
    if ($mappingId -and $startupAttempted) {
        try { Invoke-RestMethod "$adminUrl/mappings/$mappingId" -Method Delete -TimeoutSec 8 | Out-Null }
        catch { Write-Warning 'Could not remove the temporary mapping. The isolated project will be stopped.' }
    }
    if ($startupAttempted) {
        try { Invoke-FaultDocker -Arguments ($compose + @('stop')) -Log (Join-Path $evidence 'stop.log') }
        catch { Write-Warning "Could not stop $project. See stop.log and the recovery command in the runbook." }
    }
    foreach ($name in $savedComposeEnvironment.Keys) {
        [Environment]::SetEnvironmentVariable($name, $savedComposeEnvironment[$name])
    }
    if ($evidenceActive) {
        try {
            Save-Json (Join-Path $evidence 'summary.json') ([ordered]@{
                caseId = $caseId; status = $status; message = $message; project = $project; version = $Version
                startedUtc = $started; finishedUtc = [DateTime]::UtcNow.ToString('o')
                executor = [Environment]::UserName; portal = $loginUrl
            })
            Write-Host "[$status] Evidence: $evidence"
        } finally { & python $resultTool finish $resultKey $run }
    }
    [Console]::OutputEncoding = $previousConsoleEncoding
    Pop-Location
}
exit $exitCode
