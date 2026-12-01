# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-24T12:29:30.492977200Z

PASSED = 2；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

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

