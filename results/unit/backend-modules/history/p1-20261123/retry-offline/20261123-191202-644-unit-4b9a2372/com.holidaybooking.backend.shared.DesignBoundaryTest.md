# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T11:12:02.636908700Z

PASSED = 2；FAILED = 0；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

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

