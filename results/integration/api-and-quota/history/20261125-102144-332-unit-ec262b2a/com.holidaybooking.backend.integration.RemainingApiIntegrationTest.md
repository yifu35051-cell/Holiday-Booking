# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-25T02:21:44.307445700Z

PASSED = 5；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#mailboxReadVisibilityAndRecoveryContracts

**输入：** Recipient reads and archives a delivered message, then owner and admin retry separate UNKNOWN messages

**预期：** Only valid owners or admins can act; unread count changes only for recipient; retry requires CSRF and explicit acknowledgement

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/mail/messages/M1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"64aeb1ab-f93e-4605-8664-c956a06649fa"}
GET /api/v1/mail/messages/M1: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"76a2980d-16c3-4d96-af72-1db8987d0920@example.com","recipientEmail":"a5322f9d-919f-4d05-8131-ea20d83e8ec9@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:22:13.095195Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"36672008-df18-447c-923e-f7881f0ee030"}
GET /api/v1/mail/unread-count: HTTP 200 {"data":{"count":1},"traceId":"b75b6d20-fa08-450c-b03d-40bff3964bdd"}
PUT /api/v1/mail/messages/M1/read: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"76a2980d-16c3-4d96-af72-1db8987d0920@example.com","recipientEmail":"a5322f9d-919f-4d05-8131-ea20d83e8ec9@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:22:13.095195Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"a4f82b96-c48a-4c15-b6fa-0a3282dee9a3"}
GET /api/v1/mail/unread-count: HTTP 200 {"data":{"count":0},"traceId":"26bc0eb7-3e9f-43fb-8348-4086a19db4fd"}
PUT /api/v1/mail/messages/M1/visibility: HTTP 200 {"data":null,"traceId":"8c624d3d-4982-44bf-8fb5-5398f8f47ec9"}
PUT /api/v1/mail/messages/M1/visibility: HTTP 200 {"data":null,"traceId":"567c02bf-3ddf-46b4-9086-315e68d6c178"}
GET /api/v1/admin/mail/messages/M1: HTTP 200 {"data":{"id":"M1","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"76a2980d-16c3-4d96-af72-1db8987d0920@example.com","recipientEmail":"a5322f9d-919f-4d05-8131-ea20d83e8ec9@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-11-25T02:22:13.095195Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":0,"lastError":null},"traceId":"8e600c40-0af7-4dfe-99a9-4eb0b1b0cc17"}
GET /api/v1/admin/mail/messages/M1: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"9f0c1d04-07d2-4c9f-941b-57468fd32a92"}
POST /api/v1/mail/messages/M2/retry: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"e2519623-12d1-4333-9d70-26b6b2d25d44"}
POST /api/v1/mail/messages/M2/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"fb109889-0e98-4a6c-b1bd-b6e59135e656"}
POST /api/v1/mail/messages/M2/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"828b0104-6bf7-4104-aa21-2fa7a4f21446"}
POST /api/v1/mail/messages/M2/retry: HTTP 200 {"data":{"id":"M2","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"76a2980d-16c3-4d96-af72-1db8987d0920@example.com","recipientEmail":"a5322f9d-919f-4d05-8131-ea20d83e8ec9@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"354ad7a2-02c7-4224-8cd1-9a78110fc9c9"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"7d707e80-4980-4fa9-a5fc-1df9fdcac52c"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"3c8a2648-71d2-4274-b264-99a105fd627e"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 409 {"code":"MAIL_NOT_RETRYABLE","message":"仅失败邮件可重试；UNKNOWN须确认可能重复投递","fieldErrors":[],"traceId":"4b4fd12b-4a81-4c13-a5c9-8fe9b1aebc83"}
POST /api/v1/admin/mail/messages/M3/retry: HTTP 200 {"data":{"id":"M3","kind":"PERSONAL","senderId":"1","recipientId":"2","senderEmail":"76a2980d-16c3-4d96-af72-1db8987d0920@example.com","recipientEmail":"a5322f9d-919f-4d05-8131-ea20d83e8ec9@example.com","subject":"Fixture subject","body":"Fixture body","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"2f56b9d0-3863-4f9f-a32f-f5e58dd3ecad"}
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#planRetirementAndRefundOwnership

**输入：** Administrator retires a membership plan, then a paying customer cancels and loads the change and refund independently

**预期：** Staff cannot retire the plan; customer can read and refresh their own refund only; exactly one refund reaches the ledger

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/membership-plans: HTTP 200 {"data":{"id":"2","name":"Fixture plan","fee":"20.00","discountRatio":"0.9000","durationDays":90},"traceId":"33200992-4806-4627-86f1-a8641b658f26"}
DELETE /api/v1/admin/membership-plans/2: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"512734b1-788a-4a72-87be-fcc62955f22f"}
DELETE /api/v1/admin/membership-plans/2: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"099023dc-9bd7-4a8b-8a38-143484826e6a"}
DELETE /api/v1/admin/membership-plans/2: HTTP 200 {"data":null,"traceId":"6090b348-32f6-4b9b-a31e-34b0e30c1024"}
GET /api/v1/bookings/1/changes/1: HTTP 200 {"data":{"id":"1","bookingId":"1","sourceRevision":1,"kind":"CANCEL","state":"APPLIED","priceDifference":"-200.10","currency":"CNY","expiresAt":"2026-10-22T00:10:00Z","paymentOrderId":null,"proposedStay":null,"refunds":[{"id":"1","userId":"5","changeId":"1","requestNo":"RF9c21c18660a54b8cb701a4226fd505fc","outTradeNo":"HBb9321e2abe1740f3a827a50e74bc3e4d","provider":"MOCK","amount":"200.10","state":"PENDING","detail":null}]},"traceId":"427ae6b8-4319-47ec-a977-325ced4b1ee4"}
GET /api/v1/bookings/1/changes/1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"e12ad892-adaa-4e54-b473-b86f28006cc8"}
GET /api/v1/refunds/1: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"57f8c194-b611-4f80-a109-023f458e22dc"}
GET /api/v1/refunds/1: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF9c21c18660a54b8cb701a4226fd505fc","outTradeNo":"HBb9321e2abe1740f3a827a50e74bc3e4d","provider":"MOCK","amount":"200.10","state":"PENDING","detail":null},"traceId":"0036e113-f06f-44bc-a50c-1e32a2bc8e0c"}
POST /api/v1/refunds/1/refresh: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"67e1d9c4-d4f7-4a73-8a04-31c90adf2fdb"}
POST /api/v1/refunds/1/refresh: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF9c21c18660a54b8cb701a4226fd505fc","outTradeNo":"HBb9321e2abe1740f3a827a50e74bc3e4d","provider":"MOCK","amount":"200.10","state":"SUCCEEDED","detail":"Provider confirmed refund"},"traceId":"ef14357e-c399-49c1-948f-9c3fee0e2c4b"}
POST /api/v1/refunds/1/refresh: HTTP 200 {"data":{"id":"1","userId":"5","changeId":"1","requestNo":"RF9c21c18660a54b8cb701a4226fd505fc","outTradeNo":"HBb9321e2abe1740f3a827a50e74bc3e4d","provider":"MOCK","amount":"200.10","state":"SUCCEEDED","detail":"Provider confirmed refund"},"traceId":"7e56210f-1b04-4c1d-9345-06efd89b36ea"}
实际断言值: 1
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#staffRoomLifecycleAndConflict

