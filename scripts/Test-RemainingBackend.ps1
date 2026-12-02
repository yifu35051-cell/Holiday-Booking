#Requires -Version 5.1
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('Channels','MySql')][string]$Suite,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$utf8 = [Text.UTF8Encoding]::new($false)
$start = Get-Date
$run = $start.ToString('yyyyMMdd-HHmmss-fff') + "-$PID"
$resultKey = if ($Suite -eq 'Channels') { 'failure-injection/channels/latest' } else { 'integration/api-and-quota/latest' }
$resultTool = Join-Path $repo 'scripts/test_result_paths.py'
$directory = Join-Path $repo "results/$resultKey"
& python $resultTool begin $resultKey $run | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the evidence directory.' }
$classes = if ($Suite -eq 'Channels') { @('SmtpTransportFailureTest','ChannelCircuitAcceptanceTest') } else { @('RemainingApiIntegrationTest') }
$mavenArgs = @('-B','-Daether.syncContext.named.factory=rwlock-local','-f',(Join-Path $repo 'backend/pom.xml'),
    ('-Dtest=' + ($classes -join ',')), "-Dtest.results.directory=$(Join-Path $directory 'assertions')", 'test')
if ($Offline) { $mavenArgs = @('-o') + $mavenArgs }
$log = Join-Path $directory 'maven-test.log'
$reports = Join-Path $repo 'backend/target/surefire-reports'
$count = 0
$failed = 0
$errors = 0
$skipped = 0
$exitCode = 1
$status = 'BLOCKED'
$note = 'Execution did not reach the test assertions.'
$previousConsoleEncoding = [Console]::OutputEncoding

try {
    [Console]::OutputEncoding = $utf8
    Write-Host "Evidence: $directory"
    Push-Location $repo
    try {
        $ErrorActionPreference = 'Continue'
        & .\backend\mvnw.cmd @mavenArgs 2>&1 | ForEach-Object { $_.ToString() } | Tee-Object -FilePath $log
        $mavenExit = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
    } finally { Pop-Location }
    foreach ($name in $classes) {
        $report = Get-ChildItem -LiteralPath $reports -Filter "TEST-*.$name.xml" -File -ErrorAction SilentlyContinue |
            Where-Object { $_.LastWriteTime -ge $start } | Select-Object -First 1
        if (-not $report) { continue }
        Copy-Item -LiteralPath $report.FullName -Destination $directory
        $xml = ([xml](Get-Content -LiteralPath $report.FullName -Raw -Encoding UTF8)).testsuite
        $count += [int]$xml.tests
        $failed += [int]$xml.failures
        $errors += [int]$xml.errors
        $skipped += [int]$xml.skipped
    }
    $raw = Get-Content -LiteralPath $log -Raw
    if ($mavenExit -eq 0 -and $count -gt 0 -and ($failed + $errors + $skipped) -eq 0) {
        $status = 'PASS'
        $note = 'All selected cases passed; counts are from freshly generated Surefire XML.'
        $exitCode = 0
    } elseif ($raw -match 'Could not find a valid Docker environment|Could not open file channel|could not be resolved|Cannot access .* in offline mode|Access is denied') {
        $note = 'Environment blocked test execution. See maven-test.log for the exact dependency or Docker error.'
    } elseif ($count -gt 0 -and ($failed + $errors) -gt 0) {
        $status = 'FAIL'
        $note = 'Surefire recorded failed or interrupted cases. See the XML and Maven log.'
    } else {
        $note = 'Maven did not produce a complete passing suite. See maven-test.log.'
    }
} catch {
    $note = $_.Exception.Message
} finally {
    $summary = [ordered]@{
        suite = $Suite; status = $status; message = $note; classes = $classes
        startedUtc = $start.ToUniversalTime().ToString('o'); finishedUtc = [DateTime]::UtcNow.ToString('o')
        tests = $count; failures = $failed; errors = $errors; skipped = $skipped
    }
    try {
        [IO.File]::WriteAllText((Join-Path $directory 'summary.json'), (ConvertTo-Json $summary -Depth 5) + [Environment]::NewLine, $utf8)
    } finally { & python $resultTool finish $resultKey $run }
    [Console]::OutputEncoding = $previousConsoleEncoding
    Write-Host "[$status] $note"
    Write-Host "Evidence: $directory"
}
exit $exitCode
