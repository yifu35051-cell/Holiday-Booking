# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T08:04:36.439554700Z

PASSED = 85；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.booking.BookingChangeTest#ownershipAndTwentyFourHourBoundaryAreEnforced

**输入：** 他人尝试取消；本人在入住前24小时报价，再推进1秒提交

**预期：** 他人NOT_FOUND；24小时整允许报价；不足24小时NOTICE_PERIOD，原预订及库存不变

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 取消和改订需至少提前24小时
业务错误码: NOTICE_PERIOD
实际断言值: 2
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#supplementKeepsOriginalUntilPaidAndRefundsAcrossPayments

**输入：** 两晚200.10改为三晚300.15；支付补款100.05后取消整单

**预期：** 补款前原revision=1且BOOKED=2、HELD=1；补款后revision=2、BOOKED=3；取消退款合计300.15分配到两笔支付

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: AWAITING_PAYMENT
实际断言值: 1
实际断言值: 2
实际断言值: 1
实际断言值: 2
实际断言值: 3
实际断言值: 2
实际断言值: 300.15
实际断言值: SUCCEEDED
实际断言值: SUCCEEDED
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#changeHistoryRemainsOwnedAndPaginated

**输入：** 客户为本人未付款订单创建取消报价；本人分页查看changes；另一个客户读取同订单changes

**预期：** 本人total=1且返回报价ID；其他客户拒绝，不能通过历史列表越权

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1
实际断言值: 4
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#expiredSupplementOnlyReleasesAdditionalNights

**输入：** 两晚改三晚，未发起补款；时钟推进16分钟后刷新补款单

**预期：** 变更EXPIRED；原预订CONFIRMED且revision=1；保留2晚BOOKED，仅释放新增HELD

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: EXPIRED
实际断言值: CONFIRMED
实际断言值: 1
实际断言值: 2
实际断言值: 0
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#unpaidCancellationIsIdempotentAndReleasesInventory

**输入：** 100.05/晚、两晚未付款预订；取消报价后以相同幂等键提交两次

**预期：** 同一变更APPLIED；预订CANCELLED；应付单EXPIRED；占房0；无退款

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 6
实际断言值: APPLIED
实际断言值: CANCELLED
实际断言值: EXPIRED
实际断言值: 0
实际断言值: []
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#cheaperAmendmentReusesOwnRoomAndPreservesHistory

**输入：** 已支付两晚200.10；同一房间改成一晚100.05；新入住仍11月10日

**预期：** APPLIED；revision=2；仅1晚BOOKED；差价-100.05；退款PENDING；退款完成前禁止再次变更

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: -100.05
实际断言值: APPLIED
实际断言值: 2
实际断言值: 1
实际断言值: 2
实际异常: DomainException: 请先完成当前补款或退款
业务错误码: CHANGE_IN_PROGRESS
实际断言值: SUCCEEDED
实际断言值: -100.05
~~~

## com.holidaybooking.backend.booking.BookingChangeTest#paidCancellationReservesAndRefundsExactlyOnce

**输入：** 已支付200.10的两晚预订；取消后刷新同一退款两次

**预期：** 取消释放所有BOOKED；退款先PENDING再SUCCEEDED；金额200.10；mock_refund仅一条

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 0
实际断言值: 200.10
实际断言值: PENDING
实际断言值: SUCCEEDED
实际断言值: 1
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#multiTypeFailureRollsBackConsumptionAndAnyInventoryChanges

**输入：** 两个房型报价后封住第二房型，再创建预订

