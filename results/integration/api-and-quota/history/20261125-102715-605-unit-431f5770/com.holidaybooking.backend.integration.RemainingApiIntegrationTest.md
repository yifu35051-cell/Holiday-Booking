# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-25T02:27:15.576942Z

PASSED = 5；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#mailboxReadVisibilityAndRecoveryContracts

**输入：** Recipient reads and archives a delivered message, then owner and admin retry separate UNKNOWN messages

**预期：** Only valid owners or admins can act; unread count changes only for recipient; retry requires CSRF and explicit acknowledgement

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/mail/messages/M1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"0d8c87c9-0690-4016-8f1e-d85c09591ec9"}
GET /api/v1/mail/messages/M1: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:27:41.302142Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"4fc4f57c-d03d-427c-b2f5-87e353d533a7"}
GET /api/v1/mail/unread-count: HTTP 200 {"data":{"count":1},"traceId":"bbf5289a-d1dd-47f5-b597-a20a8fc21c4d"}
PUT /api/v1/mail/messages/M1/read: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:27:41.302142Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"e9af1aff-3bd6-469f-9ee3-ae12aa6a2121"}
GET /api/v1/mail/unread-count: HTTP 200 {"data":{"count":0},"traceId":"69fd01c5-8f73-4019-aff3-f09d44639b5c"}
PUT /api/v1/mail/messages/M1/visibility: HTTP 200 {"data":null,"traceId":"3ef02aa2-058b-4ce0-8e39-571e0abd0bc3"}
PUT /api/v1/mail/messages/M1/visibility: HTTP 200 {"data":null,"traceId":"5902c440-fda4-4fef-908b-9429b5c37c77"}
GET /api/v1/admin/mail/messages/M1: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:27:41.302142Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"4be7941c-1608-484b-9ab9-a2dc1e79155f"}
GET /api/v1/admin/mail/messages/M1: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"3ac5f47f-1d4e-49f3-8c3c-76db7d0401c2"}
POST /api/v1/mail/messages/M2/retry: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"e4371492-1a9d-4045-8c0a-5631becb8bf5"}
POST /api/v1/mail/messages/M2/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"2a2c0280-2d5e-43b0-8143-1ad91ac1ba3f"}
POST /api/v1/mail/messages/M2/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"dd44e1f6-24be-4523-b970-4620c5196cf3"}
POST /api/v1/mail/messages/M2/retry: HTTP 200 {"data":{"id":"M2","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"25a5b5cc-441c-45b3-8a4d-1a4008150100"}
POST /api/v1/mail/messages/M2/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"c7831349-82d5-47d9-81f5-322383f68e41"}
POST /api/v1/mail/messages/M2/retry: HTTP 200 {"data":{"id":"M2","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"2603ab8a-0a1f-43a6-b32b-741683ccaa10"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"313abb5c-7f57-40b3-a099-1297999cf4b5"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"b484e740-9fe6-4371-abce-57f21392ecfb"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"b84afcc1-bc78-4e70-aca0-d906f4ed9c1f"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 200 {"data":{"id":"M3","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"c5898b1c-1c5d-41b1-9480-40ec1fd676de"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"01541fb3-1648-44e0-9f10-1cb89bbe3703"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 200 {"data":{"id":"M3","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"c7dbc060-8029-48ed-bdf0-892b3d41ce23@example.com","recipientEmail":"d55ff297-7219-40fe-9b7b-a00cee474b94@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"cd08317f-5339-4a7f-834a-4e05dc8be387"}
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#planRetirementAndRefundOwnership

**输入：** Administrator retires a membership plan, then a paying customer cancels and loads the change and refund independently

**预期：** Staff cannot retire the plan; customer can read and refresh their own refund only; exactly one refund reaches the ledger

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/membership-plans: HTTP 200 {"data":{"id":"2","name":"Fixture plan","fee":"20.00","discountRatio":"0.9000","durationDays":90},"traceId":"44aed693-9f79-48f0-b983-34764b5e0b5e"}
DELETE /api/v1/admin/membership-plans/2: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"3ac75dc8-a386-4a7f-b0bb-a2bc5aefe5aa"}
DELETE /api/v1/admin/membership-plans/2: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"19857748-91be-43bb-a8f8-730734465901"}
DELETE /api/v1/admin/membership-plans/2: HTTP 200 {"data":null,"traceId":"6bcc122b-5fb9-47b3-a79e-e5260d26717b"}
GET /api/v1/bookings/1/changes/1: HTTP 200 {"data":{"id":"1","bookingId":"1","sourceRevision":1,"kind":"CANCEL","state":"APPLIED","priceDifference":"-200.10","currency":"CNY","expiresAt":"2026-10-22T00:10:00Z","paymentOrderId":null,"proposedStay":null,"refunds":[{"id":"1","userId":"5","changeId":"1","requestNo":"RF756318b96784420891b8d4b986cef0b9","outTradeNo":"HBe63d0bb101c24427bef5f22f88d4ae5a","provider":"MOCK","amount":"200.10","state":"PENDING","detail":null}]},"traceId":"5147d2d2-c4da-4d15-b770-fc45bf27208b"}
GET /api/v1/bookings/1/changes/1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"255bec8c-1ed8-4bd7-b7db-f13e09177242"}
GET /api/v1/refunds/1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"72206b69-1b31-4167-998a-8d74dfaebdf3"}
GET /api/v1/refunds/1: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF756318b96784420891b8d4b986cef0b9","outTradeNo":"HBe63d0bb101c24427bef5f22f88d4ae5a","provider":"MOCK","amount":"200.10","state":"PENDING","detail":null},"traceId":"6fb201f7-7208-4b64-8539-84d2bfb66de6"}
POST /api/v1/refunds/1/refresh: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"81524b4d-d2ff-4c74-808c-24c4ab8a06e0"}
POST /api/v1/refunds/1/refresh: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF756318b96784420891b8d4b986cef0b9","outTradeNo":"HBe63d0bb101c24427bef5f22f88d4ae5a","provider":"MOCK","amount":"200.10","state":"SUCCEEDED","detail":"Provider confirmed refund"},"traceId":"0a605d50-295b-4961-b1e9-93ab526b6235"}
POST /api/v1/refunds/1/refresh: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF756318b96784420891b8d4b986cef0b9","outTradeNo":"HBe63d0bb101c24427bef5f22f88d4ae5a","provider":"MOCK","amount":"200.10","state":"SUCCEEDED","detail":"Provider confirmed refund"},"traceId":"ebf5e5c9-fdb2-477a-85b7-0bb57e6ea15c"}
实际断言值: 1
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#staffRoomLifecycleAndConflict

