# 火山引擎 APM 接入（OpenTelemetry）

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-24 |
| 状态 | 代码已接入（server / doc-service / web 透传）；本机已用真实 AppKey 实测导出成功（`trace-check exported:true`、WS 全链路无导出错误）；**控制台逐 span 展示仍待人工抽验** |
| 参考 | `HANDOFF-APM.md`、`docs/11-企业级Agent演进Roadmap.md` 核心共识（5）、`docs/07-Agent沙箱凭据隔离与出口代理安全.md` S13 |

---

## 1. 接入概览

| 项 | 值 |
|---|---|
| 协议 | OpenTelemetry OTLP/gRPC（明文，默认 4317） |
| 端点 | `apmplus-cn-beijing.volces.com:4317`（可用 `ETUDE_APMPLUS_ENDPOINT` 覆盖） |
| 鉴权 | 仅请求头 `X-ByteAPM-AppKey: <AppKey>`；无 IAM 签名（Node 侧 gRPC metadata 键为小写 `x-byteapm-appkey`） |
| 服务名 | `etude-server`、`etude-doc-service`（后续 `etude-agent-worker`、`mcp-gateway`） |
| Resource | `service.name`、`service.instance.id=<hostname>:<pid>`、`apmplus.business_type=gen_ai` |
| 开关 | `ETUDE_APMPLUS_APP_KEY` 为空 → 整体 noop，不建 exporter、不发网络请求 |
| 隔离 | 导出失败只记日志，业务照常返回；进程启动/退出各打一行 enabled / disabled 日志 |

启动日志一对：

```text
trace: enabled (apmplus=on endpoint=http://apmplus-cn-beijing.volces.com:4317 service=etude-server ...)
trace: disabled (ETUDE_APMPLUS_APP_KEY 未配置)
```

**读回限制**：APMPlus 控制台查询要走火山云 IAM 签名（AK/SK），没有「curl + 单个 AppKey」就能拉 trace 的查询 API。机器能验证的是「发出去了」（单测 / ForceFlush / 探针 `exported`），逐 span 是否落库靠控制台按 `service.name` 人工抽验。

---

## 2. 服务端（`server/`，Spring Boot 3.5 / Java 21）

### 2.1 装配方式：程序化 OpenTelemetry SDK

选用程序化 SDK（`io.opentelemetry:opentelemetry-sdk` + `opentelemetry-exporter-otlp`，版本由 Spring Boot BOM 管理，当前 1.49.0），**不是 Java Agent**：

> ⚠️ **发送器必须用 gRPC managed-channel**：1.49.0 的 `opentelemetry-exporter-otlp` 默认带 `opentelemetry-exporter-sender-okhttp`，实测对 APMPlus 4317 会报 `FRAME_SIZE_ERROR: 4740180`（把 HTTP/1.1 文本读成 HTTP/2 帧而失败）。`pom.xml` 已排除 OkHttp sender，改用 `opentelemetry-exporter-sender-grpc-managed-channel` + `io.grpc:grpc-netty-shaded:1.71.0`；实测真实 Key 导出成功、错误 Key 被服务端拒绝（`grpc-status:2 empty appKey or appID`）。

- 本项目的凭据走 `application.yml` 的 `spring.config.import` 读仓库根 `.env`，那是 Spring Environment 属性，不是 OS 环境变量；Java Agent 在 JVM 启动时只读 OS env，看不见 `.env`。
- 程序化装配直接读 Spring Environment，本地 `cp .env.example .env` 填 Key 即生效；Key 为空时 `OpenTelemetry.noop()`，单测不碰外网。
- 未来若改用 Java Agent，需要把 Key `export` 到启动脚本的 OS 环境。

相关代码：

| 文件 | 职责 |
|---|---|
| `observability/ApmProperties.java` | `etude.apm.*` 配置绑定（`application.yml` 用 `${ETUDE_APMPLUS_*}` 占位） |
| `observability/TracingService.java` | 建 exporter / BatchSpanProcessor / Resource / W3C propagator；启动日志；`extract` / `inject`；`traceCheck()`；`@PreDestroy` flush + shutdown |
| `observability/TraceFilter.java` | HTTP 入站入口 span（Filter 层，早于 Sa-Token 拦截器） |
| `observability/TraceContent.java` | 内容捕获开关解析、出口前脱敏、8 KiB / 64 KiB 截断 |
| `observability/TraceAttrs.java` | span 属性键统一定义（含为 Phase 1 Agent Worker 预留的 APMPlus AI 伴生键） |
| `service/impl/gateway/BifrostHttpClient.java` | 调 Bifrost 的 CLIENT span + `traceparent` 注入 |
| `controller/DevTraceCheckController.java` | 仅 `dev` profile 注册的 `POST /api/dev/trace-check` 探针 |

