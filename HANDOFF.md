# Etude 工作交接（Handoff）

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-24 |
| 当前主干 | `main`（已合入 `87ee8eb`，含第一轮代码重构与 Phase 0 安全/并发修复） |
| 关联 Roadmap | `docs/11-企业级Agent演进Roadmap.md` |

---

## 一、本轮已完成工作

1. **代码重构与 Phase 0 修复（已合入 `main` @ `87ee8eb`）**：
   - 并发与安全：`IdempotencyServiceImpl` 改为按 key 粒度加锁；`DocPermissionServiceImpl` 补齐租户停用校验；`MemberAdminServiceImpl` 禁止副管理员停用其他副管理员；新增 `EndpointValidator` 封堵供应商 `baseUrl` SSRF 与跨租户覆盖。
   - 后端拆解：沉淀 `Params`、`IdGenerator`；拆解 `MemberAdminServiceImpl`（`member/`）、`ProviderKeyServiceImpl`（`provider/`）、`GatewayServiceImpl`（`gateway/BifrostHttpClient`）；补齐 JUnit 单测（18/18 通过）。
   - 前端拆解：新增 `web/src/api/models.ts`、`web/src/composables/useCollabDoc.ts`；拆分 `ModelsView.vue`（`ProviderKeyModal`、`DeptQuotaModal`）与 `DocView.vue`（`MarkdownSplitEditor`）；`vue-tsc` 与 `vite build` 全部通过。
2. **企业级 Agent 演进方向对齐**：已沉淀至 `docs/11-企业级Agent演进Roadmap.md`。

---

## 二、产品与架构讨论结论（交接上下文）

当前定位明确：**本阶段聚焦框架验证、技术选型与产品闭环打样；生产高可用、Redis 无状态化、定时对账、Helm 私有化交付等工程规模化成本交由未来工程团队承接。**

### 核心共识（1）～（9）

- **（1）HITL 与断点续跑**：属于服务端 Durable / Always-on Agent 能力，通过 `Session 持久化 + Event Inbox + Deferred Tool Call` 实现“挂起释放进程 → 审批/回复回流 Inbox → 唤醒同 Session 续跑”。
- **（2）内部系统接入（MCP 治理）**：框架层负责**用户身份透传（OBO）**和**按角色/专家动态下发工具**；具体接口读写分级与审批要求不在框架层写死，只预留工具元数据声明位（如 `approvalRequired`），落地时按具体业务系统配置。
- **（3）安全防线**：当前几乎为 0，列为高优。先做架构级样板：凭据隔离 + 出口代理注入（对齐 `docs/07`）、网关层基础 Guardrail（敏感信息拦截与密级路由示范）、收敛 A-22 明文 Key 与离职多端实时吊销。
- **（4）专家与子 Agent 资产**：基于现有 `mock-mall/`（IAM / 用户 / 商品 gRPC / 库存 gRPC / 订单 HTTP）在后台构建「专家与子 Agent 定义台」，配置 Prompt、Skills、MCP 工具集与委派关系，跑通电商总控 + 订单售后专家 + 商品库存巡检专家的协同模拟。
- **（5）Trace 可观测性**：采用**火山引擎 APM**，通过标准 OpenTelemetry（OTLP）透传 `traceparent` 与业务标签（`tenant_id` / `member_id` / `expert_id` / `run_id`），贯通 Web、Agent Worker、Bifrost 网关与 MCP Gateway，按 `Session → Run → LLM/Tool/SubAgent/Memory/Approval` 展示全链路瀑布流。
- **（6）工程交付边界**：HA、多活、Redis 迁移、定时对账、私有化打包留给未来团队；当前代码保持接口解耦，不写死单机假设。
- **（7）业务闭环路线**：外层采用 Anthropic Personal Agent 五原语（`Inbox` / `Timers` / `Memory` / `Permissions` / `Outbox`，参考 `/Users/yuweikang/dev/ykcode/Anthropic公开Personal-Agent实现框架.pdf`），内层结合 DeepSeek Super Agent 思路（强规划、多子 Agent 委派、工具编排）。
- **（8）推进节奏**：先打穿 Phase 1 业务闭环，紧接着补齐 Phase 2 安全与火山引擎 APM 底线。
- **（9）多 Agent 编辑协作文档**：复用 `doc-service/`（Hocuspocus + Yjs），让多个专家 Agent 作为协作客户端直接连入 `Y.Doc`，与人类员工实时并发编辑同一份文档并显示各自光标，替代旧的 HTTP 写锁覆盖方案。