**输入：** Staff creates a block, tries the same dates again, releases it and changes room activity; customer and no-CSRF controls

**预期：** Valid operations succeed, overlap is 409, missing authorization or CSRF is 403, and exactly one block is retained as released

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/rooms/2/blocks: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"9cd7f21f-d23e-4062-bd6e-8b4f51645c98"}
POST /api/v1/admin/rooms/2/blocks: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"50fbaedc-a19a-40bb-ac6f-17b59ed7e2e7"}
POST /api/v1/admin/rooms/2/blocks: HTTP 200 {"data":"1","traceId":"67f58c24-75e8-48ac-aee5-cea2b7f748ce"}
POST /api/v1/admin/rooms/2/blocks: HTTP 409 {"code":"DATA_CONFLICT","message":"数据已变化或与现有记录冲突，请刷新后重试","fieldErrors":[],"traceId":"689be21d-a341-4aae-b012-215c803d8727"}
DELETE /api/v1/admin/room-blocks/1: HTTP 200 {"data":null,"traceId":"527bc622-52ab-424c-ae96-73827e8f1db2"}
PATCH /api/v1/admin/rooms/2/active: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-c0d65e7b-3c1","active":false},"traceId":"dbf926e7-34e4-4492-bd87-a31198b51511"}
PATCH /api/v1/admin/rooms/2/active: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-c0d65e7b-3c1","active":true},"traceId":"fd325392-8cb6-4ff4-9c02-ff766dff6f34"}
DELETE /api/v1/admin/rooms/2: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-c0d65e7b-3c1","active":false},"traceId":"1cd91ac5-bd7b-4341-9aa5-81b892cc1b43"}
实际断言值: 1
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#adminAndStaffRecoveryDoesNotForcePayment

