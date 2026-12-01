# 测试结果

各测试入口按以下六个维度自动保存结果。打开相应用例或模块的 `latest/` 查看本次摘要、日志、断言及截图。同一用例复跑时，上一轮压缩到同级 `history/`，不同模块可独立复跑。已迁入的历史批次保留原始目录和报告。

| 测试维度 | 结果位置 | 常用产物 |
| --- | --- | --- |
| 单元测试 | [unit](unit/) | Java 模块与 Vitest 报告 |
| 集成测试 | [integration](integration/) | MySQL 模块和跨模块流程、DirectMail、数据库恢复 |
| API 测试 | [api](api/) | Java HTTP 权限测试、Playwright 角色入口契约 |
| 系统测试 | [system](system/) | P3 完整业务流程、真实浏览器写操作和截图 |
| 故障注入 | [failure-injection](failure-injection/) | WireMock、SMTP、Worker 崩溃及 MySQL 停库写入 |
| 非功能测试 | [non-functional](non-functional/) | 压测、部署验证、安全检查及 JaCoCo 覆盖率 |

## 首次支付超时

本机记录为 **PASS**。首个支付请求超时后，系统沿用原支付尝试恢复，订单确认，钱包只扣款一次。[原始摘要](failure-injection/F01-CREATE-LIVE/history/acceptance-20261125-101121-161-17492/summary.json) · [付款后快照](failure-injection/F01-CREATE-LIVE/history/acceptance-20261125-101121-161-17492/after-payment.json) · [超时截图](failure-injection/F01-CREATE-LIVE/history/acceptance-20261125-101121-161-17492/manual-screenshots/f1-unknown.png) · [恢复截图](failure-injection/F01-CREATE-LIVE/history/acceptance-20261125-101121-161-17492/manual-screenshots/f1-recover.png)

## 复测与交付

- Worker 崩溃、MySQL 停库写入、浏览器系统验收可用 `Test-AcceptanceFault.ps1 -Case Remaining` 依次执行。结果分别写入 `failure-injection/F04-CRASH/latest/`、`failure-injection/FI-DB-WRITE/latest/` 和 `system/SYS-BROWSER-WRITES/latest/`。Worker 恢复和浏览器系统截图由脚本自动保存至各自的 `screenshots/`。[本机命令和产物清单](../docs/testing/剩余验收-本机操作.md)
- 归档改动后，Java 单元组 18 项、支付与 SMTP 通道故障组 9 项已重新通过，JUnit XML 和日志与各摘要同目录。[Java 单元组](unit/backend-modules/) · [通道故障](failure-injection/channels/latest/summary.json)
- NF-01 原始压测结果及环境采样已保留。[压测结果](non-functional/NF-01-TARGET/history/acceptance-20261124-213511-173/performance.json) · [资源记录](non-functional/NF-01-TARGET/history/acceptance-20261124-213511-173/target-resources.txt)
- 4 核／8 GiB 部署压测已通过，保留运行时配额、资源采样和两个接口的原始测量。[通过摘要](non-functional/NF-01-TARGET/latest/summary.json) · [压测结果](non-functional/NF-01-TARGET/latest/performance.json)
- 需要刷新跨维度汇总时，从仓库根目录运行 `python scripts/Collect-TestEvidence.py`。[当前用例登记表](integration/evidence-index/latest/case-register.csv) · [Appendix 3 历史交付索引](integration/appendix3/README.md)
- 部署和测试脚本缺陷统一登记，条目保留原始失败、修复与真实复测状态。[缺陷登记](integration/appendix3/defect-log.md) · [Appendix 3 交付审查](../docs/testing/Appendix3-交付审查.md)
- 英文提交版 v1.2 正文 7 页，直接展示关键用例、缺陷复测、浏览器截图、JaCoCo 摘录及实测压测图，适合单独提交。[Test Plan & Test Report v1.2](../docs/reports/Holiday-Booking-Test-Plan-and-Test-Report-v1.2.docx) · [需求追踪](integration/evidence-index/latest/requirement-evidence.csv)