**预期：** 整笔失败；报价consumed_at为空；第一房型仍可用

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 房间已被其他顾客预订
业务错误码: NO_AVAILABILITY
实际断言值: null
实际断言值: [Availability[roomType=TypeView[id=2, name=Garden 70dbd204-cc19-4d4c-ae56-a9bfb4abf46c, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=5, name=Garden 8d583838-89b5-444d-83c3-9cfcda96992c, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=7, name=Garden a885e290-fe0f-468d-b954-c24502a6dbcb, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=8, name=Garden cfe1ce61-8e5a-474b-955e-bf8208bdaf0a, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10]]
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#ownershipAndOccupiedRoomProtectionApplyInServices

**输入：** 其他用户读取预订/应付单；尝试停用有未来占用的实体房

**预期：** 越权读取和停用操作均被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 存在未来占用，不能停用房间
业务错误码: OCCUPIED
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#competingCustomersCannotBothBookTheLastRoom

**输入：** 两个用户持有同一房型报价，同时提交最后1间房的2晚预订

**预期：** 并发结果恰好一个true一个false；库存表只有2个夜记录

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [true, false]
实际断言值: 2
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#pendingBookingPreservesQuoteAndSupportsFilteredQueries

**输入：** 100.05/晚、住2晚的报价；报价后改当前房价999；相同幂等键重复下单

**预期：** 报价和订单仍200.10；PENDING_PAYMENT；同键同ID；列表按用户/状态/日期筛选；非法分页拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1
实际断言值: 200.10
实际断言值: PENDING_PAYMENT
实际断言值: 10
实际断言值: 1
实际断言值: 0
实际异常: DomainException: page须非负，size须在1到100之间
业务错误码: INVALID_PAGINATION
实际异常: DomainException: 日期筛选范围无效
业务错误码: DATE_RANGE
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#quoteLimitsAndOwnershipAreEnforced

**输入：** 重复房型选择、每间3人但容量2、请求11间以及他人消费本人的报价

**预期：** 非法选择/容量/数量返回业务异常；他人消费报价NOT_FOUND，报价仍可由本人成功下单

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 房型不能重复，间数必须为正数
业务错误码: SELECTION
实际异常: DomainException: 房型不可订或每间人数超出容量
业务错误码: CAPACITY
实际异常: DomainException: 房型不能重复，间数必须为正数
业务错误码: SELECTION
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际断言值: PENDING_PAYMENT
~~~

## com.holidaybooking.backend.booking.BookingServiceTest#expiredQuoteAndChangedIdempotencyPayloadAreRejected

**输入：** 报价后推进11分钟；新报价下单后同键更改联系人

**预期：** 分别拒绝过期报价和不同内容复用幂等键

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 报价已过期，请重新报价
业务错误码: QUOTE_EXPIRED
实际异常: DomainException: 同一幂等键不能用于不同请求
业务错误码: IDEMPOTENCY_CONFLICT
~~~

## com.holidaybooking.backend.catalog.CatalogServiceTest#dailyFreeCountsDoNotImplyAContinuousAvailableRoom

**输入：** 2间实体房，在2晚中分别封住不同一晚

**预期：** 没有完整连续可住房；创建报价被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [Availability[roomType=TypeView[id=2, name=Garden 70dbd204-cc19-4d4c-ae56-a9bfb4abf46c, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=5, name=Garden 8d583838-89b5-444d-83c3-9cfcda96992c, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=7, name=Garden a885e290-fe0f-468d-b954-c24502a6dbcb, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=8, name=Garden cfe1ce61-8e5a-474b-955e-bf8208bdaf0a, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10], Availability[roomType=TypeView[id=14, name=Garden 143b1c78-fb61-4c32-a37e-a6f37fa448c5, description=Garden view, capacity=2, basePrice=100.05, active=true], availableRooms=1, nights=2, totalPerRoom=200.10]]
实际异常: DomainException: 所选日期没有足够的连续可住房间
业务错误码: NO_AVAILABILITY
~~~

## com.holidaybooking.backend.catalog.CatalogServiceTest#inactiveTypesAreHiddenAndPartyLimitsAreValidated

**输入：** 创建房型后停用；分别调用公开列表、后台列表和详情

**预期：** 公开列表不显示，后台保留，详情NOT_FOUND；非法人数和房间数被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: false
实际断言值: true
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 人数或间数不合法
业务错误码: INVALID_PARTY
实际异常: DomainException: 人数或间数不合法
业务错误码: INVALID_PARTY
~~~

## com.holidaybooking.backend.catalog.CatalogServiceTest#ratesBlocksAndRoomLifecycleUpdateAvailability

**输入：** 2间房，基础价改220，首晚覆盖300，住2晚；随后封房、解除、停用和启用实体房

**预期：** 总价520.00；库存2→1→2→1→2；封房历史保留；重复封房冲突

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 520.00
实际断言值: 2
实际断言值: [{id=4, start_date=2026-11-10, end_date=2026-11-12, reason=Maintenance, released=false}]
实际断言值: 1
实际异常: DuplicateKeyException: PreparedStatementCallback; SQL [insert into room_night(room_id,stay_date,state,block_id) values(?,?,'BLOCKED',?)]; Duplicate entry '19-2026-11-10' for key 'room_night.PRIMARY'
实际断言值: 2
实际断言值: false
实际断言值: 1
实际断言值: true
实际断言值: [RoomView[id=19, roomTypeId=17, number=60e736ce-3077-4b65-b, active=true], RoomView[id=20, roomTypeId=17, number=085734f2-8611-4a1a-b, active=true]]
实际断言值: 2
~~~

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

## com.holidaybooking.backend.identity.IdentityServiceTest#registrationNormalizesEmailHashesPasswordAndRejectsInvalidAccounts

**输入：** 大小写混合邮箱、合法测试密码、重复注册和短密码

**预期：** 邮箱归一化、角色 CUSTOMER、密码为 BCrypt 且可匹配；重复邮箱和短密码被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: guest-928aecd1-b4aa-4f0b-b07f-99c5be6adf64@example.com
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

## com.holidaybooking.backend.integration.BusinessFlowTest#bookingSnapshotPaymentAndNotificationsFormOneConsistentFlow

**输入：** 100.05元/晚住2晚，报价后改价999，重复下单，模拟付款并调度通知

**预期：** 快照200.10；同键同ID；支付SUCCEEDED、预订CONFIRMED；2个库存夜、2个任务；确认SIMULATED；D1为11月9日01:00 UTC

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 200.10
实际断言值: 200.10
实际断言值: 13
实际异常: DomainException: 报价已被使用
业务错误码: QUOTE_CONSUMED
实际断言值: SUCCEEDED
实际断言值: CONFIRMED
实际断言值: 2
实际断言值: 2
实际断言值: SIMULATED
实际断言值: 2026-11-09T01:00
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#personalMailUsesAuthenticatedReplyToAndConfiguredFrom

**输入：** smtp模式，MAIL_FROM=system@qq.com；用户customer@qq.com发给staff@qq.com，主题Question、正文Hello

**预期：** SENT；SMTP From为系统地址、Reply-To为客户地址、To为员工地址，主题正文原样传递

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SENT
实际断言值: system@qq.com
实际断言值: customer@qq.com
实际断言值: [staff@qq.com]
实际断言值: Question
实际断言值: Hello
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#explicitSmtpRejectionsAreDifferentFromAmbiguousDelivery

**输入：** 4xx, 5xx, QUIT error and post-DATA timeout wrapped in Spring Mail exceptions

**预期：** Temporary refusal retries, permanent refusal fails, ambiguous submission remains UNKNOWN

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: RETRY
实际断言值: FAILED
实际断言值: RETRY
实际断言值: UNKNOWN
实际断言值: UNKNOWN
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#localAndRestrictedModesDoNotSendMail

**输入：** 同一邮件任务分别采用log、disabled和smtp但收件人不在允许名单的配置

**预期：** 依次SIMULATED、FAILED、FAILED；均不调用SMTP发送器

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SIMULATED
实际断言值: FAILED
实际断言值: FAILED
~~~

## com.holidaybooking.backend.mail.EmailAdapterTest#smtpOutcomesDistinguishAcceptanceRetryAndUncertainty

**输入：** SMTP发送器依次正常返回、抛认证失败、抛发送结果未知异常

**预期：** 依次SENT、FAILED、UNKNOWN；SENT只代表SMTP接受，不代表最终收件

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SENT
实际断言值: FAILED
实际断言值: UNKNOWN
~~~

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
GET /api/v1/mail/messages: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"9f2238a9-1cbb-43c4-b1d5-1520f34518f4"}
GET /api/v1/admin/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"0bf963ca-20c1-4d85-9e21-b06bbe8a4b0c"}
GET /api/v1/admin/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权执行此操作","fieldErrors":[],"traceId":"0e14aca4-4919-4ecc-800b-2527969de3b9"}
GET /api/v1/admin/mail/messages: HTTP 200 {"data":{"items":[{"id":"N2","kind":"SYSTEM","senderId":null,"recipientId":"1","senderEmail":"SYSTEM","recipientEmail":"3dfa7a84-58d3-44ee-a95b-400a587adf15@example.com","subject":"Holiday Booking 入住提醒","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},{"id":"N1","kind":"SYSTEM","senderId":null,"recipientId":"1","senderEmail":"SYSTEM","recipientEmail":"3dfa7a84-58d3-44ee-a95b-400a587adf15@example.com","subject":"Holiday Booking 预订确认","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":"2026-10-22T00:00:00Z","senderDeleted":false,"recipientDeleted":true,"state":"SENT","attempts":1,"lastError":null},{"id":"M3","kind":"PERSONAL","senderId":"7","recipientId":"5","senderEmail":"78d9de2d-e398-47f8-81c6-7631a9706269@example.com","recipientEmail":"3351cee1-13c9-4910-bb47-7195b9bab147@example.com","subject":"Arrival question","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null},{"id":"M2","kind":"PERSONAL","senderId":"6","recipientId":"5","senderEmail":"67d3a8c6-6010-4aff-9bf2-286de3cfa565@example.com","recipientEmail":"3351cee1-13c9-4910-bb47-7195b9bab147@example.com","subject":"Re: Arrival question","body":null,"replyToId":"M1","createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null},{"id":"M1","kind":"PERSONAL","senderId":"5","recipientId":"6","senderEmail":"3351cee1-13c9-4910-bb47-7195b9bab147@example.com","recipientEmail":"67d3a8c6-6010-4aff-9bf2-286de3cfa565@example.com","subject":"Arrival question","body":null,"replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":"2026-10-22T00:00:00Z","readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"SENT","attempts":1,"lastError":null}],"page":0,"size":20,"total":5},"traceId":"b5bced93-02c6-470b-bd6a-7423def051c7"}
POST /api/v1/mail/messages: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"1ac8b4c9-fe03-4639-adb4-5dce4b3e3741"}
POST /api/v1/mail/messages: HTTP 202 {"data":{"id":"M4","kind":"PERSONAL","senderId":"9","recipientId":"10","senderEmail":"b72445c1-0b92-445d-887e-e8a7b2f6d090@example.com","recipientEmail":"5ed3c5b9-0fa4-4a82-84c5-5f4b3040596b@example.com","subject":"Arrival question","body":"Please confirm check-in time.","replyToId":null,"createdAt":"2026-10-22T00:00:00Z","deliveredAt":null,"readAt":null,"senderDeleted":false,"recipientDeleted":false,"state":"READY","attempts":0,"lastError":null},"traceId":"79ec3810-9a93-4570-b32c-02073ff1d1a0"}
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