---

## 二点五、火山引擎 APM 接入（2026-12-24，本轮已完成）

按 `HANDOFF-APM.md` 落地，详见 `docs/14-火山引擎APM接入.md`：

- **server**：程序化 OTel SDK（读 Spring `.env`，规避 Java Agent 读不到 `.env` 的坑）；`TraceFilter` 在鉴权前建入口 span（新旧 HTTP 键双写、`etude.tenant_id`/`etude.member_id`/`etude.request_id`、`X-Trace-Id` 响应头、URL 不带 query）；Bifrost 出站 CLIENT span + `traceparent` 注入；`TraceContent` 出口前脱敏/截断；`@Profile("dev")` 探针 `POST /api/dev/trace-check`；Key 空即 noop。
- **doc-service**：OTel Node SDK，`etude.doc.authenticate` / `connect` / `load_document` / `store_document` span；WS query 的 `traceparent` 作父上下文；权限回调 fetch 透传 `traceparent`。
- **web**：保守方案，只生成/透传 `traceparent`（fetch 头 + 协作 WS query），不上报浏览器 span。
- **验证**：`mvn test` 54 绿（新增 14 个可观测单测）；`npm run typecheck && npm run build` 通过；server 真实启动无 Key noop / 假 Key 不可达端点业务照常且日志有导出失败；WS 链路验证 doc-service 透传 traceparent 同 traceId；**2026-12-24 用真实 AppKey 实测**：`trace-check` 返回 `exported:true`（traceId `0479e3b0f331dbaf7acf92b53dc42619`；改名为 `etude` 后复验 `6b763cfe280adc4e8bc9cda064535d04`），真实 WS 协作链路 synced 且 server/doc-service 均无导出错误（traceId `8a9dc7a8009e56973a58e6076661cad8` / `557fd368986d033d1b8c5af337d440ee`），错 Key 被拒 `grpc-status:2 empty appKey or appID` 且探针返回 `exported:false, detail:export_failed`；**控制台逐 span 展示仍待用户侧抽验**（无单 AppKey 查询 API）。
- **已踩坑并修复**：① OTel Java 1.49 默认 `opentelemetry-exporter-sender-okhttp` 对 APMPlus h2c 报 `FRAME_SIZE_ERROR: 4740180`；`server/pom.xml` 已排除并改用 `opentelemetry-exporter-sender-grpc-managed-channel` + `grpc-netty-shaded:1.71.0`。② 探针曾用 `BatchSpanProcessor.forceFlush()` 判定，错 Key 时会误报 `exported:true`；已改为临时 `SdkTracerProvider` + `SimpleSpanProcessor` 直连同款 exporter，失败返回 `exported:false, detail:export_failed`。
- 仍待：Phase 1 Agent Worker 的 `invoke_agent` / `chat` / `execute_tool` 埋点、MCP Gateway 接入、控制台 Root Span 列表（浏览器 traceparent 父 span 不存在）抽验。

---

## 三、下一步建议切入点

接手的新会话可从以下任一方向直接开工：
1. **Phase 1 最小原型**：在 `server/` 落 `event_inbox` / `agent_timer` / `agent_session` / `agent_run` 最小表与接口，结合 `mock-mall/` 跑通「电商定时巡检 + 多子 Agent 委派 + 审批挂起恢复」。
2. **火山引擎 APM 接入**：在 `server/` 与 `doc-service/` / Agent 侧配齐 OTel SDK 与 OTLP 上报到火山引擎 APM。
3. **多 Agent 协作文档验证**：在 `doc-service/` 跑通 Agent 客户端直连 Hocuspocus 写入 `Y.XmlFragment` 与 Awareness 光标展示。