### 2.2 入站 HTTP span（`TraceFilter`）

- 顺序：`RequestIdFilter`（`HIGHEST_PRECEDENCE`）→ `TraceFilter`（`+10`）→ DispatcherServlet 里的 Sa-Token 拦截器。**鉴权失败 401、404、409 也会留下入口 span**。
- Span 名：有路由模板时 `GET /api/tenants/{tenantId}/members`（`HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE`），否则用原始 URI。
- 属性双写新旧两套 HTTP 语义约定：
  - 新：`http.request.method`、`http.route`、`http.response.status_code`、`url.path`、`url.scheme`、`server.address`、`server.port`
  - 旧（APMPlus 入口分类器可能只认旧键）：`http.method`、`http.url`、`http.status_code`
  - 业务：`etude.tenant_id`（从 `/api/tenants/{tenantId}/...` 路径解析）、`etude.member_id`（Sa-Token 登录态）、`etude.request_id`（同响应头 `X-Request-Id`）
- **URL 属性一律不带 query**，避免敏感 query 进入 trace（S13）。
- 提取入站 `traceparent`（W3C Trace Context）作为父上下文；返回响应头 `X-Trace-Id`（仅采样时）。
- 不改 `docs/05` 的 `Result` 返回体，traceId 只放响应头 / 日志。

### 2.3 出站与跨进程透传

- `BifrostHttpClient`：每次网关调用创建 CLIENT span `HTTP <METHOD> <path>`，写 `http.request.method` / `http.url`（不含 query）/ `server.address` / `server.port` / 状态码；把当前 `traceparent`（W3C trace context，**不带 baggage / 凭据**）注入出站请求头。
- Bifrost 是外部服务，本仓库没有它的源码；**不声称网关内部已埋点**。若 Bifrost 自身不产出 span，控制台看到的是 server 侧出站 span + 网关日志时间线。它的 `token_usage` 仍是 token 对账来源（现有用量统计口径不变）。
- 后续接入 Agent Worker（Phase 1）时按 `HANDOFF-APM.md` §3.2 的 span 命名/伴生键约定，直接用 `TraceAttrs` 里的常量；审批恢复等异步语义按 §2.4 用新 trace + link/属性关联，不共享请求上下文。

### 2.4 内容捕获与 PII

- 默认 `NO_CONTENT`（`OTEL_INSTRUMENTATION_GENAI_CAPTURE_CONTENT` 未配置或非法值都回退它）。
- 打开 `SPAN_ONLY` / `SPAN_AND_EVENT` 时，内容必须走 `TraceContent.put(...)`：
  - 出口前脱敏：`Authorization` / `Cookie` / `X-ByteAPM-AppKey` / `X-Bifrost-Setup-Token` / `BIFROST_SETUP_TOKEN` / `ETUDE_VIRTUAL_KEY` / `token` / `password` / `secret` 等键值、`Bearer ...`、JSON 里的 token/password、`sk-*`、`bf-*` 都替换为 `[REDACTED]`；
  - 单个文本 part 截断到 8 KiB、属性上限 64 KiB，截断时写 `etude.content.truncated=true`。
- `X-ByteAPM-AppKey` 只进导出器请求头，不写日志、不进 span 属性。
- 目前 etude 还没有 LLM / Tool 调用埋点（Phase 1 Agent Worker 未建）；`TraceContent` 是给后续埋点直接复用的基础。

### 2.5 探针（仅 dev）

`POST /api/dev/trace-check`（`@Profile("dev")` 注册；路径在 `/api/**` 下，默认要求登录）：

