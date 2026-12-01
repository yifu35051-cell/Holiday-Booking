# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T08:04:36.439554700Z

PASSED = 3；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.management.ManagementApiTest#userDirectoryRequiresAdminAndDoesNotExposePasswords

**输入：** ADMIN和STAFF分别GET /api/v1/admin/users?page=0&size=20；ADMIN再请求size=101

**预期：** ADMIN得到200分页账户且无密码字段；STAFF为403；非法分页422

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/admin/users: HTTP 200 {"data":{"items":[{"id":"2","email":"b8da84dc-9553-4a04-b978-070530a232a7@example.com","displayName":"Test Guest","role":"STAFF"},{"id":"1","email":"97281d36-d0c4-474f-8d69-a8f0555b3118@example.com","displayName":"Test Guest","role":"ADMIN"}],"page":0,"size":20,"total":2},"traceId":"a82d663d-1c1a-4d46-b649-daf41f48b87a"}
GET /api/v1/admin/users: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"3eb9fbac-096f-4edf-a00d-3d6a17a81bbc"}
GET /api/v1/admin/users: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"24cbb115-73c7-4ffc-8b2c-f65a4d0b0e4e"}
~~~

## com.holidaybooking.backend.management.ManagementApiTest#administratorCanMaintainCatalogAndReadAuditWithBoundedPagination

**输入：** 具有数据库ADMIN角色的用户创建房型，再查询房型列表、审计和非法分页

**预期：** 创建200且价格100.00；后台查询200；审计有CREATE_TYPE；size=101返回422和INVALID_PAGINATION

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/room-types: HTTP 200 {"data":{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true},"traceId":"0184e7bc-9b38-4051-9578-5f55d530d9cf"}
GET /api/v1/admin/room-types: HTTP 200 {"data":[{"id":"1","name":"API Suite","description":"Test","capacity":2,"basePrice":"100.00","active":true}],"traceId":"18347bcf-2b83-4a33-b0bc-6ac481615b9a"}
GET /api/v1/admin/audit-logs: HTTP 200 {"data":[{"id":"4","actorId":"3","action":"CREATE_TYPE","resourceType":"ROOM_TYPE","resourceId":"1","detail":"","createdAt":"2026-10-22T00:00:00Z"},{"id":"3","actorId":"4","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"3","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"},{"id":"2","actorId":"1","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"2","detail":"STAFF","createdAt":"2026-10-22T00:00:00Z"},{"id":"1","actorId":"2","action":"CHANGE_ROLE","resourceType":"USER","resourceId":"1","detail":"ADMIN","createdAt":"2026-10-22T00:00:00Z"}],"traceId":"bd2769e2-1a2e-44ab-a0c8-58a38f7edad4"}
GET /api/v1/admin/bookings: HTTP 422 {"code":"INVALID_PAGINATION","message":"page须非负，size须在1到100之间","fieldErrors":[],"traceId":"5ed26453-b72b-4bad-9cb9-2198e53ae053"}
实际断言值: true
~~~

## com.holidaybooking.backend.management.ManagementApiTest#roleChangesImmediatelyAffectAuthorizationAndAreAudited

**输入：** 管理员将测试用户升为 STAFF，再降为 CUSTOMER；测试用户请求后台列表与管理员审计

**预期：** 员工可查后台预订但审计403；降级后旧认证访问后台403；记录本用户的CHANGE_ROLE审计；禁止改自己角色

**执行状态：** PASSED

**实际输出：**

~~~text
PUT /api/v1/admin/users/6/role: HTTP 200 {"data":{"id":"6","email":"ba0e8fb3-fc02-41e8-a612-2455e09a4f8c@example.com","displayName":"Test Guest","role":"STAFF"},"traceId":"7d573e64-ca97-42ef-9840-e3ad9555441d"}
GET /api/v1/admin/bookings: HTTP 200 {"data":{"items":[],"page":0,"size":20,"total":0},"traceId":"91e8a539-79a6-4e2c-9a6d-966b63b6447d"}
GET /api/v1/admin/audit-logs: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"a490b3dc-5cd6-4d79-80fd-1fe32fb196e4"}
GET /api/v1/admin/bookings: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"b6bb2ab2-3200-440e-9b8d-ff610de41e84"}
实际断言值: 2
实际异常: DomainException: 不能修改自己的角色
业务错误码: SELF_ROLE_CHANGE
~~~