## com.holidaybooking.backend.membership.MembershipLifecycleTest#membershipExpiryInvalidatesAnOtherwiseUnexpiredQuote

**输入：** 已激活会员5分钟后到期，报价后推进6分钟

**预期：** 报价虽未过期，但会员权益变化导致下单被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 会员权益已变化，请重新报价
业务错误码: MEMBERSHIP_CHANGED
~~~

## com.holidaybooking.backend.membership.MembershipLifecycleTest#paidMembershipActivatesOnceAndRenewalKeepsOriginalPlan

**输入：** 购买默认199元会员并重复模拟回调，再按新方案发起续费

**预期：** 初始未激活；重复回调不延长；有效会员仍199元/0.9/365天；续期365天；两晚折后180.10

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: false
实际断言值: false
实际断言值: 2027-10-22T00:00:00Z
实际断言值: 199.00
实际断言值: 0.9000
实际断言值: 2028-10-21T00:00:00Z
实际断言值: 180.10
~~~

## com.holidaybooking.backend.membership.MembershipServiceTest#unpaidPurchaseIsIdempotentAndDoesNotGrantBenefits

**输入：** 99元、0.85折扣系数、30天方案；新用户重复提交同一购买键

**预期：** 购买单 PENDING_PAYMENT，保留99.00/0.8500/30快照；相同键返回同ID；会员仍未激活

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PENDING_PAYMENT
实际断言值: 99.00
实际断言值: 0.8500
实际断言值: 30
实际断言值: 4
实际断言值: false
实际断言值: 1.0000
实际异常: DomainException: 同一幂等键不能用于不同请求
业务错误码: IDEMPOTENCY_CONFLICT
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
~~~

