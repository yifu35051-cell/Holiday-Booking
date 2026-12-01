# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-25T02:56:16.637900700Z

PASSED = 2；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.integration.ChannelCircuitAcceptanceTest#mailCircuitStopsTransportUntilOneProbeRecovers

**输入：** Five SMTP connection failures and overlapping calls at recovery

**预期：** Zero transport calls while OPEN, one probe while HALF_OPEN, and restored sending on success

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 7
~~~

## com.holidaybooking.backend.integration.ChannelCircuitAcceptanceTest#paymentCircuitStopsOutboundHttpUntilOneProbeRecovers

**输入：** Five HTTP 503s, then calls while OPEN and a concurrent recovery probe

**预期：** HTTP counts 5 while OPEN, 6 while HALF_OPEN, 7 after recovery; only the two valid replies reach the ledger

**执行状态：** PASSED

**实际输出：**

~~~text
实际断言值: 7
~~~