1. 发一条 `etude.trace_check`（`etude.probe=true`）span，用临时 `SdkTracerProvider` + `SimpleSpanProcessor` 直连同款 exporter 同步导出；
2. 返回 `Result<TraceCheckVO>`：`{ "enabled": true, "exported": true, "traceId": "...", "detail": "flushed" }`；导出失败 `exported=false, detail=export_failed`；未配置 Key 时 `enabled=false, exported=false, detail=disabled`。不走批量队列：`BatchSpanProcessor.forceFlush()` 可能扫不到刚入队的 span，错 Key 时会误报 `exported=true`。

启动时加 `--spring.profiles.active=dev` 才注册该接口。**`exported=true` 只代表本次探针 span 的导出请求成功，不代表控制台已能查到**。

---

## 3. doc-service（Node / TS / Hocuspocus）

依赖：`@opentelemetry/sdk-node@0.57.2`、`@opentelemetry/exporter-trace-otlp-grpc@0.57.2`、`@opentelemetry/resources@1.30.1`、`@opentelemetry/api@1.9.0`、`@opentelemetry/semantic-conventions@1.30.0`、`@grpc/grpc-js@1.14.7`。

- `doc-service/src/tracing.ts`：`ETUDE_APMPLUS_APP_KEY` 为空 → noop 并打 `trace: disabled`；非空才启动 NodeSDK（只导 trace，不导 metric/log），resource 同上三个键，service.name=`etude-doc-service`。
- 手动 span（Hocuspocus WebSocket 不会被 HTTP 自动埋点覆盖）：
  - `etude.doc.authenticate`（`onAuthenticate`，`etude.document_id` / `etude.member_id` / `etude.role` / `etude.can_write`）
  - `etude.doc.connect`（`onConnect`）
  - `etude.doc.load_document` / `etude.doc.store_document`（`Database` 扩展的 fetch / store）
- **关键链路**：`onAuthenticate` 里 `checkDocumentPermission` 调网站 `POST /api/internal/doc-permissions` 时，把当前 span 的 `traceparent` 头带上 → 网站侧 `TraceFilter` 提取为父上下文 → 结果出现在同一条 trace 里（`etude-doc-service` 的鉴权 span → `etude-server` 的内部权限回调 span）。
- 浏览器 WS URL 上的 `?traceparent=` 会被 Hocuspocus 作为 `requestParameters` 传入 `onAuthenticate` / `onConnect`，doc-service 用它作为父上下文；没有就起自己的根 span。
- 注意：doc-service 原有启动方式只读进程环境变量，**不会自动加载仓库根 `.env`**；要启用需在启动环境里带 `ETUDE_APMPLUS_APP_KEY`（以及可选的 `ETUDE_APMPLUS_ENDPOINT`）。

---

## 4. web（Vue）——保守方案：只透传 traceparent

etude 选 `HANDOFF-APM.md` §3.4 的方案一：浏览器**不上报 span**，只在请求里生成/透传 W3C `traceparent`，trace 数据仍由 server 与 doc-service 上报。

- `web/src/trace.ts`：生成 `00-<32 hex traceId>-<16 hex spanId>-01`；只含随机 ID，不含令牌/原文。
- `web/src/api.ts`：`api()`、刷新令牌、图片上传、表单上传都在请求头带 `traceparent`；401 刷新后重试沿用同一个值。
- `web/src/composables/useCollabDoc.ts`：Hocuspocus WS 地址追加 `?traceparent=...`，供 doc-service 作父上下文。
- 风险提示：浏览器生成的父 span 并不存在。多数后端会把这种 span 当作 trace 根展示，但 APMPlus 控制台是否把它计入 Root Span 列表**必须用真实 AppKey 抽验**；若列表为空，可后续加开关让 server忽略浏览器 `traceparent`（当前未加开关，先按 handoff 建议落地）。

---

## 5. 配置项

`.env.example`（server 自动读 `.env`；doc-service 需进程 env）：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `ETUDE_APMPLUS_APP_KEY` | 空 | 空 = noop |
| `ETUDE_APMPLUS_ENDPOINT` | `apmplus-cn-beijing.volces.com:4317` | 无协议前缀按 `http://`（明文 gRPC） |
| `ETUDE_APM_SERVICE_NAME` | `etude-server` | 仅 server 使用；上线后别随意改 |
| `ETUDE_APM_SAMPLE_RATIO` | `1.0` | 仅 server；0~1 |
| `OTEL_INSTRUMENTATION_GENAI_CAPTURE_CONTENT` | `NO_CONTENT` | `NO_CONTENT` / `SPAN_ONLY` / `SPAN_AND_EVENT` / `EVENT_ONLY`；非法回退 `NO_CONTENT` |

