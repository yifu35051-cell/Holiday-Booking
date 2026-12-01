# P5 非功能检查 · 2026-11-24

| 范围 | 本轮结果 |
| --- | --- |
| NF-02 构建产物 | 开发与交付 Compose 示例通过静态解析。已有前端 `dist` 含入口和 24 个 JavaScript 文件，发现 0 个源映射文件，抽查本机 P3 配置中密码、密钥和 pepper 的实际值，构建文件匹配 0 项。 |
| NF-02 本机运行安全 | 实际会话缺失 CSRF 的写请求返回 403，原会话仍有效。`SESSION` Cookie 含 `HttpOnly` 和 `SameSite=Lax`。只读检查确认登录密码为 BCrypt cost 12，P3 顾客 PIN 为加版本标记的 HMAC + BCrypt cost 12。钱包与会话响应无 PIN、密码或哈希字段。 |
| NF-02 Docker 入口 | 更新前端镜像后，`18088` 上 **11/11** 项通过。安全头、匿名鉴权、源码、配置、源映射和 Nginx 两个内部路径均符合预期。 |
| NF-01 性能 | 已自动装入 100 间房和 10,000 笔预订，使用 50 个实际会话持续发起 5 分钟查询。14,953 次均为 HTTP 200。查房 p95 160.206 ms，本人预订列表 p95 94.867 ms，均达本机测试阈值。宿主机有 12 个逻辑处理器，专用 JVM 识别 4 个处理器，HTTP 直连 Java。完整 4 核／8 GB 交付环境及 Nginx 链路仍待复验。 |
| NF-03 可靠性 | P4 的 MySQL 与 WireMock 重启各有记录。P5 使用测试 MySQL 全新 schema 演练备份和恢复，备份耗时 1.809 秒，恢复耗时 7.517 秒。10,000 笔预订、100 间房、10,000 条占房及版本记录、50 个顾客、抽样关联、Flyway 校验和和外键均匹配，孤立预订 0。独立实例恢复与旧版本升级仍待做。 |
| NF-04 | 用户在本机 Edge 已完成 P3 六项浏览器检查，并确认更新后的部署版可在浏览器正常使用。逐浏览器型号、窄屏、200% 缩放及键盘旅程尚缺记录。 |
| NF-05 交付业务 | 后端镜像更新后，`18088` 健康。预订 #1 通过 Docker 部署入口异步确认，沙箱支付授权重放后仍只有 1 笔扣款，钱包余额 801.00 元，新会话可读原订单。当前 Compose 解析仅发布 `18088`。容器重启后持久性与另一台机器导入另行验收。 |

[性能结果](../performance/local/baseline/performance.json) · [数据库恢复](../../integration/database-restore/baseline/database-restore.json) · [静态检查](static-checks.json) · [安全证据](local-security.json) · [部署探针](deployment-http.json) · [正式验收条件](../../../docs/testing/测试计划.md#7-p5-非功能部署和数据维护)

部署后端和前端入口问题均已复测通过。保留前端更新前的失败证据与更新后的 11 项通过记录。[历史入口失败](deployment-edge-before-update.json) · [通过的入口复测](deployment-http.json) · [业务冒烟结果](deployment-business-smoke.json) · [浏览器观察](browser-observation.md)

构建前已核对 Dockerfile 逐项 `COPY` 的源文件在上下文内，仓库 Nginx 配置包含两条预期拦截规则。模板渲染目录、主配置包含路径与 Compose 可写挂载也已对齐。D 盘已清理约 393 MiB 的重复构建文件，Docker 构建缓存仍需本机权限处理。[空间清理记录](workspace-cleanup.json)
