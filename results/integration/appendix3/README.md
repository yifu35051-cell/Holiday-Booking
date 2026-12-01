# P6 测试证据与交付索引

本轮在专用 MySQL 上重新执行当前 Java 工作区 85 项 Surefire 用例和 6 项 Failsafe 用例，全部通过。前端 5 项 Vitest 和类型检查通过。P3 的 Edge 6 项和双邮箱实收沿用真实验收记录。首次失败、恢复后结果和环境阻塞均保留。

P5 部署复测 11 项全部通过，用户确认浏览器可用。登记合计 **145 项，139 项通过，6 项待取证**。JaCoCo HTML/XML 和 P4 Java 重启证据已核验，覆盖率为整体行 76.44%、分支 61.40%。首次 Maven 镜像握手失败保留为历史记录。

| 产物 | 用途 |
| --- | --- |
| [测试报告底稿](Test-Report.md) | Appendix 3 Test Report 第 1–8 节、执行结论及签署状态 |
| [用例登记](case-register.csv) · [结果汇总](execution-summary.md) | 用例预期、实际、状态、原始证据。按层、模块及证据批次自动对账 |
| [需求证据矩阵](requirement-evidence.csv) | FR01–19、CR1–3 和 NFR01–05 的对应证据和覆盖状态 |
| [缺陷与复测登记](defect-log.md) | 问题复现、严重度、优先级、修复和复测链接 |
| [Java Surefire](../java-baseline/maven-test.log) · [Failsafe](../java-baseline/maven-failsafe.log) · [Vitest](../../unit/frontend/history/p6-20261124/vitest-current.json) | 当前工作区回归的原始执行记录 |
| [JaCoCo HTML](../../non-functional/coverage/history/p6-20261124/run-20261124-202850-740694/jacoco/index.html) · [JaCoCo XML](../../non-functional/coverage/history/p6-20261124/run-20261124-202850-740694/jacoco/jacoco.xml) · [覆盖率摘要](../../non-functional/coverage/history/p6-20261124/run-20261124-202850-740694/summary.json) | 独立 agent + CLI 生成的实际覆盖率和原始测试证据 |
| [P3](../../system/p3/README.md) · [P4](../../failure-injection/p4/README.md) · [P5](../../non-functional/p5/README.md) | 系统、故障、性能、安全与备份恢复原始证据 |
| [交付审查](../../../docs/testing/Appendix3-交付审查.md) · [剩余验收本机操作](../../../docs/testing/剩余验收-本机操作.md) | 模板逐节核对、剩余项与需要本机执行的步骤 |

### 可复跑入口

```powershell
python .\scripts\Test-P5Performance.py
python .\scripts\Test-P5DatabaseRestore.py
python .\scripts\Test-P5Deployment.py
python .\scripts\Collect-TestEvidence.py
```

性能脚本需要现有 `requests`、`bcrypt`、JAR、MySQL Connector/J 及 P3 专用 MySQL。恢复脚本使用现有 `mysql` 和 `mysqldump` 客户端。部署探针在 `18088` 上等待独立目标。Java 的标准测试入口继续使用 Testcontainers。由端口 13307 提供的测试 TCP 路径仅在进程设置 `HOLIDAY_TEST_MYSQL_ROOT_PASSWORD` 后启用，它为测试创建临时 schema 与临时账号，关闭上下文后回收。秘密保留在本机配置。

P6 当前状态为**可审阅的测试证据包**。目标规格、易用性与剩余恢复用例、独立接收端及正式签署详见审查文档。交付时以固定的提交和对应镜像为准。