## com.holidaybooking.backend.membership.MembershipServiceTest#purchaseHistoryIsScopedToTheCurrentUser

**输入：** 客户购买99元/30天/0.85方案；本人和另一个客户分页查询purchases

**预期：** 本人total=1，返回同购买单和支付单；另一客户total=0，不泄漏其他账户记录

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1
实际断言值: 5
实际断言值: 20
实际断言值: 0
~~~

## com.holidaybooking.backend.membership.MembershipServiceTest#retiringPlanPreventsNewPurchasesButPreservesSnapshots

**输入：** 先创建和购买独立方案，再停用方案，以新键重新购买

**预期：** 公开方案列表隐藏停用项；新购买被拒绝；原购买单仍保留费用快照

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: false
实际异常: DomainException: 会员方案已停用
业务错误码: PLAN_RETIRED
实际断言值: 88.00
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#missedRemindersAreSkippedButExactDueTimeRemainsEligible

**输入：** reminderDays=[3,1]；入住2026-11-10；分别在11月9日09:00与09:00:01北京时间创建提醒

**预期：** 09:00时D3=SKIPPED且D1=READY；09:00:01时两项提醒均SKIPPED；确认邮件仍READY

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [REMINDER_D1|READY, REMINDER_D3|SKIPPED]
实际断言值: [REMINDER_D1|SKIPPED, REMINDER_D3|SKIPPED]
实际断言值: READY
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#retriesUseBoundedBackoffAndStopAfterFourAttempts

