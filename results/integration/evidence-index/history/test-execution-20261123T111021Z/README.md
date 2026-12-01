# 本轮测试执行索引

基线提交 `1785ae5318d315cb1869c2a6f5f8f8d8dc57a338`。本索引用于定位原始证据与本机代跑入口。以各子目录中的实际退出码及报告为准。

| 阶段 | 项目 | 实际结果 | 证据 |
| --- | --- | --- | --- |
| P0 | Docker 和 Chromium 复查 | Docker 命名管道访问被拒。已定位安装的 Chromium，启动返回 `spawn EPERM` | [Docker](../../../../non-functional/environment/history/p0-20261123/recheck/docker.log)、[Chromium](../../../../non-functional/environment/history/p0-20261123/recheck/chromium-launch.log) |
| P1 | Java 规则、协议及邮件适配器 | 6 类、15 项通过，0 失败、0 跳过。离线复用 Maven 缓存 | [逐项摘要](../../../../unit/backend-modules/history/p1-20261123/retry-offline/20261123-191202-644-unit-4b9a2372/summary.md)、[Surefire](../../../../unit/backend-modules/history/p1-20261123/retry-offline/surefire)、[完整日志](../../../../unit/backend-modules/history/p1-20261123/retry-offline/console.log) |
| P1 | Vitest / TypeScript / 前端构建 | Vitest 5 项通过，类型检查及 Vite 生产构建退出码均为 0。复跑关闭了 Vite 可选 Windows 网络盘探测，并使用 Vitest 线程池 | [Vitest JSON](../../../../unit/frontend/history/p1-20261123/final/vitest.json)、[退出码](../../../../unit/frontend/history/p1-20261123/final/exit-codes.json)、[生产构建](../../../../unit/frontend/history/p1-20261123/final/build.log) |
| P1 | Playwright | 改用专用构建预览后，本机 5 项通过，退出码 0，耗时 8.2 秒 | [本机 HTML 报告](../../../../api/portal-contract/history/local-20261123-194156-009/P1-Playwright/report/index.html)、[运行日志](../../../../api/portal-contract/history/local-20261123-194156-009/P1-Playwright/console.log) |
| P2 | 本机模块测试首轮 | MySQL 与六项 Flyway 迁移成功。57 项中 12 项通过，45 项被旧支付组件的 Spring 初始化冲突阻塞。其后已修复并复跑 | [分类诊断](../../../backend-modules/history/p2-preflight-20261123/本机首轮诊断.md) |
| P2 | 工具会话验证 | 新目录重新编译并通过 15 项 Java 回归，开发 JAR 已重新构建。MySQL 探针仍受 Docker 命名管道权限限制，报告区分为初始化错误 | [修复后的 MySQL 探针](../../../backend-modules/history/p2-preflight-20261123/stale-class-fix/mysql-probe.log)、[JAR 检查](../../../backend-modules/history/p2-preflight-20261123/stale-class-fix/jar-content-check.log) |
| P2 | 修复后本机回归 | Modules 57 项、Integrated 28 项均通过，无失败、跳过或未报告项。此为安全加固前基线 | [模块](../../../backend-modules/history/java-20261123-202025-569-939ac9/run.json)、[集成](../../../backend-modules/history/java-20261123-230218-496-ce0333/run.json) |
| P3 前 | PIN、WireMock 与 DirectMail 加固 | 18 项 Java 定向测试通过，启动配置与 DirectMail DNS/TLS/SMTP 认证通过。新 JAR 已就位。等待本机 Docker 定向回归及正式 P3 启动 | [测试与构建](../../../../system/environment/history/p3-20261123/preflight-hardening/final-compile-test-package.log)、[配置检查](../../../../system/environment/history/p3-20261123/preflight-hardening/config-check.log)、[SMTP 认证](../../../../system/environment/history/p3-20261123/preflight-hardening/smtp-auth.log)、[交接文档](../../../../../docs/testing/本机测试交接.md) |
| P5 | 开发与部署 Compose 示例、静态前端产物 | Compose 静态解析均通过，`dist/index.html` 存在，发现 0 个 `.map`。部署运行和其他非功能项待执行 | [静态检查](../../../../non-functional/environment/history/p5-20261123/static-checks/results.json) |
| P6 | 复测与收口 | 待收集本机结果 | [完成标准](../../../../../docs/testing/测试计划.md#9-p6-完成标准缺陷与证据) |

P1 正常命令和恢复尝试的日志均已保留，表中按实际成功的复跑统计。Docker 权限和浏览器子进程失败单独记录为环境阻塞。提权读取 Docker 状态的请求被自动审批拒绝，原因是当前策略禁用该类权限提升。执行本机代跑的命令见[按阶段交接](../../../../../docs/testing/本机测试交接.md)。