---

## 6. APMPlus AI 视图伴生键（约定，供 Phase 1 埋点用）

| 伴生键 | 写在哪些 span | 值 | 作用 |
|---|---|---|---|
| `apmplus.business_type`（resource） | 全部 | `gen_ai` | 进 AI 应用监控视图 |
| `gen_ai.span.kind` | run 根 / `chat` / `execute_tool` / `retrieval` | `workflow` / `chatmodel` / `tool` / `retriever` | AI Span 类型列 |
| `gen_ai.system` | 同上 | 服务名（官方写 `eino`） | 组件归类 |
| `gen_ai.response.model` | `chat` | 生效模型名 | AI 列表「模型名称」列（`gen_ai.request.model` 它不认） |
| `gen_ai.usage.prompt_tokens` / `completion_tokens` | `chat` + run 根 | 与 `input_tokens` / `output_tokens` 同值 | 旧 token 名双写 |
| `gen_ai.response.finish_reason`（单数） | `chat` | `stop` 等 | 官方写单数字符串，复数数组保留 |
| `gen_ai.is_streaming` | `chat` | bool | 官方同款 |
| `gen_ai.session.id` / `gen_ai.user.id` | run 根 | 会话 / 用户 | APMPlus 会话分析归组 |
| `runinfo.name` / `runinfo.component` | 同 `span.kind` 那批 | 模型名 / `ChatModel`·`Tool`·`Retriever`·`Graph` | 官方组件归类 |

约定：

- 业务标签统一 `etude.` 命名空间：`etude.tenant_id`、`etude.member_id`、`etude.expert_id`、`etude.run_id`；高基数只放 span 属性，不放 metric label。
- 入口 HTTP span 已写 `apmplus.business_type` resource 与旧版 `http.*` 键；其余伴生键常量已在 `TraceAttrs` 备好，等 Phase 1 Agent Worker 埋点时使用。
- TTFT / TPOT 在 AI 视图列为空是官方行为，别为它改埋点；需要就用 `gen_ai.response.time_to_first_chunk` 或自己发 metric。

---

## 7. 验收状态

| 验收项（对应 `HANDOFF-APM.md` §4） | 状态 |
|---|---|
| 4.1.1 启用/禁用启动日志；Key 为空接口照常 | 已本地验证（单测 + 启动日志） |
| 4.1.2–4.1.3 入口 span、新旧 HTTP 属性、401 也留记录 | 单测验证（`TraceFilterTest`，含 401 与 traceparent 提取） |
| 4.1.4 端点不可达业务不受影响 | 已本地验证：server 假 Key + 不可达端点时 `/api/health` 仍 200、`/api/me` 仍 401，日志有 `trace: export failed (N spans)`；doc-service 不可达端点只告警 |
| 4.1.5 APMPlus AI 视图 / Root Span 列表 | 真实 AppKey 已能成功导出（无导出错误日志）；**控制台按 `service.name` / traceId 抽验待做** |
| 4.2.6–4.2.7 Agent Run 全链路 / token 对账 | 待 Phase 1 Agent Worker 落地 |
| 4.2.8 审批恢复 trace 语义 | 待 Phase 1 设计落地 |
| 4.2.9 doc-service → server 权限回调同 traceId | 已端到端验证：stub 回调确认同 traceId；真实 server + 真实 Key 的 WS 协作 `DOC-3001` 连接 synced 且 doc-service / server 均无导出错误（traceId `8a9dc7a8009e56973a58e6076661cad8`）；控制台展示待抽验 |
| 4.2.10 MCP Gateway 跨进程 trace | 未做（ContextForge 不在本仓库配置里；需另核实 OTLP exporter 配置与 traceparent 透传） |
| 4.2.11–4.2.12 内容关闭态 / 脱敏 / S13 | 单测验证脱敏与截断；默认 `NO_CONTENT` 保证不写内容 |
| 4.3 dev 探针 | 已实现 `POST /api/dev/trace-check`（`@Profile("dev")`） |

本地机器验证证据：

