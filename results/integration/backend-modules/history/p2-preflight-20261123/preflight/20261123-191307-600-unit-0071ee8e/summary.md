# Java 后端测试实际执行报告

开始时间（UTC）：2026-11-23T11:13:07.586840900Z

PASSED = 0；FAILED = 1；SKIPPED = 0；ABORTED = 0；SETUP_FAILED = 0；

实际值按测试断言顺序记录。PASSED 表示全部断言通过；SKIPPED/ABORTED 不是通过。数据库用例使用隔离 MySQL；模拟渠道不能替代真实支付或邮件服务验收。

## com.holidaybooking.backend.shared.BackendApplicationTests#contextLoads

**输入：** 启动test profile，执行Flyway并装配Spring容器

**预期：** 数据源和预订服务Bean存在，应用上下文成功启动

**执行状态：** FAILED

**实际输出：**

~~~text
未产生业务观测值。
~~~

**异常/跳过原因：**

~~~text
java.lang.IllegalStateException: Failed to load ApplicationContext for [WebMergedContextConfiguration@43bdaa1b testClass = com.holidaybooking.backend.shared.BackendApplicationTests, locations = [], classes = [com.holidaybooking.backend.BackendApplication], contextInitializerClasses = [com.holidaybooking.backend.support.MySqlTestInitializer], activeProfiles = ["test"], propertySourceDescriptors = [], propertySourceProperties = ["org.springframework.boot.test.context.SpringBootTestContextBootstrapper=true"], contextCustomizers = [org.springframework.boot.web.server.context.SpringBootTestRandomPortContextCustomizer@6b5176f2, org.springframework.boot.test.context.PropertyMappingContextCustomizer@0, org.springframework.boot.test.context.filter.ExcludeFilterContextCustomizer@2f08c4b, org.springframework.boot.test.json.DuplicateJsonObjectContextCustomizerFactory$DuplicateJsonObjectContextCustomizer@56e07a08, org.springframework.boot.test.autoconfigure.OnFailureConditionReportContextCustomizerFactory$OnFailureConditionReportContextCustomizer@47289387, org.springframework.test.context.support.DynamicPropertiesContextCustomizer@0, org.springframework.boot.webmvc.test.autoconfigure.WebDriverContextCustomizer@21ec5d87, org.springframework.boot.test.context.SpringBootTestAnnotation@19d4dc2c], resourceBasePath = "src/main/webapp", contextLoader = org.springframework.boot.test.context.SpringBootContextLoader, parent = null]
~~~

