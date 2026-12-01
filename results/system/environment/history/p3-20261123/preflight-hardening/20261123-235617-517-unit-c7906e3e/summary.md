# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T15:56:17.508295600Z

PASSED = 18；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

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

## com.holidaybooking.backend.payment.AlipaySignatureTest#validCallbackVerifiesAndParsesChinaTime

**输入：** 本地RSA2签名、金额100、商户正确、北京时间2026-10-22 08:00

**预期：** 结果PAID、金额100.00、时间2026-10-22T00:00:00Z

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PAID
实际断言值: 100.00
实际断言值: 2026-10-22T00:00:00Z
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#evenSignedCallbackMustBelongToConfiguredMerchant

**输入：** 错误seller_id但签名有效

**预期：** 拒绝不属于本商户的回调

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调验证失败
业务错误码: INVALID_SIGNATURE
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#missingFieldsAndMalformedDatesAreControlledErrors

**输入：** 空回调；有效签名但付款时间not-a-date

**预期：** 两者均为可控DomainException，不确认支付

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调缺少必填参数
业务错误码: INVALID_CALLBACK
实际异常: DomainException: 支付回调参数或签名无效
业务错误码: INVALID_CALLBACK
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#alteredAmountFailsSignatureVerification

**输入：** 签名后将100改为0.01但不重新签名

**预期：** 验签拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调验证失败
业务错误码: INVALID_SIGNATURE
~~~

## com.holidaybooking.backend.payment.PaymentRulesTest#paymentMustMatchTrustedAmountAndExactMethod

**输入：** 合法Alipay/Wechat及非法大小写、cash、空方式；不匹配或非法金额

**预期：** 合法请求接受；非法方式UnsupportedPaymentMethodException；非法金额PaymentAmountMismatchException

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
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

## com.holidaybooking.backend.shared.DesignBoundaryTest#coreLayersDoNotDependOnTransportOrPersistenceAdapters

**输入：** All Java files under src/main/java in domain and application packages

**预期：** No application/domain reference to a project api or infrastructure package; Spring/JPA domain annotations allowed

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: []
~~~

## com.holidaybooking.backend.shared.DesignBoundaryTest#roundedZeroQuoteCannotCreatePayment

**输入：** Night price=0.01 CNY, membership ratio=0.01, one available room and one night

**预期：** Quote rejected with PRICE_TOO_LOW before any quote persistence; zero-value payment never created

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PRICE_TOO_LOW
~~~

## com.holidaybooking.backend.shared.DomainRulesTest#checkoutIsExclusiveAndSameDayCutoffUsesResortZone

**输入：** 10月22日到24日；当地14:59:59和15:00尝试当日入住；零晚区间

**预期：** 占22/23两晚不含24；截止前接受，15:00和零晚区间拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [2026-10-22, 2026-10-23]
实际异常: DomainException: 入住日期超出可预订范围
业务错误码: STAY_OUT_OF_RANGE
实际异常: DomainException: 离店日期必须晚于入住日期
业务错误码: INVALID_STAY
~~~

## com.holidaybooking.backend.shared.DomainRulesTest#roundsEachNightBeforeSumming

**输入：** 100.05乘0.9；非法金额1.001和-1

**预期：** 逐晚结果90.05；超精度及负数金额拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 90.05
实际异常: IllegalArgumentException: 金额最多包含两位小数
实际异常: IllegalArgumentException: 金额超出有效范围
~~~

