# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T12:21:03.271403900Z

PASSED = 5；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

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