**输入：** 发送器连续RETRY；推进1、5、30分钟

**预期：** 立即重复调度不重发；总4次后FAILED

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: RETRY
实际断言值: FAILED
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#dailyQuotaDefersDeliveryWithoutConsumingAnAttempt

**输入：** 当天发送配额已使用50次，再调度一个待发送确认任务

**预期：** 任务保持READY且attempts=0；不调用发送器；后台列表可查该任务

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: READY
实际断言值: 0
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#reminderIsSkippedAfterArrivalInsteadOfSendingStaleMail

**输入：** 确认邮件已发送，时钟推进20天到入住之后

**预期：** D1为SKIPPED，不调用发送器

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SKIPPED
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#schedulesDistinctD3AndD1AtHotelLocalTime

**输入：** reminderDays=[3,1,3]；入住2026-11-10；创建时间2026-10-22T00:00:00Z

**预期：** 只生成CONFIRMATION、REMINDER_D3、REMINDER_D1各一项；提醒分别在11月7日和9日北京时间09:00

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [CONFIRMATION|2026-10-22T00:00:00Z|READY, REMINDER_D3|2026-11-07T01:00:00Z|READY, REMINDER_D1|2026-11-09T01:00:00Z|READY]
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#expiredWorkerLeaseIsNotAutomaticallyResent

**输入：** 任务SENDING且租约已过期

**预期：** 转UNKNOWN，不调用发送器

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: UNKNOWN
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#sameDayArrivalSkipsPriorDayReminder

**输入：** 酒店入住当天08:00，为已存在的预订版本重新生成通知任务（先清理本用例任务）

**预期：** 确认任务READY，D1提醒SKIPPED，不补发前一天提醒

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SKIPPED
实际断言值: READY
~~~

## com.holidaybooking.backend.notification.NotificationDeliveryTest#uncertainDeliveryRequiresExplicitAcknowledgementBeforeRetry

**输入：** 发送结果UNKNOWN，推进1小时，人工分别不确认/确认重试

**预期：** UNKNOWN不自动重发；未确认重试拒绝；确认重试后可SENT

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: UNKNOWN
实际异常: DomainException: 仅失败任务可重试；未知状态需要明确确认重复发送风险
业务错误码: NOT_RETRYABLE
实际断言值: SENT
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#validCallbackVerifiesAndParsesChinaTime

**输入：** 本地RSA2签名、金额100、商户正确、北京时间2026-10-22 08:00

**预期：** 结果PAID、金额100.00、时间2026-10-22T00:00:00Z

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PAID
实际断言值: 100.00
实际断言值: 2026-10-22T00:00:00Z
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#evenSignedCallbackMustBelongToConfiguredMerchant

**输入：** 错误seller_id但签名有效

**预期：** 拒绝不属于本商户的回调

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调验证失败
业务错误码: INVALID_SIGNATURE
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#missingFieldsAndMalformedDatesAreControlledErrors

**输入：** 空回调；有效签名但付款时间not-a-date

**预期：** 两者均为可控DomainException，不确认支付

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调缺少必填参数
业务错误码: INVALID_CALLBACK
实际异常: DomainException: 支付回调参数或签名无效
业务错误码: INVALID_CALLBACK
~~~

## com.holidaybooking.backend.payment.AlipaySignatureTest#alteredAmountFailsSignatureVerification

**输入：** 签名后将100改为0.01但不重新签名

**预期：** 验签拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 支付回调验证失败
业务错误码: INVALID_SIGNATURE
~~~

## com.holidaybooking.backend.payment.PaymentFlowTest#paymentRetryIsIdempotentAndDifferentAttemptIsBlocked

**输入：** 同一支付尝试键重试，再尝试另一方式及错误金额

