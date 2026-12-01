# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T15:02:44.008108300Z

PASSED = 12；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.payment.SandboxWalletApiTest#walletResponseNeverContainsCredentials

**输入：** 用登录密码test-password-123设置pin=824631、confirmation=824631，再GET钱包

**预期：** 200；configured=true，balance=0.00，currency=CNY；响应无pin、pinHash或loginPassword

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/sandbox/wallet/setup: HTTP 200 {"data":{"configured":true,"balance":"0.00","currency":"CNY","attemptsRemaining":5,"lockedUntil":null},"traceId":"664e3d67-6990-49a4-aa60-cbacd1d59a56"}
GET /api/v1/sandbox/wallet: HTTP 200 {"data":{"configured":true,"balance":"0.00","currency":"CNY","attemptsRemaining":5,"lockedUntil":null},"traceId":"f41f36ea-65c0-4dc0-8241-9956d99504ad"}
~~~

## com.holidaybooking.backend.payment.SandboxWalletApiTest#authenticationCsrfAndRemovedBypassAreEnforced

**输入：** 匿名GET钱包；登录后不带CSRF设置PIN；登录且带CSRF调用旧succeed路由

**预期：** 分别401、403、404；不存在无密码支付入口

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/sandbox/wallet: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"62f72806-2ba4-45e6-a7cb-06d5794c2ad7"}
POST /api/v1/sandbox/wallet/setup: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"ceae7da4-5af5-4d4f-89c6-fef93fbe6a74"}
POST /api/v1/dev/payment-attempts/1/succeed: HTTP 404 {"code":"HTTP_404","message":"请求不符合接口要求","fieldErrors":[],"traceId":"3e804f70-cfa6-4abc-8bdc-c3d850fa90d6"}
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#changePinInvalidatesOldSecret

**输入：** 原密码824631修改为635284；分别用旧、新密码充值100.00

**预期：** 旧密码拒绝，新密码成功；余额1100.00

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际断言值: 1100.00
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#wrongPinCounterCommitsAndUnlocksAfterTimeout

**输入：** 已设置824631；连续5次用111111充值，随后用正确密码，推进时钟16分钟再充值100.00

**预期：** 第5次及锁定期返回SANDBOX_WALLET_LOCKED；解锁后余额1100.00，剩余次数5

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：3
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：2
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：1
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 验证错误过多，沙箱支付已锁定15分钟
业务错误码: SANDBOX_WALLET_LOCKED
实际断言值: 0
实际断言值: 2026-10-22T00:15:00Z
实际异常: DomainException: 验证错误过多，沙箱支付已锁定15分钟
业务错误码: SANDBOX_WALLET_LOCKED
实际断言值: 1100.00
实际断言值: 5
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#creditsAreIdempotentAndBoundToAmount

**输入：** 同一充值键请求1000.00两次，再复用键改为100.00

**预期：** 余额1000.00、充值流水1条；不同金额复用键被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1000.00
实际断言值: 1
实际异常: DomainException: 同一幂等键不能用于不同请求
业务错误码: IDEMPOTENCY_CONFLICT
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#setupVerifiesLoginAndNeverStoresPlainPin

**输入：** 新用户先用错误登录密码初始化，再用test-password-123设置824631

**预期：** 错误不配置钱包且失败次数保留；正确后余额0.00，数据库仅BCrypt哈希

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际断言值: false
实际断言值: 4
实际断言值: 0.00
实际异常: DomainException: 支付密码已设置，请使用修改密码功能
业务错误码: PIN_ALREADY_SET
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#cancelledAttemptCanBeReplacedButNeverCharged

**输入：** 200.10待付尝试取消，再授权旧尝试，再用Wechat创建新尝试付款

**预期：** 旧尝试CLOSED且不能扣款；新尝试成功；余额799.90

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: CLOSED
实际异常: DomainException: 交易已结束、已到期或状态待确认
业务错误码: ORDER_NOT_PAYABLE
实际断言值: SUCCEEDED
实际断言值: 799.90
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#historicalMockRefundDoesNotMintWalletFunds

**输入：** 余额1000.00，用内部历史模拟入口支付200.10而非钱包扣款；退款200.10两次

**预期：** 历史付款退款成功；钱包余额仍1000.00；不伪造REFUND流水

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: 1000.00
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#concurrentAuthorizationDebitsOnlyOnce

**输入：** 余额1000.00，待付200.10；两线程同时授权同一支付尝试824631

**预期：** 两请求均读到SUCCEEDED；余额799.90；PAYMENT流水仅1条

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: SUCCEEDED
实际断言值: 799.90
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#insufficientFundsOwnershipAndExpiryCannotPay

**输入：** 零余额用户应付200.10；尝试授权；另一用户尝试授权该订单；最后推进16分钟再授权

**预期：** 分别拒绝余额不足、越权、过期；订单未成功；无扣款流水

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 沙箱余额不足，请先模拟充值
业务错误码: SANDBOX_INSUFFICIENT_FUNDS
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 交易已结束、已到期或状态待确认
业务错误码: ORDER_NOT_PAYABLE
实际断言值: []
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#bookingRefundCreditsOriginalWalletOnlyOnce

**输入：** 余额1000.00支付预订200.10；24小时前取消，重复刷新退款并重放渠道退款

**预期：** 退款SUCCEEDED，余额恢复1000.00；REFUND流水1条，不重复入账

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: 1000.00
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#membershipRequiresWalletPaymentAndActivatesOnce

**输入：** 余额1000.00，购买默认199.00会员；授权同一支付两次

**预期：** 付款前无会员，付款后激活；重复授权不延长有效期；余额801.00

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: false
实际断言值: true
实际断言值: 2027-10-22T00:00:00Z
实际断言值: 801.00
~~~

