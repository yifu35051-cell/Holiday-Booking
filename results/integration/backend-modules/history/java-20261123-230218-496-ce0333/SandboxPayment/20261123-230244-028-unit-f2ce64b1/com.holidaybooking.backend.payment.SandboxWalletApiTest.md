# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T15:02:44.008108300Z

PASSED = 2；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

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

