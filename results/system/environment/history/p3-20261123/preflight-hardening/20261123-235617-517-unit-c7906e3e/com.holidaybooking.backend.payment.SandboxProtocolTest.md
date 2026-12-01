# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T15:56:17.508295600Z

PASSED = 5；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.payment.SandboxProtocolTest#circuitAllowsOnlyOneRecoveryProbe

**输入：** Five consecutive channel failures at t=0; retry at t=29999ms and t=30000ms; one probe succeeds

**预期：** Circuit rejects calls before 30s, admits one half-open probe, rejects concurrent probe, closes on success

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#callbackRejectsTamperingAndStaleEvents

**输入：** HMAC secret=32 ASCII characters; timestamp=T0; trade=HB123; tampered body/signature and timestamp T0-301s

**预期：** Original signature accepted; altered body, malformed signature and stale event rejected

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#callbackBoundsBodyAndAuthenticatesBeforeParsing

**输入：** Signed UTF-8 JSON, altered bytes, signed non-string trade and 1025-byte body

**预期：** Only valid signed JSON with a string trade invokes payment reconciliation

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: Only the exact signed UTF-8 callback reached reconciliation
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#httpFailuresAndMismatchedTradesCannotReachLedger

**输入：** POST /channel/create for HB123; HTTP 503, mismatched HB999, oversized and stalled bodies

**预期：** All invalid responses rejected; a valid matching response reaches the ledger once

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 503, mismatched, oversized and stalled responses blocked; matching response delegated once
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#walletPinProtectionPreservesLegacyAndBindsAccount

**输入：** Legacy BCrypt PIN, independent 32-byte pepper, correct and wrong PIN/user/key

**预期：** Legacy PIN can be upgraded; protected hash requires correct PIN, account and key

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: Legacy PIN accepted; protected PIN bound to account and independent key
~~~

