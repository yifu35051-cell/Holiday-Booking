# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T12:21:59.182096100Z

PASSED = 8；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.identity.ApiSecurityTest#staffCanReadBookingsButCannotChangePrices

**输入：** 数据库角色STAFF查询后台预订并尝试创建房型

**预期：** 查询200，创建房型403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"aa18daee-9ed0-43c8-bf80-a3cf3333f6ec"}
POST /api/v1/admin/room-types: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"2e029c5e-ad81-4cc4-ba29-69222ad5c6c3"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#portalRoleIsCheckedBeforeCreatingSession

**输入：** 分别创建CUSTOMER、STAFF、ADMIN账户；使用正确密码先登录错误portalRole，再登录匹配portalRole

**预期：** 错误入口403和PORTAL_ROLE_MISMATCH，不授予会话；匹配入口200且返回数据库真实角色

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"93529e22-b8c3-4672-b62e-19d703eb462b"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"2","email":"21c80ebf-14d7-4c27-9b6b-672005609954@example.com","displayName":"Portal user","role":"CUSTOMER"},"traceId":"be460c14-56a0-4417-ad53-97387b724d3b"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"b2ed7c22-33da-40ce-9f2f-341c9f4c4ffe"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"3","email":"4b5460bb-08b6-4ce4-87bf-8e84300897d6@example.com","displayName":"Portal user","role":"STAFF"},"traceId":"3e27271a-f9cb-4a53-936a-590439875f51"}
POST /api/v1/auth/login: HTTP 403 {"code":"PORTAL_ROLE_MISMATCH","message":"账户角色与当前登录入口不符，请使用对应入口","fieldErrors":[],"traceId":"5436ea39-b86e-40e6-bc8b-8b092919fbc1"}
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"4","email":"512cf155-6b5b-47e7-a86b-d72c6cef11c8@example.com","displayName":"Portal user","role":"ADMIN"},"traceId":"2202cf98-14ab-43aa-a8c5-de1cc8adb692"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#anonymousAndCustomerRequestsCannotReachManagement

**输入：** 匿名访问后台；数据库CUSTOMER携带旧ADMIN认证；注册缺CSRF

**预期：** 依次401、403、403

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/bookings: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"021a0873-1a13-4644-ab95-c53eb97c0f10"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"c498ab2c-57a4-4af7-8a68-800f206e21ea"}
POST /api/v1/auth/register: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"72f643e8-c55c-442b-8642-a472ccf0ee85"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#loginRotatesSessionAndCsrfThenLogoutInvalidatesAuthentication

**输入：** 获取匿名CSRF→密码登录→用旧token退出→刷新token退出→查询本人

**预期：** 登录200且会话变化；本人CUSTOMER；旧token403；正确退出204；退出后401

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"99df23f3-7cd6-4412-9888-db394fd57cfa"}
实际断言值: Cookie 已返回（值隐藏）
POST /api/v1/auth/login: HTTP 200 {"data":{"id":"6","email":"acbf534c-37e6-4bdb-8904-bf75c248b445@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"a9cad84d-da4f-4f24-aa16-d0f39c44205a"}
实际断言值: Cookie 已返回（值隐藏）
实际断言值: true
GET /api/v1/auth/me: HTTP 200 {"data":{"id":"6","email":"acbf534c-37e6-4bdb-8904-bf75c248b445@example.com","displayName":"Session Guest","role":"CUSTOMER"},"traceId":"991133e0-9b59-48b6-b2f6-84dc126b3054"}
POST /api/v1/auth/logout: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"37b0e02e-a58a-43f2-b77d-05c456b612ad"}
GET /api/v1/auth/csrf: HTTP 200 {"data":{"headerName":"X-CSRF-TOKEN","token":"<hidden>"},"traceId":"13343a44-2336-442c-a444-fe86ab661058"}
POST /api/v1/auth/logout: HTTP 204 
GET /api/v1/auth/me: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"292eb1df-cc68-42f4-84f9-af3bc012ad13"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#invalidCredentialsAndMalformedInputHaveStableErrors

**输入：** 错误密码登录；checkIn为not-a-date

**预期：** 登录401/AUTHENTICATION_FAILED；日期格式400且包含trace头

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/auth/login: HTTP 401 {"code":"AUTHENTICATION_FAILED","message":"邮箱或密码错误，或账号不可用","fieldErrors":[],"traceId":"2263b458-8bdf-431c-a175-0da9f64fb42e"}
GET /api/v1/availability: HTTP 400 {"code":"INVALID_REQUEST","message":"请求格式或必填参数错误","fieldErrors":[],"traceId":"cb0b450c-2187-4d35-86a3-fd1b1d46f533"}
~~~

## com.holidaybooking.backend.identity.ApiSecurityTest#staffAndAdminCannotUseCustomerBusinessRoutes

**输入：** Enabled STAFF and ADMIN sessions request GET /bookings, GET /payment-orders/1, POST /quotes with CSRF; public GET /room-types

**预期：** Customer business routes return 403 for both roles; public catalog remains 200

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"80f59a70-6945-42d4-b797-6071ea79f867"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"b9b4de1d-67af-48c7-98fb-5b74e442e596"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"a4ee2890-6a7e-4a29-939f-3dfb32dc267c"}
GET /api/v1/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"0a3dc8c3-de30-4cc2-9983-e2c613d76265"}
GET /api/v1/payment-orders/1: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"0d14a652-ba2e-4e0f-8939-05ece3089b08"}
POST /api/v1/quotes: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"f3159ffb-af92-463d-9b57-ad53b07c18ee"}
GET /api/v1/room-types: HTTP 200 {"data":[],"traceId":"8e1bb33e-199e-4048-9d7a-cf4346219680"}
~~~

## com.holidaybooking.backend.identity.IdentityServiceTest#registrationNormalizesEmailHashesPasswordAndRejectsInvalidAccounts

**输入：** 大小写混合邮箱、合法测试密码、重复注册和短密码

**预期：** 邮箱归一化、角色 CUSTOMER、密码为 BCrypt 且可匹配；重复邮箱和短密码被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: guest-71044f67-79e2-4b45-aebd-a86c7ec03a58@example.com
实际断言值: CUSTOMER
实际断言值: true
实际断言值: true
实际异常: DomainException: 该邮箱已注册
业务错误码: EMAIL_EXISTS
实际异常: DomainException: 密码需为 12–72 字符且 UTF-8 编码不超过 72 字节
业务错误码: PASSWORD_LENGTH
~~~

## com.holidaybooking.backend.identity.IdentityServiceTest#administratorBootstrapIsExplicitAndDoesNotPromoteExistingCustomers

**输入：** 新的 bootstrap 邮箱和合法密码，连续初始化两次，再将邮箱设为现有普通用户

**预期：** 仅创建一个 ADMIN；重复执行不重设密码；拒绝将已有普通账户提升为管理员

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: ADMIN
实际断言值: true
实际断言值: 1
实际异常: IllegalStateException: Bootstrap email already belongs to a non-admin account
实际断言值: CUSTOMER
~~~