**输入：** Staff creates a block, tries the same dates again, releases it and changes room activity; customer and no-CSRF controls

**预期：** Valid operations succeed, overlap is 409, missing authorization or CSRF is 403, and exactly one block is retained as released

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/rooms/2/blocks: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"bd0a858a-9656-4483-b649-09c044675f86"}
POST /api/v1/admin/rooms/2/blocks: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"975c7557-333a-4ad3-bf3d-b20a0ac62b98"}
POST /api/v1/admin/rooms/2/blocks: HTTP 200 {"data":"1","traceId":"f96e087b-a2c4-47bf-9357-c21437549359"}
POST /api/v1/admin/rooms/2/blocks: HTTP 409 {"code":"DATA_CONFLICT","message":"数据已变化或与现有记录冲突，请刷新后重试","fieldErrors":[],"traceId":"b4c92e80-a01f-46b3-a36c-26bc9250c684"}
DELETE /api/v1/admin/room-blocks/1: HTTP 200 {"data":null,"traceId":"0fb916d5-02e6-450d-9cb5-ecfaea744e87"}
PATCH /api/v1/admin/rooms/2/active: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-e7712ab4-5f3","active":false},"traceId":"e82b37ee-0372-4ebd-8b67-f25adcc1c2cf"}
PATCH /api/v1/admin/rooms/2/active: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-e7712ab4-5f3","active":true},"traceId":"371ef101-0d0e-4bf4-b3ca-37b8c2526075"}
DELETE /api/v1/admin/rooms/2: HTTP 200 {"data":{"id":"2","roomTypeId":"2","number":"QA-e7712ab4-5f3","active":false},"traceId":"3f21617e-37dc-4649-ab3a-1d8774dd9586"}
实际断言值: 1
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#adminAndStaffRecoveryDoesNotForcePayment

**输入：** Seed one UNKNOWN notification, one payment exception and an exhausted recovery entry

**预期：** Only allowed roles with CSRF can acknowledge, review and release; original payment stays pending and each action is audited

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/admin/notifications/3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"e206ec07-a818-4e92-82ac-5b9ae9a78a2d"}
POST /api/v1/admin/notifications/3/retry: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"c82e3ac1-5a2a-4206-a018-5063d6a7c472"}
POST /api/v1/admin/notifications/3/retry: HTTP 409 {"code":"NOT_RETRYABLE","message":"仅失败任务可重试；未知状态需要明确确认重复发送风险","fieldErrors":[],"traceId":"0265327c-0e57-413e-86f9-3090fa76cc64"}
POST /api/v1/admin/notifications/3/retry: HTTP 200 {"data":null,"traceId":"902a3c98-a05a-4891-bab1-98131a8117db"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"df46f5c4-979c-484c-ad14-fe797ce998a1"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"42d11bfc-5c5a-4b35-9d7c-9fe4667ed53e"}
POST /api/v1/admin/payment-exceptions/1/review: HTTP 200 {"data":null,"traceId":"6b1608e1-46dc-4aaf-abc3-1bb9da5887a4"}
GET /api/v1/admin/integrations/recovery: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"6236db2b-e9bb-4971-8460-a67b4ab7eb81"}
GET /api/v1/admin/integrations/recovery: HTTP 200 {"data":[{"key":"PAYMENT:3","failures":8,"nextAttemptAt":"2026-11-25T02:22:20.964285Z","manualReview":true}],"traceId":"91792f12-f04b-42e8-9e83-862615f2c51d"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"c45ed8a9-74ed-4cb5-9bcf-a260831081a4"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"98aa7de3-eb0b-4130-b993-c82daf0b9f27"}
POST /api/v1/admin/integrations/recovery/bad-key/release: HTTP 404 {"code":"NOT_FOUND","message":"记录不存在或无权访问","fieldErrors":[],"traceId":"4eae51bc-87fa-4068-ab44-534a029d7560"}
POST /api/v1/admin/integrations/recovery/PAYMENT:3/release: HTTP 200 {"data":true,"traceId":"e656fcb6-943c-48d5-bef3-623754d1e6da"}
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