**输入：** Seed one UNKNOWN notification, one payment exception and an exhausted recovery entry

**预期：** Only allowed roles with CSRF can acknowledge, review and release; original payment stays pending and each action is audited

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/notifications/3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"e9225d46-aad2-4630-b336-6ff60947f65d"}
POST /api/v1/admin/notifications/3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"067247d3-b4e8-4347-8daa-92b01eff4795"}
POST /api/v1/admin/notifications/3/retry: HTTP 409 {"code":"NOT_RETRYABLE","message":"仅失败任务可重试；未知状态需要明确确认重复发送风险","fieldErrors":[],"traceId":"ad77b909-17a5-45aa-ab79-238f7b897761"}
POST /api/v1/admin/notifications/3/retry: HTTP 200 {"data":null,"traceId":"b7a7c319-1950-469a-9e99-41259e6f51fd"}
POST /api/v1/admin/notifications/3/retry: HTTP 409 {"code":"NOT_RETRYABLE","message":"仅失败任务可重试；未知状态需要明确确认重复发送风险","fieldErrors":[],"traceId":"a42858e0-9364-499d-a849-863f84e38167"}
POST /api/v1/admin/notifications/3/retry: HTTP 200 {"data":null,"traceId":"a5152b21-c0c5-451f-9025-ce199f57a1fe"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"41595875-b9d9-4302-81c1-60e40495e031"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"aa39f185-25a8-4619-adc2-fa5053df4426"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 200 {"data":null,"traceId":"40e05e2d-4602-4dbc-886d-c6fedf3fa9db"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 409 {"code":"EXCEPTION_STATE","message":"异常不存在或已经处理","fieldErrors":[],"traceId":"b471d538-e709-4d59-bafb-c43605cf6813"}
GET /api/v1/admin/integrations/recovery: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"7f1d5c7d-1474-4cce-b649-b71d729d1f73"}
POST /api/v1/admin/integrations/recovery/bad-key/release: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"9a9f36ef-79c0-4b88-9c7e-e29968aecb9e"}
GET /api/v1/admin/integrations/recovery: HTTP 200 {"data":[{"key":"PAYMENT:3","failures":8,"nextAttemptAt":"2026-11-25T02:27:48.138397Z","manualReview":true}],"traceId":"2dea87ec-f0d7-439c-a6a9-ffecf8a62c9a"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"81a900e6-7e45-49c1-88c0-4dfa9e25f6b5"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"c3f2749a-18a9-470f-85f1-736c585b4718"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 200 {"data":true,"traceId":"2fd0ed64-ea55-49c2-8d87-89ba9663fb0c"}
实际断言值: 0
GET /api/v1/admin/integrations/recovery: HTTP 200 {"data":[{"key":"REFUND:2","failures":8,"nextAttemptAt":"2026-11-25T02:27:48.239609Z","manualReview":true}],"traceId":"f682ee68-eabe-494f-990d-2807d19970dc"}
POST /api/v1/admin/integrations/recovery/REFUND:2/release: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"01db83d9-27a4-4547-acf4-521bb6b5d295"}
POST /api/v1/admin/integrations/recovery/REFUND:2/release: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"4a4d7e04-0180-4a2d-85ab-d4cead592d3e"}
POST /api/v1/admin/integrations/recovery/REFUND:2/release: HTTP 200 {"data":true,"traceId":"70e92f1e-7acf-478d-a1bf-3be278f4a41b"}
实际断言值: 0
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#personalMailCannotConsumeTheNotificationReserve

**输入：** Shared daily quota 5, used 3, two queued personal messages and a due confirmation

**预期：** One personal send reaches 4; the other waits without an attempt; the reserved confirmation reaches 5

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 5
~~~

