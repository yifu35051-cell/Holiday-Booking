# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T12:29:30.492977200Z

PASSED = 1；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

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

