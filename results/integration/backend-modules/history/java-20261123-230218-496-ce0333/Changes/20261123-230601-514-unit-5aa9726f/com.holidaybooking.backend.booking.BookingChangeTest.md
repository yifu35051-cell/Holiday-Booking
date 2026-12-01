# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T15:06:01.504361100Z

PASSED = 7；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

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

