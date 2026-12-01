# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T12:29:30.492977200Z

PASSED = 6；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.identity.ApiSecurityTest#staffCanReadBookingsButCannotChangePrices

**输入：** 数据库角色STAFF查询后台预订并尝试创建房型

**预期：** 查询200，创建房型403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"cd5a3680-f529-470d-b34c-b0c1b362feb4"}
POST /api/v1/admin/room-types: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"8538c0d0-c223-4bf4-a04b-25bd3ae39377"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#portalRoleIsCheckedBeforeCreatingSession

**输入：** 分别创建CUSTOMER、STAFF、ADMIN账户；使用正确密码先登录错误portalRole，再登录匹配portalRole

**预期：** 错误入口403和PORTAL_ROLE_MISMATCH，不授予会话；匹配入口200且返回数据库真实角色

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"164ef645-fdbd-4aed-8d59-929e8f953574"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"2","email":"4a81b81f-ed5a-47d3-9d73-c1e1572e4fcd@example.com","displayName":"Portal user","role":"CUSTOMER"},"traceId":"63ad2d7c-fe78-4e8f-b60d-d42590917918"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"7fec11e1-e59e-48c3-bd67-8e3da75c907e"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"3","email":"5c1bdfe1-0456-41a7-8a63-d0dad58c112f@example.com","displayName":"Portal user","role":"STAFF"},"traceId":"d272e9ed-e1dc-4c3d-a250-9a50a67d198d"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"01ec09ea-3f7d-4577-8ecc-84461614fffc"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"4","email":"4f80b484-e0dd-444b-940a-280aa2663731@example.com","displayName":"Portal user","role":"ADMIN"},"traceId":"0057ee02-ad55-4002-aab2-8e2da1c58959"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#anonymousAndCustomerRequestsCannotReachManagement

**输入：** 匿名访问后台；数据库CUSTOMER携带旧ADMIN认证；注册缺CSRF

**预期：** 依次401、403、403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"90c092b0-b32b-477b-9752-0e7857224121"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"7e6104a4-4895-4f47-b576-0b221c57869b"}
POST /api/v1/auth/register: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"8dcf2231-7305-4255-ab6a-91b40b7c652c"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#loginRotatesSessionAndCsrfThenLogoutInvalidatesAuthentication

**输入：** 获取匿名CSRF→密码登录→用旧token退出→刷新token退出→查询本人

**预期：** 登录200且会话变化；本人CUSTOMER；旧token403；正确退出204；退出后401

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"9c9c5f62-3e54-4745-9397-4b514f21fed9"}
实际断言值: Cookie 已返回（值隐藏）
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"6","email":"e1969763-c5b8-430c-95ad-11776ac15166@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"423274a5-8399-4441-9b8c-99b26c4d4d14"}
实际断言值: Cookie 已返回（值隐藏）
实际断言值: true
GET /api/v1/auth/me: HTTP 200 {"data":{"id":"6","email":"e1969763-c5b8-430c-95ad-11776ac15166@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"bfa126db-a467-4e35-ac45-da5561755af0"}
POST /api/v1/auth/logout: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"ab2dcbfe-6897-4cbb-9070-dc8da814db3c"}
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"3d303f8f-20ba-4678-9aaa-3336d7bc4e1a"}
POST /api/v1/auth/logout: HTTP 204 
GET /api/v1/auth/me: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"10d9b1fd-56d5-4082-9ef4-5331bdd366c1"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#invalidCredentialsAndMalformedInputHaveStableErrors

**输入：** 错误密码登录；checkIn为not-a-date

**预期：** 登录401/AUTHENTICATION_FAILED；日期格式400且包含trace头

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 401 {"code":"AUTHENTICATION_FAILED","message":"邮箱或密码错误，或账号不可用","fieldErrors":[],"traceId":"04c3575f-8223-4072-9646-dc5730ab821f"}
GET /api/v1/availability: HTTP 400 {"code":"INVALID_REQUEST","message":"请求格式或必填参数错误","fieldErrors":[],"traceId":"1a191d52-9b80-43e8-a3a4-0d30f566ab28"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#staffAndAdminCannotUseCustomerBusinessRoutes

**输入：** Enabled STAFF and ADMIN sessions request GET /bookings, GET /payment-orders/1, POST /quotes with CSRF; public GET /room-types

**预期：** Customer business routes return 403 for both roles; public catalog remains 200

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"7c33a333-ded7-48ad-a7a3-b7019988c6e5"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"33054263-8444-49a4-88c7-648195cd9034"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"33bdd494-125f-40f9-a810-f3cedfddb969"}
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"41a3e995-12f5-444a-8940-8968ac4434e3"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"22226b71-2226-4343-802b-c592da5ccd43"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"dd17c7da-46e0-44da-b7a7-03ffa4d7be4c"}
GET /api/v1/room-types: HTTP 200 {"data":[],"traceId":"d8fa4570-0120-427d-a137-ec29ba975ec4"}
~~~

