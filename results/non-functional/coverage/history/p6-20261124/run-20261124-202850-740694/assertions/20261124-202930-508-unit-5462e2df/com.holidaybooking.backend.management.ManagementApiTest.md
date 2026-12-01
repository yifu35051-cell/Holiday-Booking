# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T12:29:30.492977200Z

PASSED = 3；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.management.ManagementApiTest#userDirectoryRequiresAdminAndDoesNotExposePasswords

**输入：** ADMIN和STAFF分别GET /api/v1/admin/users?page=0&size=20；ADMIN再请求size=101

**预期：** ADMIN得到200分页账户且无密码字段；STAFF为403；非法分页422

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/users: HTTP 200 {"data":{"items":[{"id":"2","email":"a9e0d0e0-3a46-4c47-b8a1-a50494c8a29e@example.com","displayName":"Test Guest","role":"STAFF"},{"id":"1","email":"4fc28f5a-ebc2-44bf-b878-ba7b52afa405@example.com","displayName":"Test Guest","role":"ADMIN"}],"page":0,"size":20,"total":2},"traceId":"c9132905-83bf-4948-b29d-7e8125f37f72"}
GET /api/v1/admin/users: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"68eb05b8-741d-4557-b6df-6f5cc8c31567"}
GET /api/v1/admin/users: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"24990dcd-099a-4adc-8f5a-74cfd002432f"}
~~~

## com.holidaybooking.backend.management.ManagementApiTest#administratorCanMaintainCatalogAndReadAuditWithBoundedPagination

**输入：** 具有数据库ADMIN角色的用户创建房型，再查询房型列表、审计和非法分页

**预期：** 创建200且价格100.00；后台查询200；审计有CREATE_TYPE；size=101返回422和INVALID_PAGINATION

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/room-types: HTTP 200 {"data":{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true},"traceId":"d081fd12-8273-4280-a32d-a16dd6fcd848"}
GET /api/v1/admin/room-types: HTTP 200 {"data":[{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true}],"traceId":"b5cb156e-3781-41c2-8063-7fad9522a26e"}
GET /api/v1/admin/audit-logs: HTTP 200 {"data":[{"id":"4","actorId":"3","action":"CREATE_TYPE","resourceType":"ROOM_TYPE","resourceId":"1","detail":"","createdAt":"2026-10-22T00:00:00Z"},{"id":"3","actorId":"4","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"3","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"},{"id":"2","actorId":"1","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"2","detail":"STAFF","createdAt":"2026-10-22T00:00:00Z"},{"id":"1","actorId":"2","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"1","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"}],"traceId":"4ceaf275-d4d7-428e-8fbc-7fb2fa58ec4a"}
GET /api/v1/admin/bookings: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"2e95947d-36ec-4c96-acef-7c629eea797b"}
实际断言值: true
~~~

## com.holidaybooking.backend.management.ManagementApiTest#roleChangesImmediatelyAffectAuthorizationAndAreAudited

**输入：** 管理员将测试用户升为 STAFF，再降为 CUSTOMER；测试用户请求后台列表与管理员审计

**预期：** 员工可查后台预订但审计403；降级后旧认证访问后台403；记录本用户的CHANGE_ROLE审计；禁止改自己角色

**执行状态：** PASSED

**实际输出：**

~~~text
PUT /api/v1/admin/users/6/role: HTTP 200 {"data":{"id":"6","email":"f49909e8-de56-4dda-8e9c-be1e45686539@example.com","displayName":"Test Guest","role":"STAFF"},"traceId":"6957e812-39a8-4eae-b3a1-cfd868394cd3"}
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"4d323420-4fc5-41fd-aa8c-892d4c2bd409"}
GET /api/v1/admin/audit-logs: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"9f1d2d5d-003d-47c7-b6f7-13a82c6f21f0"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"d0e85352-891e-4ef6-87af-71405d659e5b"}
实际断言值: 2
实际异常: DomainException: 不能修改自己的角色
业务错误码: SELF_ROLE_CHANGE
~~~

