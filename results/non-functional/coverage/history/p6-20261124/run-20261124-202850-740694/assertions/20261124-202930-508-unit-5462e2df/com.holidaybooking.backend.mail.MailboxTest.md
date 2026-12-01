# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T12:29:30.492977200Z

PASSED = 6；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.mail.MailboxTest#bookingNotificationsAppearInTheSameInbox

**输入：** 创建客户预订并用mock支付，联系邮箱为该客户注册邮箱；确认通知SMTP返回SENT

**预期：** 确认通知以N前缀显示于客户邮箱，正文可读，可标已读及删除；管理员仍可查，陌生人不可查

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1
实际断言值: N1
实际断言值: 您好，Guest。

预订编号：1
入住：2026-11-10
离店：2026-11-12
预订总额：CNY 200.10

请凭预订信息联系酒店。此邮件由 Holiday Booking 酒店统一发信地址发送。

实际断言值: 0
实际断言值: 0
实际断言值: SYSTEM
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
~~~

## com.holidaybooking.backend.mail.MailboxTest#rolesExchangeMailOnlyAfterAcceptance

**输入：** CUSTOMER向STAFF发送主题Arrival question、正文Please confirm check-in time.；STAFF回复；ADMIN向CUSTOMER发信

**预期：** 初始READY且收件箱为空；投递后SENT、未读1；回复关联原信；三角色均可发信，陌生人不能读取

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: READY
实际断言值: 0
实际断言值: SENT
实际断言值: 1
实际断言值: M1
实际断言值: 2
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
~~~

## com.holidaybooking.backend.mail.MailboxTest#httpProtectsRolesCsrfAndAcceptedResponse

**输入：** 匿名GET邮箱；客户和员工GET管理员邮箱；管理员GET管理员邮箱；客户POST邮件分别无CSRF、有CSRF

**预期：** 依次401、403、403、200、403、202；成功返回data.state=READY和M前缀ID

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/mail/messages: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"402da9d5-696c-4a09-8b87-b42b01e2deab"}
GET /api/v1/admin/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"68c52c3c-ce75-47a9-867b-dc6c26fde4a1"}
GET /api/v1/admin/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"6f386a61-a6c7-4508-b59b-8ab2d143f2c2"}
GET /api/v1/admin/mail/messages: HTTP 200 {"data":{"items":[{"id":"N2","kind":"SYSTEM","senderId":null,"recipientId":"1","senderEmail":"SYSTEM","recipientEmail":"b529d1f8-5479-4f8c-ba9f-7fdbd2847a75@example.com","subject":"Holiday Booking 入住提醒","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},{"id":"N1","kind":"SYSTEM","senderId":null,"recipientId":"1","senderEmail":"SYSTEM","recipientEmail":"b529d1f8-5479-4f8c-ba9f-7fdbd2847a75@example.com","subject":"Holiday Booking 预订确认","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":true,"state":"SENT","attempts":1,"lastError":null},{"id":"M3","kind":"PERSONAL","senderId":"7","recipientId":"5","senderEmail":"2e7b7c8a-fb1e-408a-be26-a6e319416142@example.com","recipientEmail":"b8a48b22-0685-49d0-b82b-c3c65d79a448@example.com","subject":"Arrival question","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null},{"id":"M2","kind":"PERSONAL","senderId":"6","recipientId":"5","senderEmail":"8eade32c-4c95-46af-9e01-3f4dd4a8003c@example.com","recipientEmail":"b8a48b22-0685-49d0-b82b-c3c65d79a448@example.com","subject":"Re: Arrival question","body":null,"replyToId":"M1","createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null},{"id":"M1","kind":"PERSONAL","senderId":"5","recipientId":"6","senderEmail":"b8a48b22-0685-49d0-b82b-c3c65d79a448@example.com","recipientEmail":"8eade32c-4c95-46af-9e01-3f4dd4a8003c@example.com","subject":"Arrival question","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null}],"page":0,"size":20,"total":5},"traceId":"b5fd1f14-b666-4f8f-a82e-7d78cd2d6d00"}
POST /api/v1/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"258946d3-b3bd-4ece-b573-76efb49a0c2f"}
POST /api/v1/mail/messages: HTTP 202 {"data":{"id":"M4","kind":"PERSONAL","senderId":"9","recipientId":"10","senderEmail":"e356eed4-2c04-432b-a134-be05a5b05d91@example.com","recipientEmail":"d89f96f0-cb4c-41c6-8aa8-4d5b200bfb73@example.com","subject":"Arrival question","body":"Please confirm check-in time.","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"e762ed06-a624-44ae-ad89-f60d7ba4c09c"}
~~~

## com.holidaybooking.backend.mail.MailboxTest#uncertainDeliveryRequiresExplicitRetry

**输入：** SMTP首次RETRY；推进1分钟后UNKNOWN；尝试不确认和确认重复风险的手动重试；最终SMTP接受

**预期：** 重试到期前不投递；UNKNOWN不自动重发；未确认拒绝，确认后READY，最终SENT且收件人未读1

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: RETRY
实际断言值: UNKNOWN
实际异常: DomainException: 仅失败邮件可重试；UNKNOWN须确认可能重复投递
业务错误码: MAIL_NOT_RETRYABLE
实际断言值: READY
实际断言值: 1
~~~

## com.holidaybooking.backend.mail.MailboxTest#idempotencyValidationAndRateLimitPreventBadMessages

**输入：** 同幂等键重复提交同一邮件，再改正文重用；未知邮箱、CRLF主题、错误回复对象；同一客户创建第31封邮件

**预期：** 重复返回同一ID且仅1条；变更内容、未知邮箱、注入、错回复均拒绝；每小时最多30封

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: M6
实际断言值: 1
实际异常: DomainException: 同一幂等键不能用于不同请求
业务错误码: IDEMPOTENCY_CONFLICT
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 主题1至200字符且无换行，正文1至10000字符，仅支持纯文本
业务错误码: MAIL_CONTENT
实际异常: DomainException: 只能回复本人收到的用户邮件，收件人必须是原发件人
业务错误码: MAIL_REPLY
实际异常: DomainException: 每小时最多发送30封邮件
业务错误码: MAIL_RATE_LIMIT
实际断言值: 30
~~~

## com.holidaybooking.backend.mail.MailboxTest#readTrashAndAdminInspectionAreIndependent

**输入：** 客户邮件投递给员工；管理员读正文；员工标已读、未读、移入INBOX回收站及恢复；客户删除SENT副本

**预期：** 管理员读取不改变未读；员工已读后0、未读后1；各自删除互不影响；管理员始终可见正文，列表无正文

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: Please confirm check-in time.
实际断言值: 1
实际断言值: 0
实际断言值: 1
实际断言值: 1
实际断言值: 1
实际断言值: 1
实际断言值: true
~~~

