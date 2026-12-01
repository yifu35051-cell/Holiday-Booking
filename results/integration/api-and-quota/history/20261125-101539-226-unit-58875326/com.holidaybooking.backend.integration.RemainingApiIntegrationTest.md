# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-25T02:15:39.217226700Z

PASSED = 0；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 5；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#mailboxReadVisibilityAndRecoveryContracts

**输入：** Recipient reads and archives a delivered message, then owner and admin retry separate UNKNOWN messages

**预期：** Only valid owners or admins can act; unread count changes only for recipient; retry requires CSRF and explicit acknowledgement

**执行状态：** SETUP_FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
java.lang.IllegalStateException: Could not find a valid Docker environment. Please see logs and check configuration
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#planRetirementAndRefundOwnership

**输入：** Administrator retires a membership plan, then a paying customer cancels and loads the change and refund independently

**预期：** Staff cannot retire the plan; customer can read and refresh their own refund only; exactly one refund reaches the ledger

**执行状态：** SETUP_FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
ApplicationContext failure threshold (1) exceeded。详细堆栈见模块 console.log。
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#staffRoomLifecycleAndConflict

**输入：** Staff creates a block, tries the same dates again, releases it and changes room activity; customer and no-CSRF controls

**预期：** Valid operations succeed, overlap is 409, missing authorization or CSRF is 403, and exactly one block is retained as released

**执行状态：** SETUP_FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
ApplicationContext failure threshold (1) exceeded。详细堆栈见模块 console.log。
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#adminAndStaffRecoveryDoesNotForcePayment

**输入：** Seed one UNKNOWN notification, one payment exception and an exhausted recovery entry

**预期：** Only allowed roles with CSRF can acknowledge, review and release; original payment stays pending and each action is audited

**执行状态：** SETUP_FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
ApplicationContext failure threshold (1) exceeded。详细堆栈见模块 console.log。
~~~

## com.holidaybooking.backend.integration.RemainingApiIntegrationTest#personalMailCannotConsumeTheNotificationReserve

**输入：** Shared daily quota 5, used 3, two queued personal messages and a due confirmation

**预期：** One personal send reaches 4; the other waits without an attempt; the reserved confirmation reaches 5

**执行状态：** SETUP_FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
ApplicationContext failure threshold (1) exceeded。详细堆栈见模块 console.log。
~~~