**预期：** 未决尝试仅1条；另一尝试被拒绝；错误金额抛异常

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [AttemptView[id=11, outTradeNo=HBbe5865f6bade44efa32e5e67252be9bb, method=Alipay, provider=MOCK, status=PENDING, checkoutUrl=mock://HBbe5865f6bade44efa32e5e67252be9bb, paidAt=null]]
实际异常: DomainException: 已有待确认支付，请先查询其结果
业务错误码: PAYMENT_IN_PROGRESS
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
~~~

## com.holidaybooking.backend.payment.PaymentFlowTest#unpaidExpiryReleasesAllHeldNights

**输入：** 待付预订后推进时钟16分钟，执行未付单恢复

**预期：** 预订EXPIRED，占房夜数0

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: EXPIRED
实际断言值: 0
~~~

## com.holidaybooking.backend.payment.PaymentRecoveryTest#unknownExpiredPaymentKeepsInventoryUntilTheProviderConfirmsClosure

**输入：** 超过15分钟后渠道UNKNOWN；随后确认CLOSED

**预期：** 未知时保留占房，确认关闭后释放并EXPIRED

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 2
实际断言值: PENDING
实际断言值: 0
实际断言值: EXPIRED
~~~

## com.holidaybooking.backend.payment.PaymentRecoveryTest#delayedVerifiedPaymentUsesTheActualPaidTimeAndIsIdempotent

**输入：** 真实支付时间在截止前，回调在16分钟后到达并重复通知

**预期：** 预订CONFIRMED；通知仅2条，不重复生成

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: CONFIRMED
实际断言值: 2
~~~

## com.holidaybooking.backend.payment.PaymentRecoveryTest#reviewRecordsAdministrativeDecisionWithoutConfirmingBooking

**输入：** 模拟收到0.01而应付200.00的回调，管理员查询异常并写入复核说明

**预期：** 异常记录可查询并记为REVIEWED；预订仍PENDING_PAYMENT；不发生退款或强制确认

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
实际断言值: REVIEWED
实际断言值: PENDING_PAYMENT
~~~

## com.holidaybooking.backend.payment.PaymentRecoveryTest#mismatchedIncomingFundsAreRecordedWithoutConfirmingBooking

**输入：** 应付200元的单收到签名渠道0.01元入账

**预期：** 预订PENDING_PAYMENT；记录AMOUNT_MISMATCH和实际金额0.01

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PENDING_PAYMENT
实际断言值: AMOUNT_MISMATCH
实际断言值: 0.01
~~~

## com.holidaybooking.backend.payment.PaymentRecoveryTest#latePaymentCannotReopenAnExpiredBooking

**输入：** 先关闭过期单并释放库存，再收到迟到付款

**预期：** 预订仍EXPIRED，库存0，异常LATE_PAYMENT

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: EXPIRED
实际断言值: 0
实际断言值: LATE_PAYMENT
~~~

## com.holidaybooking.backend.payment.PaymentRulesTest#paymentMustMatchTrustedAmountAndExactMethod

**输入：** 合法Alipay/Wechat及非法大小写、cash、空方式；不匹配或非法金额

**预期：** 合法请求接受；非法方式UnsupportedPaymentMethodException；非法金额PaymentAmountMismatchException

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: UnsupportedPaymentMethodException: 支付方式只能是 Alipay 或 Wechat
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
实际异常: PaymentAmountMismatchException: 支付金额与订单应付金额不一致
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#circuitAllowsOnlyOneRecoveryProbe

**输入：** Five consecutive channel failures at t=0; retry at t=29999ms and t=30000ms; one probe succeeds

**预期：** Circuit rejects calls before 30s, admits one half-open probe, rejects concurrent probe, closes on success

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#callbackRejectsTamperingAndStaleEvents

**输入：** HMAC secret=32 ASCII characters; timestamp=T0; trade=HB123; tampered body/signature and timestamp T0-301s

**预期：** Original signature accepted; altered body, malformed signature and stale event rejected

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#callbackBoundsBodyAndAuthenticatesBeforeParsing

**输入：** Signed UTF-8 JSON, altered bytes, signed non-string trade and 1025-byte body

**预期：** Only valid signed JSON with a string trade invokes payment reconciliation

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: Only the exact signed UTF-8 callback reached reconciliation
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#httpFailuresAndMismatchedTradesCannotReachLedger

**输入：** POST /channel/create for HB123; HTTP 503, mismatched HB999, oversized and stalled bodies

**预期：** All invalid responses rejected; a valid matching response reaches the ledger once

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 503, mismatched, oversized and stalled responses blocked; matching response delegated once
~~~

## com.holidaybooking.backend.payment.SandboxProtocolTest#walletPinProtectionPreservesLegacyAndBindsAccount

**输入：** Legacy BCrypt PIN, independent 32-byte pepper, correct and wrong PIN/user/key

**预期：** Legacy PIN can be upgraded; protected hash requires correct PIN, account and key

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: Legacy PIN accepted; protected PIN bound to account and independent key
~~~

## com.holidaybooking.backend.payment.SandboxWalletApiTest#walletResponseNeverContainsCredentials

**输入：** 用登录密码test-password-123设置pin=824631、confirmation=824631，再GET钱包

**预期：** 200；configured=true，balance=0.00，currency=CNY；响应无pin、pinHash或loginPassword

**执行状态：** PASSED

**实际输出：**

~~~text
POST /api/v1/sandbox/wallet/setup: HTTP 200 {"data":{"configured":true,"balance":"0.00","currency":"CNY","attemptsRemaining":5,"lockedUntil":null},"traceId":"b9a4306e-b1d9-4be9-917b-ef48150cf64b"}
GET /api/v1/sandbox/wallet: HTTP 200 {"data":{"configured":true,"balance":"0.00","currency":"CNY","attemptsRemaining":5,"lockedUntil":null},"traceId":"2138e80c-3689-4106-be88-8676c1f38182"}
~~~

## com.holidaybooking.backend.payment.SandboxWalletApiTest#authenticationCsrfAndRemovedBypassAreEnforced

**输入：** 匿名GET钱包；登录后不带CSRF设置PIN；登录且带CSRF调用旧succeed路由

**预期：** 分别401、403、404；不存在无密码支付入口

**执行状态：** PASSED

**实际输出：**

~~~text
GET /api/v1/sandbox/wallet: HTTP 401 {"code":"UNAUTHENTICATED","message":"请先登录","traceId":"9aa9245d-616e-45db-b7dd-bc2c23a4cb92"}
POST /api/v1/sandbox/wallet/setup: HTTP 403 {"code":"FORBIDDEN","message":"无权限或 CSRF 校验失败","traceId":"d5efe1e2-53e7-494a-8cc7-4d90f481459d"}
POST /api/v1/dev/payment-attempts/1/succeed: HTTP 404 {"code":"HTTP_404","message":"请求不符合接口要求","fieldErrors":[],"traceId":"02908342-40a2-483c-a77f-bd174b63c32e"}
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#changePinInvalidatesOldSecret

**输入：** 原密码824631修改为635284；分别用旧、新密码充值100.00

**预期：** 旧密码拒绝，新密码成功；余额1100.00

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际断言值: 1100.00
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#wrongPinCounterCommitsAndUnlocksAfterTimeout

**输入：** 已设置824631；连续5次用111111充值，随后用正确密码，推进时钟16分钟再充值100.00

**预期：** 第5次及锁定期返回SANDBOX_WALLET_LOCKED；解锁后余额1100.00，剩余次数5

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：3
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：2
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 密码不正确，剩余尝试次数：1
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际异常: DomainException: 验证错误过多，沙箱支付已锁定15分钟
业务错误码: SANDBOX_WALLET_LOCKED
实际断言值: 0
实际断言值: 2026-10-22T00:15:00Z
实际异常: DomainException: 验证错误过多，沙箱支付已锁定15分钟
业务错误码: SANDBOX_WALLET_LOCKED
实际断言值: 1100.00
实际断言值: 5
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#creditsAreIdempotentAndBoundToAmount

**输入：** 同一充值键请求1000.00两次，再复用键改为100.00

**预期：** 余额1000.00、充值流水1条；不同金额复用键被拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 1000.00
实际断言值: 1
实际异常: DomainException: 同一幂等键不能用于不同请求
业务错误码: IDEMPOTENCY_CONFLICT
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#setupVerifiesLoginAndNeverStoresPlainPin

**输入：** 新用户先用错误登录密码初始化，再用test-password-123设置824631

**预期：** 错误不配置钱包且失败次数保留；正确后余额0.00，数据库仅BCrypt哈希

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 密码不正确，剩余尝试次数：4
业务错误码: SANDBOX_CREDENTIAL_INVALID
实际断言值: false
实际断言值: 4
实际断言值: 0.00
实际异常: DomainException: 支付密码已设置，请使用修改密码功能
业务错误码: PIN_ALREADY_SET
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#cancelledAttemptCanBeReplacedButNeverCharged

**输入：** 200.10待付尝试取消，再授权旧尝试，再用Wechat创建新尝试付款

**预期：** 旧尝试CLOSED且不能扣款；新尝试成功；余额799.90

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: CLOSED
实际异常: DomainException: 交易已结束、已到期或状态待确认
业务错误码: ORDER_NOT_PAYABLE
实际断言值: SUCCEEDED
实际断言值: 799.90
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#historicalMockRefundDoesNotMintWalletFunds

**输入：** 余额1000.00，用内部历史模拟入口支付200.10而非钱包扣款；退款200.10两次

**预期：** 历史付款退款成功；钱包余额仍1000.00；不伪造REFUND流水

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: 1000.00
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#concurrentAuthorizationDebitsOnlyOnce

**输入：** 余额1000.00，待付200.10；两线程同时授权同一支付尝试824631

**预期：** 两请求均读到SUCCEEDED；余额799.90；PAYMENT流水仅1条

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: SUCCEEDED
实际断言值: 799.90
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#insufficientFundsOwnershipAndExpiryCannotPay

**输入：** 零余额用户应付200.10；尝试授权；另一用户尝试授权该订单；最后推进16分钟再授权

**预期：** 分别拒绝余额不足、越权、过期；订单未成功；无扣款流水

**执行状态：** PASSED

**实际输出：**

~~~text
实际异常: DomainException: 沙箱余额不足，请先模拟充值
业务错误码: SANDBOX_INSUFFICIENT_FUNDS
实际异常: DomainException: 记录不存在或无权访问
业务错误码: NOT_FOUND
实际异常: DomainException: 交易已结束、已到期或状态待确认
业务错误码: ORDER_NOT_PAYABLE
实际断言值: []
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#bookingRefundCreditsOriginalWalletOnlyOnce

**输入：** 余额1000.00支付预订200.10；24小时前取消，重复刷新退款并重放渠道退款

**预期：** 退款SUCCEEDED，余额恢复1000.00；REFUND流水1条，不重复入账

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: SUCCEEDED
实际断言值: 1000.00
实际断言值: 1
~~~

## com.holidaybooking.backend.payment.SandboxWalletTest#membershipRequiresWalletPaymentAndActivatesOnce

**输入：** 余额1000.00，购买默认199.00会员；授权同一支付两次

**预期：** 付款前无会员，付款后激活；重复授权不延长有效期；余额801.00

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: false
实际断言值: true
实际断言值: 2027-10-22T00:00:00Z
实际断言值: 801.00
~~~

## com.holidaybooking.backend.shared.BackendApplicationTests#contextLoads

**输入：** 启动test profile，执行Flyway并装配Spring容器

**预期：** 数据源和预订服务Bean存在，应用上下文成功启动

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: true
实际断言值: true
~~~

## com.holidaybooking.backend.shared.DesignBoundaryTest#coreLayersDoNotDependOnTransportOrPersistenceAdapters

**输入：** All Java files under src/main/java in domain and application packages

**预期：** No application/domain reference to a project api or infrastructure package; Spring/JPA domain annotations allowed

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: []
~~~

## com.holidaybooking.backend.shared.DesignBoundaryTest#roundedZeroQuoteCannotCreatePayment

**输入：** Night price=0.01 CNY, membership ratio=0.01, one available room and one night

**预期：** Quote rejected with PRICE_TOO_LOW before any quote persistence; zero-value payment never created

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: PRICE_TOO_LOW
~~~

## com.holidaybooking.backend.shared.DomainRulesTest#checkoutIsExclusiveAndSameDayCutoffUsesResortZone

**输入：** 10月22日到24日；当地14:59:59和15:00尝试当日入住；零晚区间

**预期：** 占22/23两晚不含24；截止前接受，15:00和零晚区间拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: [2026-10-22, 2026-10-23]
实际异常: DomainException: 入住日期超出可预订范围
业务错误码: STAY_OUT_OF_RANGE
实际异常: DomainException: 离店日期必须晚于入住日期
业务错误码: INVALID_STAY
~~~

## com.holidaybooking.backend.shared.DomainRulesTest#roundsEachNightBeforeSumming

**输入：** 100.05乘0.9；非法金额1.001和-1

**预期：** 逐晚结果90.05；超精度及负数金额拒绝

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 90.05
实际异常: IllegalArgumentException: 金额最多包含两位小数
实际异常: IllegalArgumentException: 金额超出有效范围
~~~

