# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T04:17:49.385799700Z

PASSED = 9；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.mail.EmailAdapterTest#personalMailUsesAuthenticatedReplyToAndConfiguredFrom

**输入：** smtp模式，MAIL_FROM=system@qq.com；用户customer@qq.com发给staff@qq.com，主题Question、正文Hello

**预期：** SENT；SMTP From为系统地址、Reply-To为客户地址、To为员工地址，主题正文原样传递

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SENT
实际断言值: system@qq.com
实际断言值: customer@qq.com
实际断言值: [staff@qq.com]
实际断言值: Question
实际断言值: Hello
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#explicitSmtpRejectionsAreDifferentFromAmbiguousDelivery

**输入：** 4xx, 5xx, QUIT error and post-DATA timeout wrapped in Spring Mail exceptions

**预期：** Temporary refusal retries, permanent refusal fails, ambiguous submission remains UNKNOWN

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: RETRY
实际断言值: FAILED
实际断言值: RETRY
实际断言值: UNKNOWN
实际断言值: UNKNOWN
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#localAndRestrictedModesDoNotSendMail

**输入：** 同一邮件任务分别采用log、disabled和smtp但收件人不在允许名单的配置

**预期：** 依次SIMULATED、FAILED、FAILED；均不调用SMTP发送器

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SIMULATED
实际断言值: FAILED
实际断言值: FAILED
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#smtpOutcomesDistinguishAcceptanceRetryAndUncertainty

**输入：** SMTP发送器依次正常返回、抛认证失败、抛发送结果未知异常

**预期：** 依次SENT、FAILED、UNKNOWN；SENT只代表SMTP接受，不代表最终收件

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SENT
实际断言值: FAILED
实际断言值: UNKNOWN
~~~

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