- `cd server && mvn test`：54 个测试全绿（新增 `TracingServiceTest`、`TraceFilterTest`、`TraceContentTest`、`BifrostHttpClientTraceTest`、`DevTraceCheckControllerTest` 共 14 个）。
- `cd web && npm run typecheck && npm run build`：通过。
- `doc-service`：无 Key 启动打 `trace: disabled`；设假 Key + 不可达端点时 span 生成 `traceparent`、shutdown 仅告警、进程正常退出。
- 服务端真实启动冒烟（构建 jar + 本地 PG，临时端口）：无 Key 输出 `trace: disabled`、`/api/health` 200、未登录 `/api/me` 401、无 `X-Trace-Id`；假 Key + 不可达端点输出 `trace: enabled`、`/api/health` 200 且响应带 `X-Trace-Id`、日志有 `trace: export failed`，AppKey 值在日志中出现 0 次。
- WS 链路脚本验证：带 `?traceparent=00-<traceId>-<spanId>-01` 连 doc-service（stub 权限回调服务），回调请求头 `traceparent` 的 traceId 与浏览器传入一致（spanId 为 doc-service 鉴权 span 新生成）。
- 2026-12-24 真实 AppKey 实测（server 8090 + doc-service 1235，`.env` 填 Key 后）：
  - `POST /api/dev/trace-check` 返回 `{"enabled":true,"exported":true,"traceId":"0479e3b0f331dbaf7acf92b53dc42619","detail":"flushed"}`，日志无任何导出失败。
  - 用演示账号登录后带 `?traceparent=00-8a9dc7a8009e56973a58e6076661cad8-...-01` 连接 `DOC-3001`：WS `synced`，doc-service 与 server 日志均无导出错误，AppKey 出现 0 次。
  - 错 Key 对照：导出失败日志 `Server responded with gRPC status code 2. Error message: empty appKey or appID`（证明鉴权头真实生效）。
  - 探针修复后复验（项目改名 `etude` 后）：真实 Key `trace-check` 返回 `{"enabled":true,"exported":true,"traceId":"6b763cfe280adc4e8bc9cda064535d04","detail":"flushed"}`；同一构建换假 Key 返回 `{"enabled":true,"exported":false,"detail":"export_failed"}`（修复前会误报 `exported:true`）；真实 WS 链路 `DOC-3001` synced，traceId `557fd368986d033d1b8c5af337d440ee`，两端日志均无导出错误、AppKey 出现 0 次。

---

## 8. 已知边界与坑

1. **读回限制**：没有单 AppKey 的查询 API；`exported=true` / ForceFlush 成功 ≠ 控制台有数据，务必控制台按 `service.name` 实看。
2. **明文 4317**：流量不加密，只有请求头里的 AppKey；不要把用户原文 / 密钥无脑塞进去。要 TLS 或换端点先查 APMPlus 最新接入文档。
3. **Java Agent 坑**（本项目已规避）：Java Agent 读 OS env，不读 `spring.config.import` 的 `.env`。
   同类的 Java 侧坑：OTel 1.49 默认 OkHttp gRPC 发送器对 APMPlus 报 `FRAME_SIZE_ERROR: 4740180`，必须换 `sender-grpc-managed-channel`（见 §2.1）。
4. **浏览器 traceparent 的父 span 不存在**：见 §4 风险提示，待控制台抽验。
5. **Agent Worker / MCP Gateway 尚未埋点**：Bifrost 内部是否有 span 取决于它自身；ContextForge 的 OTLP exporter 配置项与 `traceparent` 透传行为未在本仓库核实。
6. **指标 / 日志未接入**：本次只做 trace；`tm` 的指标 exporter 空壳教训见 `HANDOFF-APM.md` §5.4，不要照抄。
7. **`doc-service` 不自动读根 `.env`**：沿用现有进程环境变量方式。
8. **不要改 `docs/05` 的 Result 返回体塞 traceId**：traceId 只放 `X-Trace-Id` 响应头 / 日志。

---

## 9. 参考真源

- `HANDOFF-APM.md`（yk-tako 已跑通事实、伴生键、落地路线、验收清单）
- `docs/11-企业级Agent演进Roadmap.md` 核心共识（5）
- `docs/07-Agent沙箱凭据隔离与出口代理安全.md` S13
- `docs/05-开发规范.md`（接口返回体、分层与日志约束）
