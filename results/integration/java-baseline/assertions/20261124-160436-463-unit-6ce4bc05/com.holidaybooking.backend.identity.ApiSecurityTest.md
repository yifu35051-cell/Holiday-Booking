# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T08:04:36.439554700Z

PASSED = 6；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.identity.ApiSecurityTest#staffCanReadBookingsButCannotChangePrices

**输入：** 数据库角色STAFF查询后台预订并尝试创建房型

**预期：** 查询200，创建房型403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"ea74bc18-fb9d-4400-ab62-a82c0ee5f9e6"}
POST /api/v1/admin/room-types: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"ce90810d-dc7c-48a5-af3c-b41ecb4086ad"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#portalRoleIsCheckedBeforeCreatingSession

**输入：** 分别创建CUSTOMER、STAFF、ADMIN账户；使用正确密码先登录错误portalRole，再登录匹配portalRole

**预期：** 错误入口403和PORTAL_ROLE_MISMATCH，不授予会话；匹配入口200且返回数据库真实角色

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"b9d6097e-20d8-4d52-ac6c-cfd7d4237d92"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"2","email":"31f7ce4c-38aa-4441-9b3c-f8199320be3f@example.com","displayName":"Portal user","role":"CUSTOMER"},"traceId":"a64196fb-c8bd-4280-9ecf-a2760d6e8f54"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"2313b940-5eb6-494a-81ed-665f070e4e02"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"3","email":"a923c924-f8b0-4f90-95c2-670d981a5679@example.com","displayName":"Portal user","role":"STAFF"},"traceId":"7d248637-1118-4462-a755-9c7ad8676685"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"cf4dceba-b7d4-47c8-95cb-7d4f2962c9e0"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"4","email":"4548f074-efa2-49b1-8ce1-cf6c045b69b8@example.com","displayName":"Portal user","role":"ADMIN"},"traceId":"df92c18a-a22d-4e56-902a-c9af2f0cfcbd"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#anonymousAndCustomerRequestsCannotReachManagement

**输入：** 匿名访问后台；数据库CUSTOMER携带旧ADMIN认证；注册缺CSRF

**预期：** 依次401、403、403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"92ffeac7-601b-4d7b-be97-f8092191ad1b"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"171751ce-f400-44de-9517-856438de601e"}
POST /api/v1/auth/register: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"e15adc73-fdfd-4f68-809e-e0868ec1d86c"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#loginRotatesSessionAndCsrfThenLogoutInvalidatesAuthentication

**输入：** 获取匿名CSRF→密码登录→用旧token退出→刷新token退出→查询本人

**预期：** 登录200且会话变化；本人CUSTOMER；旧token403；正确退出204；退出后401

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"2949d576-1cc4-412b-94c2-6e926321242e"}
实际断言值: Cookie 已返回（值隐藏）
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"6","email":"5ee19b5e-ce09-4193-a588-0d1942a8ee32@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"183a84bf-1915-41c3-b83d-a55cfd52fa05"}
实际断言值: Cookie 已返回（值隐藏）
实际断言值: true
GET /api/v1/auth/me: HTTP 200 {"data":{"id":"6","email":"5ee19b5e-ce09-4193-a588-0d1942a8ee32@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"173e469b-c025-4a43-9471-d74479597eb3"}
POST /api/v1/auth/logout: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"1d04aecd-fb38-49d6-a21c-860087d28b6e"}
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"aab4a929-9137-40b0-92ad-aa6cdcdd6d74"}
POST /api/v1/auth/logout: HTTP 204 
GET /api/v1/auth/me: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"cb038053-47c3-493c-a6e3-9720db0ae3fd"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#invalidCredentialsAndMalformedInputHaveStableErrors

**输入：** 错误密码登录；checkIn为not-a-date

**预期：** 登录401/AUTHENTICATION_FAILED；日期格式400且包含trace头

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 401 {"code":"AUTHENTICATION_FAILED","message":"邮箱或密码错误，或账号不可用","fieldErrors":[],"traceId":"c90c4d6e-6fe3-4506-bc9b-5d3ef92de06f"}
GET /api/v1/availability: HTTP 400 {"code":"INVALID_REQUEST","message":"请求格式或必填参数错误","fieldErrors":[],"traceId":"9eac9093-87b0-4170-8532-5c49bce72d78"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#staffAndAdminCannotUseCustomerBusinessRoutes

**输入：** Enabled STAFF and ADMIN sessions request GET /bookings, GET /payment-orders/1, POST /quotes with CSRF; public GET /room-types

**预期：** Customer business routes return 403 for both roles; public catalog remains 200

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"abe59d7e-4492-4571-b2d9-acb3cb1a93f8"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"3891bcd7-c283-456f-bcfa-a8967881df3c"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"5cfc4b89-b921-4813-a0cc-53fa19c14cc9"}
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"030b0861-8cee-4c2d-81da-a30a12a2d279"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"ccef2d86-9529-4fb2-8d49-c5be71959b84"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"9109964f-ebb7-4693-a2a8-86008b0d8722"}
GET /api/v1/room-types: HTTP 200 {"data":[],"traceId":"2e6ec7ea-e4a6-40cc-8a5f-ccc6fd5563e7"}
~~~

