# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T12:26:43.936227400Z

PASSED = 3；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.management.ManagementApiTest#userDirectoryRequiresAdminAndDoesNotExposePasswords

**输入：** ADMIN和STAFF分别GET /api/v1/admin/users?page=0&size=20；ADMIN再请求size=101

**预期：** ADMIN得到200分页账户且无密码字段；STAFF为403；非法分页422

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/users: HTTP 200 {"data":{"items":[{"id":"2","email":"bf978e41-d54e-435e-9b21-5a58573364f2@example.com","displayName":"Test Guest","role":"STAFF"},{"id":"1","email":"505cd19e-4471-40fb-b316-3386219d88a0@example.com","displayName":"Test Guest","role":"ADMIN"}],"page":0,"size":20,"total":2},"traceId":"c75e40d3-2d2a-449f-9f13-34010243bbdb"}
GET /api/v1/admin/users: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"945a6139-d014-46b9-a7fc-56f0b122f851"}
GET /api/v1/admin/users: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"5c0e0483-e9f8-49be-a193-5e6a2c2d295a"}
~~~

## com.holidaybooking.backend.management.ManagementApiTest#administratorCanMaintainCatalogAndReadAuditWithBoundedPagination

**输入：** 具有数据库ADMIN角色的用户创建房型，再查询房型列表、审计和非法分页

**预期：** 创建200且价格100.00；后台查询200；审计有CREATE_TYPE；size=101返回422和INVALID_PAGINATION

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/room-types: HTTP 200 {"data":{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true},"traceId":"232aae2c-5e55-454a-844b-5e8d12d72a76"}
GET /api/v1/admin/room-types: HTTP 200 {"data":[{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true}],"traceId":"2b7408a1-a143-42b7-87ea-36ed7e2504ef"}
GET /api/v1/admin/audit-logs: HTTP 200 {"data":[{"id":"4","actorId":"3","action":"CREATE_TYPE","resourceType":"ROOM_TYPE","resourceId":"1","detail":"","createdAt":"2026-10-22T00:00:00Z"},{"id":"3","actorId":"4","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"3","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"},{"id":"2","actorId":"1","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"2","detail":"STAFF","createdAt":"2026-10-22T00:00:00Z"},{"id":"1","actorId":"2","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"1","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"}],"traceId":"4ffd8c12-cb1f-4816-a20d-f5b4dedc65b3"}
GET /api/v1/admin/bookings: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"5ea239cf-c9cc-4ab5-849c-2b49660dc6db"}
实际断言值: true
~~~

## com.holidaybooking.backend.management.ManagementApiTest#roleChangesImmediatelyAffectAuthorizationAndAreAudited

**输入：** 管理员将测试用户升为 STAFF，再降为 CUSTOMER；测试用户请求后台列表与管理员审计

**预期：** 员工可查后台预订但审计403；降级后旧认证访问后台403；记录本用户的CHANGE_ROLE审计；禁止改自己角色

**执行状态：** PASSED

**实际输出：**

~~~text
PUT /api/v1/admin/users/6/role: HTTP 200 {"data":{"id":"6","email":"a1024ec0-bed7-4c48-93e2-0225d29ac332@example.com","displayName":"Test Guest","role":"STAFF"},"traceId":"7deb90f1-da3f-4e44-aa96-956d7627132f"}
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"308838e4-dbb7-4009-89c7-fce275930019"}
GET /api/v1/admin/audit-logs: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"8a29c551-192f-42ae-965a-522110360eb1"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"605de977-973e-4d5b-8d77-d73655d30fe5"}
实际断言值: 2
实际异常: DomainException: 不能修改自己的角色
业务错误码: SELF_ROLE_CHANGE
~~~

