# 火山引擎 APM 接入参考（Handoff）

| 项目 | 内容 |
|---|---|
| 日期 | 2026-12-24 |
| 面向 | etude 的下一场施工会话 |
| 来源 | yk-tako 已落地并验收的实现（Go 引擎 + 记忆服务 tm） |
| 对应 etude 计划 | `docs/11-企业级Agent演进Roadmap.md` 核心共识（5）、Phase 2 第 4 项 |
| 性质 | 参考 + 施工建议，不是 etude 的已实施文档；动手前按 etude `docs/05-开发规范.md` 走 |

---

## 0. 一句话结论

etude 的 Roadmap 要的是「接火山引擎 APM，标准 OpenTelemetry（OTLP）透传 `traceparent` 与业务标签，贯通 Web / Agent Worker / Bifrost / MCP Gateway，按 Session → Run → LLM/Tool/SubAgent/Memory/Approval 看瀑布流」。yk-tako 已经跑通同一条路，可以直接抄的部分是：

1. **接入参数**：OTLP/gRPC，端点 `apmplus-cn-beijing.volces.com:4317`，明文、`insecure`，鉴权只需一个请求头 `X-ByteAPM-AppKey: <AppKey>`；没有 IAM 签名，配置一个 Key 就能发。
2. **服务装配方式**：环境变量控制、Key 缺失就整体 noop、导出失败只记日志不影响业务、启动日志打印 enabled/disabled。
3. **APMPlus AI 视图伴生键**：只发裸 `gen_ai.*` 会让控制台 Root Span 列表为空、AI Span 列表模型名全 `-`；必须补一组 APMPlus 私有约定字段。
4. **trace 结构约定**：入口 HTTP span → run 根 `invoke_agent` → 模型 `chat` / 工具 `execute_tool` / 内部步骤 `tako.step.*`；业务标签与 token 口径都有具体写法。
5. **两个现实约束**：APMPlus 没有可被脚本用单个 AppKey 调用的查询 API（读回要走火山云 IAM 签名）；TTFT/TPOT 列在 AI 视图里为 `-` 是官方行为，不是接入坏了。

⚠️ etude 是 Java（Spring Boot 3.5）+ Node（doc-service）+ Vue（web）+ Go（mock-mall），yk-tako 是 Go + Vue。**协议与字段约定可以照抄，SDK 装配代码不能照抄**，下面第 3 节给的是按 etude 技术栈的落地路线，其中标注「需核实」的地方请在施工前实际验证。

---

## 1. yk-tako 现状：已跑通的事实

### 1.1 两条上报通道

| 通道 | 上报什么 | 协议 | 代码位置 |
|---|---|---|---|
| 引擎 trace | run 全链路 span | OTLP/gRPC | `yk-tako-eino/internal/observability/trace.go`；装配入口 `cmd/yktako/main.go:178` |
| tm 记忆服务 | 请求日志（OTLP log），指标代码是空壳 | OTLP/gRPC log / metric | `yk-tako-eino/third_party/yk-tako-mem/tm/otelx.go` |

引擎启动时 `observability.Setup(ctx)` 读环境变量：

| 变量 | 用途 |
|---|---|
| `TAKO_APMPLUS_APP_KEY` | 非空才启用；值放进 `X-ByteAPM-AppKey` 头 |
| `TAKO_APMPLUS_ENDPOINT` | 可选，默认 `apmplus-cn-beijing.volces.com:4317` |
| `OTEL_INSTRUMENTATION_GENAI_CAPTURE_CONTENT` | 内容捕获开关（见 1.5） |

- 明文 4317（`otlptracegrpc.WithInsecure()`），**没有 TLS，也没有额外签名流程**。
- Key 为空 → noop，不建 exporter、不发网络请求；本地开发和单测不碰外网。
- 启动日志一对：`trace: enabled (apmplus=on endpoint=…)` 或 `trace: disabled (TAKO_APMPLUS_APP_KEY 未配置)`。
- 导出器出错只进 `log.Printf`，业务照跑（观测坏了不能拖垮 run）。
- 批量发送（`sdktrace.WithBatcher`，约 5 秒一批）；进程退出前 `ForceFlush`。

tm 侧多一条特点：配置可以在控制台的「部署设置」页改（`tm/deploy.go` 的 `apmEndpoint` + 密封保存的 `apmAppKey`，库值覆盖 env），保存后 `onDeployChanged` 回调调 `Exporter.Reconfigure` **热换导出器，不重启进程**。

**不要照抄的一处**：`tm/otelx.go:78-80` 里 metric exporter 建出来后被 `_ = metricExp` 丢掉，`MeterProvider` 没挂 reader——目前 tm 实际只导出请求日志，指标没真发。etude 如果要做指标，自己按 OTel 正确范例接 `PeriodicReader` 并到控制台实测。

### 1.2 Resource 属性（三条，缺一不可）

```text
service.name            = yktako            （tm 服务写 tako-mem）
service.instance.id     = <hostname>:<pid>  （多副本下区分执行者）
apmplus.business_type   = gen_ai            （APMPlus AI 应用监控视图的入场标记）
```

最后一条来自 APMPlus 官方 Eino 埋点 `github.com/cloudwego/eino-ext/callbacks/apmplus` 的约定（yk-tako 2026-12-03 从源码核对）。**没有它，该服务不进 AI 应用监控视图。**

### 1.3 trace 树与关键字段

一次 `POST /api/runs` 的完整链路（详细真源 `doc/54-运行级OTel追踪.md` 第 2、3 节）：

```text
POST /api/runs                        HTTP 入口 span（SERVER）
  └─ invoke_agent yktako              run 根 span（CLIENT，gen_ai.operation.name=invoke_agent）
       ├─ tako.step.quota / workspace / history / recall / compact / finalize   INTERNAL
       │    └─ tako.step.recall 下：search_memory、retrieval
       ├─ chat <model>               每次模型调用（CLIENT，gen_ai.span.kind=chatmodel）
       └─ execute_tool <name>        每次工具执行（CLIENT，gen_ai.span.kind=tool）
```

已经踩过并写进文档的四个关键决定：

1. **入口 span 挂在鉴权之前**，401/404/409 也能留下入口记录；写完 202 入口 span 就结束，run span 之后才结束（父子时间不重叠在 OTel 里合法）。**不能把请求 ctx 直接交给后台 worker**，只带 span context + 入口起手时刻（`tako.run.start_delay_ms` = run 起跑 − 收到请求）。
2. **业务归组用三层键**：`gen_ai.conversation.id = sessionId`（同一会话多场 run）、`tako.run.id` + `tako.run.epoch`（同一 run 崩溃续跑，epoch 递增，每次执行一条新 trace）、`tako.workspace.id`（跨会话但同项目）。没有造一个客户端不传的「任务 ID」。
3. **根 span 的 token 口径必须能对账**：根 span 的 `gen_ai.usage.input_tokens` / `output_tokens` = 对话账本（主代理 + 子代理的 assistant 条目之和），并写 `tako.usage.scope=conversation` 钉死；折叠摘要、记忆抽取各有自己的子 span/独立 trace，**不混进根 span**，否则和页面 usage 帧对不上。
4. **业务标签放 span 属性，走自有命名空间**：`tako.tenant.id`、`tako.run.id`、`tako.run.epoch`、`tako.workspace.id`、`tako.model.ref` 等。不认识的接收端只当附加属性，不污染 `gen_ai.*` 语义约定。

`chat` span 上的主要内容属性：`gen_ai.request.model`、`gen_ai.response.model`、`gen_ai.usage.input_tokens` / `output_tokens` / `total_tokens`、`gen_ai.response.finish_reasons`、`gen_ai.response.time_to_first_chunk`；内容开关打开时写 `gen_ai.input.messages` / `gen_ai.output.messages` / `gen_ai.system_instructions`。

### 1.4 APMPlus AI 视图伴生键（2026-12-03 补，重要）

只发标准 OTel GenAI 属性时，APMPlus 控制台暴露三个问题：Root Span 列表为空、AI Span 类型列 `-`、模型名称列 `-`。补齐以下「伴生键」（规范主键不动，别名双写，照官方 `eino-ext/callbacks/apmplus` 字段表）后 Root Span 列表恢复有数据：

| 伴生键 | 写在哪些 span | 值 | 作用 |
|---|---|---|---|
| `apmplus.business_type`（resource） | 全部 | `gen_ai` | 进 AI 应用监控视图 |
| `gen_ai.span.kind` | run 根 / `chat` / `execute_tool` / `retrieval` | `workflow` / `chatmodel` / `tool` / `retriever` | AI Span 类型列 |
| `gen_ai.system` | 同上 | 自己服务的名字（官方写 `eino`） | 组件归类 |
| `gen_ai.response.model` | `chat` | 生效模型名 | AI 列表「模型名称」列（`gen_ai.request.model` 它不认） |
| `gen_ai.usage.prompt_tokens` / `completion_tokens` | `chat` + run 根 | 与 `input_tokens` / `output_tokens` 同值 | 旧 token 名，双写两套 |
| `gen_ai.response.finish_reason`（单数） | `chat` | `stop` 等 | 官方写单数字符串，复数数组保留 |
| `gen_ai.is_streaming` | `chat` | bool | 官方同款 |
| `gen_ai.session.id` / `gen_ai.user.id` | run 根 | 会话 / 用户 | APMPlus 会话分析归组键 |
| `runinfo.name` / `runinfo.component` | 同 `span.kind` 那批 | 模型名 / `ChatModel`·`Tool`·`Retriever`·`Graph` | 官方组件归类 |
| `http.method` / `http.url` / `http.status_code`（v1.23 旧 semconv 键） | HTTP 入口 span | 与新版键同值 | 部分后端入口分类器只认旧键（Root Span 列表候选项之一） |

另外一处刻意偏离：`execute_tool` 的 span kind 从 INTERNAL 改为 **CLIENT**，对齐官方 callback——否则工具调用可能被轨迹视图分类器丢弃。

**TTFT / TPOT 列为空是官方行为**：官方 callback 也只把它们发成 metric 直方图，不写 span 属性。

### 1.5 内容开关与 PII

- 开关用 OTel GenAI 规范定义的标准环境变量 `OTEL_INSTRUMENTATION_GENAI_CAPTURE_CONTENT`：`NO_CONTENT`（规范默认）/ `SPAN_ONLY` / `SPAN_AND_EVENT` / `EVENT_ONLY`。未配置或非法值回退 `NO_CONTENT`。
- yk-tako 的本地 `.env` 写的是 `SPAN_ONLY`（排障要看原文），但 `doc/54` 明确写了：**这是本仓库本地选择，多租户上线前必须先补出口前掩码，否则默认开就是把用户原文推给观测后端。**
- 即使打开也有体积上限：每个文本 part 8 KiB、每个属性序列化后 64 KiB，超了截断并写 `tako.content.truncated=true`。
- `doc/54` 列的行业结论（值得抄）：只有「全采/全不采」不够，真正要的是**出口前掩码**（Langfuse 的做法：在进程内 SDK hook / OTel processor 把手机号、身份证、token 替换掉，不能指望后端）。yk-tako 本篇未做掩码，登记为欠账。

⚠️ etude 是企业多租户 + 安全样板定位，且 `docs/07-Agent沙箱凭据隔离与出口代理安全.md` S13 要求 APM trace 里找不到任何真实 Token、Cookie、虚拟 Key 或完整敏感 query。**建议 etude 默认 `NO_CONTENT`，只在排障时显式打开；如果打开，先在进程内做脱敏/黑名单（Authorization、Cookie、`ETUDE_VIRTUAL_KEY`、`BIFROST_SETUP_TOKEN`、供应商 Key 等）后再写 span 属性。** `X-ByteAPM-AppKey` 本身绝不能进 span 属性或日志。

### 1.6 验证与读回限制

- 主动探针：`POST /api/dev/trace-check`（需登录，`internal/runengine/server.go:345`），发一条最小 span 返回 `exported:true`。
- 进程日志打 `trace <sessionId>/<runId> traceId=<32 hex>`，方便从 runId 去控制台搜 traceId。
- 活体测试：`yk-tako-eino/third_party/yk-tako-mem/tm/otelx_live_test.go`，只有 `TM_APMPLUS_LIVE=1` 且提供 `TAKO_APMPLUS_APP_KEY` 才跑，不打印密钥值。
- **读回限制**：APMPlus 控制台查询要火山云 IAM 签名（AK/SK），脚本没有这套凭据，所以**没有 curl + 单 AppKey 就能拉 trace 的查询 API**。机器验收只能验证「发出去了」（exporter 无错 / ForceFlush 成功 / trace-check 返回 exported），逐 span 是否落库靠控制台按 `service.name` 人工抽验。
- 2026-12-03 实测记录：trace / metric / log 三信号独立 smoke 程序对 `apmplus-cn-beijing.volces.com:4317` 真发成功，引擎 trace-check `exported:true`，用户控制台确认 Root Span 列表有数据。

---

## 2. 可迁移的设计原则（为什么这么做）

只列 etude 同样会撞上的问题，每条对应「没它会怎样」：

1. **字段名用公共语言，私有字段加命名空间**：`gen_ai.*` 逐字取自 OTel GenAI registry（别自造 `gen_ai.foo`），自家业务字段用 `etude.*` 或 `etude.tenant_id` 这类前缀。没它：换观测后端要重写埋点，或者和 APMPlus 的 AI 视图字段撞车。
2. **provider 报的 usage 是唯一账本**：根 span 的 token 只写能和对账页/账单逐值对上的那个口径，并显式写 scope；内部额外调用（摘要、记忆抽取）单独成 span。没它：trace 上的 token 和 etude 用量统计/网关日志里的 token 永远差一截，看板打架没人信。
3. **入口 span 和后台任务用 span context 连接，不共享请求生命周期**：HTTP 请求写完响应就结束；Agent run / durable task 可能在另一个线程/进程/时间点跑。把 span context（必要时加起手时间）存进任务/事件记录，异步侧以它为 parent 或 link 起新 span。没它：异步任务永远是断头 trace，查不到「用户点了什么触发了这次 run」。
4. **挂起/恢复（HITL）要提前定 trace 语义**：yk-tako 的选择是崩溃续跑生成新 trace，靠 `run_id` + `epoch` 归组，不假装接上旧 trace。etude 的 Approval 挂起→回复→唤醒很可能跨进程、跨分钟甚至跨重启；建议：把触发时的 `traceparent` / `trace_id` 存进 `agent_session` / `event_inbox` / `deferred_tool_call` 行，恢复时用 link 或属性关联，而不是等一个早已结束的 parent span。没它：审批恢复后的 trace 和审批前是两棵树，无法回答「这次审批卡了多久」。
5. **观测失败必须隔离**：Key 缺失、端点不通、exporter 报错都不能让登录/文档/Agent 请求失败；启动期和运行期各打一行可诊断的日志。没它：观测后端抖一下，全站 500。
6. **业务字段放 span 属性，别放 metric label**：tenant_id / member_id / expert_id / run_id 都是高基数；span 属性支持按值检索，metric label 会把存储基数打爆（etude `docs/07` 已有同样结论）。
7. **开关在装配处解析一次**：内容开关、采样率等只在 instrumentation 装配层读 env，业务代码不问「开关开没开」。没它：散落各处的 if 分支会漂移。

---

## 3. 对 etude 的落地路线（按现有技术栈）

### 3.0 前置决定（施工前先定）

1. **AppKey 来源**：去火山云 APMPlus 控制台建应用拿端点与 AppKey（别人的产品操作，替不了）。一个部署对应一个 APMPlus 应用；etude 建议先一个 AppKey 多个 `service.name`（`etude-server`、`etude-doc-service`、`etude-agent-worker`、`mcp-gateway`），控制台按服务筛选。
2. **Service 命名**：定死并写进文档，之后改服务名等于换一个观测实体。
3. **采样**：yk-tako 默认全采（本地/未上线阶段）。etude 本地开发可以全采，演示环境建议定一个明确采样率并写进 env。
4. **内容与 PII 默认值**：建议 `NO_CONTENT` 默认、排障显式开；若开，按 1.5 先列脱敏黑名单。
5. **业务标签命名**：Roadmap 写的是 `tenant_id` / `member_id` / `expert_id` / `run_id`。建议统一成带命名空间的形式（如 `etude.tenant_id`、`etude.member_id`、`etude.expert_id`、`etude.run_id`），避免与行业属性撞名；同时为 APMPlus 角色写 `gen_ai.session.id`、`gen_ai.user.id`（见 1.4）。定完写进文档，不要各处自创。
6. **trace 关联键**：Session → Run 的 ID 必须稳定；审批恢复/定时唤醒复用 `run_id`，并决定是否沿用 trace（建议按 2.4：新 trace + link/属性关联）。

### 3.1 `server/`（Spring Boot 3.5 / Java 21）

两条路，先选一条：

**路线 A（推荐先试）：OpenTelemetry Java Agent 自动埋点**
- 启动加 `-javaagent:opentelemetry-javaagent.jar`（或对应 jar 放 `server/` 外，不入库）。
- 标准环境变量：`OTEL_SERVICE_NAME=etude-server`、`OTEL_EXPORTER_OTLP_ENDPOINT=http://apmplus-cn-beijing.volces.com:4317`、`OTEL_EXPORTER_OTLP_HEADERS=X-ByteAPM-AppKey=<key>`、`OTEL_EXPORTER_OTLP_PROTOCOL=grpc`、`OTEL_TRACES_EXPORTER=otlp`、`OTEL_RESOURCE_ATTRIBUTES=apmplus.business_type=gen_ai`。
- 自动覆盖 Spring MVC 入站 HTTP、JDBC、RestTemplate/RestClient 出站等；业务标签用一个小型 Spring `HandlerInterceptor`/Filter：从 sa-token 拿登录态，写 `Span.current().setAttribute("etude.tenant_id", …)` 等。
- 注意 1（etude 特有坑）：`server/src/main/resources/application.yml` 用 `spring.config.import` 读仓库根 `.env`，那是 **Spring Environment 属性文件，不是进程环境变量**；Java agent 在 JVM 启动时读的是 OS env。要让它生效，启动脚本里把 key export 出来，或者写程序化配置（`AutoConfiguredOpenTelemetrySdk` / 自定义 `Resource` 与 exporter），不要假设 `.env` 里的值 agent 能看见。
- 注意 2：用 `http://` 前缀（或显式 insecure）才能走明文 4317；没有这个配置时 SDK 可能尝试 TLS 失败。

**路线 B：Spring Boot 3.5 自带 Micrometer Tracing + OTLP**
- 依赖 `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`；在 `application.yml` 配 endpoint 与 `X-ByteAPM-AppKey` 头，采样率等。
- **需核实**：Spring Boot 3.5 的 `management.otlp.tracing.*` 属性里 header 的具体键名、HTTP vs gRPC transport 的配置方式、以及是否有 `insecure` 开关；施工前对照 Spring Boot 3.5 文档实跑一次看控制台有没有数据。没有自动埋点的 JDBC/HTTP 依赖细节需自己补齐。

无论哪条路：
- **入口 span 要覆盖未登录请求**（鉴权失败 401 也能看到入口 amp），并同时写新旧两套 HTTP 属性（1.4 最后一行）。
- **HTTP 出站到 Bifrost / MCP Gateway / mock-mall 要自动或手动带 `traceparent`**，这是「贯通」的前提。
- 不要改 `docs/05` 定义的 JSON 返回体来腾字段：traceId 可以放响应头（如果需要），不进 `Result.data`。

### 3.2 跨进程透传：Bifrost / MCP Gateway / Agent Worker

- **W3C Trace Context**：所有 HTTP 调用带 `traceparent`（必要时 `tracestate`）；不要在 baggage 里放凭据或用户原文（etude `docs/07` 已要求）。
- **Bifrost 网关**（外部服务，`ETUDE_GATEWAY_URL`）：**需核实**它是否支持 OTel 或至少透传 `traceparent`。若不支持：
  - 至少在 server 发出请求时把 `traceparent` 带上，并记录网关返回的 request id，控制台按 server span 的 outbound 属性与网关日志对时间线；
  - 不要声称「网关内部已埋点」——没有 span 就是没有。
  - 网关用量/日志里的 `token_usage`（见 etude 最近提交 `d37c8a0`）可以作为 span 上 token 的对账来源，口径要像 yk-tako §2.3 那样钉死。
- **MCP Gateway（IBM ContextForge）**：etude `docs/01-总体方案.md` 已记录它原生支持 OpenTelemetry 观测。配置它的 OTLP exporter 指向 APMPlus（同端点 + 同 `X-ByteAPM-AppKey` 头，核实它是否支持自定义 header），服务名定 `mcp-gateway`；确保 ContextForge 接受并向后端工具透传 `traceparent`（核实配置项名）。
- **Agent Worker（Phase 1 尚未成型）**：先把 span 约定写死再写代码：
  - `Session` 级：`gen_ai.session.id` 归组（可用 `gen_ai.conversation.id`）；不一定单独开常驻 span，作为 run 根的属性更稳。
  - `Run` 根：`invoke_agent <expert>`，带 `gen_ai.operation.name=invoke_agent`、`gen_ai.span.kind=workflow`、`etude.run_id`、触发源（user/timer/inbox/approval）属性、`etude.tenant_id` / `etude.member_id` / `etude.expert_id`。
  - LLM 调用：`chat <model>`，`gen_ai.span.kind=chatmodel`、request/response model、新旧两套 token 键、finish reason、usage。
  - 工具：`execute_tool <name>`，`gen_ai.span.kind=tool`、tool 名与耗时；参数/结果默认不写，内容开关打开时写并截断/脱敏。
  - 子 Agent：`invoke_agent <sub-agent>`（或 `gen_ai.operation.name=invoke_agent` + parent = 调用它的 run/工具 span）。
  - Memory / Approval：内部步骤用 INTERNAL span（如 `etude.step.memory_recall`、`etude.step.approval_wait`），只有计数/状态等摘要，不伪装成 `gen_ai.*` 词表外的操作。
  - 审批挂起：span 在挂起时结束；恢复时新 trace 用 link 指向挂起 trace，或写 `etude.run_id` + `etude.approval_id` 归组（见 2.4）。

### 3.3 `doc-service/`（Node / TS / Hocuspocus）

- 依赖：`@opentelemetry/sdk-node`、`@opentelemetry/auto-instrumentations-node`、`@opentelemetry/exporter-trace-otlp-grpc`（版本按 Node 版本选，需核实）。
- 初始化时 resource 写 `service.name=etude-doc-service`、`apmplus.business_type=gen_ai`；exporter 端点 + metadata 头 `X-ByteAPM-AppKey`（gRPC metadata 键名小写 `x-byteapm-appkey`，具体看 exporter API，需核实）。
- Hocuspocus 的 WebSocket 不会被 HTTP 自动埋点包全：在 `onAuthenticate`、`onConnect`、`onStoreDocument` 手动开 span。
- **最有价值的一条链路**：`doc-service` 的 `checkDocumentPermission`（`doc-service/src/server.ts` 里 `fetch` 调网站 `POST /api/internal/doc-permissions`）把当前 span 的 `traceparent` 放进请求头，网站侧 OTel 自动接上——文档打开/权限校验就和 server 在一条 trace 里。WS 建连时的 `traceparent` 可以从客户端 query 参数带进来（需定义协议），没有就由 doc-service 自己起根 span。

### 3.4 `web/`（Vue）

yk-tako **没有**做浏览器埋点（它的前端 trace 只到服务端日志的 traceId 跳转控制台），所以这块无现成经验可抄，**需先做 spike 核实**：

- APMPlus 是否接受浏览器 OTLP/HTTP 上报、跨域 CORS 是否可配；标准 OTLP trace exporter 走 HTTP/protobuf，**不要**假设浏览器能直连 4317 gRPC。
- 方案一（保守）：浏览器只在 fetch 拦截器里生成/透传 `traceparent` 到 server（保证用户动作和服务端 trace 串起来），trace 数据仍由服务端上报。这条不依赖 APMPlus 的浏览器接入能力。
- 方案二（完整）：`@opentelemetry/sdk-trace-web` + fetch instrumentation + OTLP HTTP exporter；确认端点/头/CORS 后再上。
- 无论哪种：不把令牌、用户原文写进 span 属性。

### 3.5 配置与仓库约定

- 根 `.env.example` 增补（按现有 properties 格式，注释写清「不填 = 本地 noop」）：
  ```properties
  # 火山引擎 APMPlus（OTLP/gRPC；AppKey 缺失则不上报，本地开发无需填写）
  ETUDE_APMPLUS_APP_KEY=
  ETUDE_APMPLUS_ENDPOINT=apmplus-cn-beijing.volces.com:4317
  # 内容捕获：NO_CONTENT（默认，建议）/ SPAN_ONLY（排障时才开，含用户原文）
  OTEL_INSTRUMENTATION_GENAI_CAPTURE_CONTENT=NO_CONTENT
  ```
- 密钥不入库、不进日志、不进 span 属性；`.env` 已在 `.gitignore`。
- 新增文档按 etude 惯例放 `docs/`（例如 `docs/12-火山引擎APM接入.md`），施工完更新 `HANDOFF.md` 与 Roadmap 状态；涉及 JSON 接口变化遵守 `docs/05`（`Result` 信封、`X-Request-Id` 等），本项正常不需要改任何业务响应体。
- 本地/单测离线：Key 为空时 SDK 要么不初始化、要么不注册 exporter；确保 `mvn test` 不依赖外网。

---

## 4. 验收清单

### 4.1 最小可用（先打穿 server 一条）

1. 配好 `ETUDE_APMPLUS_APP_KEY`，启动 `server/`，启动日志出现 enabled 行（Key 为空时出现 disabled 行，且所有接口照常工作）。
2. 调一次登录或任意业务接口，在 APMPlus 控制台按 `service.name=etude-server` 查到该请求入口 span；未登录 401 也应能查到（若入口中间件在鉴权之前）。
3. 入口 span 上有 `http.request.method` / `http.route` / `http.response.status_code`（以及旧版 `http.method` / `http.url` / `http.status_code`）。
4. 故意把 `ETUDE_APMPLUS_ENDPOINT` 改成不可达地址：业务接口仍正常返回，日志里有导出错误，进程不崩。
5. APMPlus AI 视图：按 1.4 补齐伴生键后，Root Span 列表能看到记录（不能只验证 OTLP 发出去了；控制台空了就是伴生键没齐或 resource 缺 `apmplus.business_type`）。

### 4.2 全链路（按 Roadmap 完成线）

6. 一次 Agent Run 在 APMPlus 里有完整树：入口/触发 → Run 根（`invoke_agent`）→ 至少一条 `chat` + 一条 `execute_tool`，带 `tenant_id` / `member_id` / `expert_id` / `run_id` 属性（用定好的命名）。
7. token 对账：Run 根（或 `chat` 求和）的 input/output token 与 etude 自己的用量统计/网关日志 `token_usage` 逐值对得上，并写清口径（参考 2.2）。
8. 审批挂起 → 用户回复 → 恢复执行：控制台能通过 `run_id` / `session_id` 找到前后两段 trace，且说明清楚是 link 还是新 trace（不能是找不到的孤片）。
9. `doc-service`：打开文档触发权限回调时，server 侧能看到来自 `etude-doc-service` 的同一 traceId 子 span（`traceparent` 透传生效）。
10. MCP Gateway：至少一条「server → MCP Gateway → mock-mall 工具」的跨进程 trace 能串起来（或文档明确记录网关不支持时的替代关联方式）。
11. 内容关闭态：`NO_CONTENT` 下 span 属性里没有任何用户原文/工具入参/结果；打开态下验证脱敏黑名单生效（Authorization、Cookie、各类 token 不出现在任何 span/日志属性）。
12. etude 安全验收 S13 扩展一条：检索 Proxy 应用日志、APM trace、错误堆栈，找不到任何真实 Token、Cookie、`BIFROST_SETUP_TOKEN`、虚拟 Key 或完整敏感 query。

### 4.3 机器验收建议

- 加一个受保护探针端点（类似 yk-tako `POST /api/dev/trace-check`，仅 dev profile 注册），返回 `exported:true/false`，用于「配置是否生效」的 smoke。
- 记住读回限制：没有火山云 IAM AK/SK 就没有脚本查询 API；能自动断言的是「发出无错」，落库与视图正确性要控制台人工抽验。把这一点写进验收文档，别假装自动化覆盖了。

---

## 5. 坑与不要照抄的部分

1. **裸 OTLP 不等于 APMPlus 视图有数据**：`apmplus.business_type=gen_ai` + 伴生键（1.4）都要；否则根 span 列表空、模型名 `-`。补键后具体是哪个键起的作用 yk-tako 没有单独归因（resource 键与旧版 `http.*` 键是候选），etude 接入时最好逐项试一次。
2. **TTFT / TPOT 在 AI Span 列表为空是官方行为**，别为它改埋点；需要就用 span 上的 `gen_ai.response.time_to_first_chunk` 或自己发 metric。
3. **exporter ForceFlush 成功 ≠ 控制台能查到**：网络 RPC 成功只证明发出去了；务必到控制台按服务名实看。
4. **tm 的指标导出是空壳**（`_ = metricExp`，MeterProvider 没挂 reader），不要照抄这段；etude 要指标就按 OTel 正确写法接并实测。
5. **Java agent 读 OS 环境变量，不读 Spring `spring.config.import` 的 `.env`**（3.1 注意 1）。这是最可能在 etude 卡半天的坑。
6. **明文 4317 + AppKey 头**：流量不加密（只有 header 里的 Key），别把用户原文/密钥无脑塞进去；要 TLS 或换端点先查 APMPlus 最新接入文档。
7. **内容捕获默认值**：yk-tako 本地 default-on 是排障选择，不是给企业多租户的推荐；etude 默认关、要开先脱敏。
8. **异步任务的 parent 不要在请求线程结束后才结束**，也不要把请求 ctx 传进线程池/事件队列；用 span context（+ link）明确父子/关联关系。
9. **不要改 `docs/05` 的 JSON 返回体**来塞 traceId；需要的话放响应头或日志。
10. **不要把 `tenant_id` / `member_id` / `run_id` 放 metric label**（高基数）；放 span 属性。
11. **别写死单机/单进程**（Roadmap 共识 6）：trace 上下文要能跨进程传递（traceparent header / 持久化在任务行里），不能只靠进程内 ThreadLocal。

---

## 6. 施工前需核实清单（yk-tako 没覆盖、或 etude 栈特有）

- [ ] APMPlus 应用创建流程与 AppKey 获取（控制台），确认 etude 的账号/地域对应 `apmplus-cn-beijing.volces.com:4317`。
- [ ] Spring Boot 3.5 + Java 21 选路线 A 还是 B；若 B，核实 `management.otlp.tracing.*` 的 endpoint/header/transport 属性名与明文配置。
- [ ] OTel Java agent 版本与 Spring Boot 3.5.16 / Java 21 兼容性，以及是否与 sa-token / MyBatis-Plus 有冲突（一般无）。
- [ ] Bifrost 是否支持 OTel 或透传 `traceparent`；不支持时的替代关联方案。
- [ ] IBM ContextForge 的 OTLP exporter 配置项（端点、自定义 header、采样）与 `traceparent` 透传行为。
- [ ] doc-service：Node OTel SDK 版本、gRPC metadata 头写法、Hocuspocus 4.11 的 hook 里如何拿到连接上下文。
- [ ] 浏览器侧：APMPlus 是否支持浏览器 OTLP/HTTP 上报与 CORS；不支持就走「只透传 traceparent」的保守方案。
- [ ] 采样率、内容开关默认值、业务标签命名最终定稿。

---

## 7. yk-tako 参考真源（同机可读）

| 内容 | 位置 |
|---|---|
| OTel 追踪总设计（名词、Span 形状、内容开关、入口/异步关系、APMPlus 伴生键、读回限制） | `/Users/yuweikang/dev/ykcode/learn/yk-tako/doc/54-运行级OTel追踪.md` |
| 记忆服务日志/指标出口与控制台热换 | `/Users/yuweikang/dev/ykcode/learn/yk-tako/doc/109-记忆独立产品与模型配置.md` §7.6 |
| 引擎装配与 exporter（环境变量、noop、resource、批量导出） | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/internal/observability/trace.go` |
| 启动调用点 | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/cmd/yktako/main.go:178` |
| span 命名与属性常量 | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/internal/runengine/trace.go` |
| run 根/入口 span/探针 | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/internal/runengine/trace_run.go` |
| tm 侧热换导出器 | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/third_party/yk-tako-mem/tm/otelx.go` |
| 活体导出测试（gated） | `/Users/yuweikang/dev/ykcode/learn/yk-tako/yk-tako-eino/third_party/yk-tako-mem/tm/otelx_live_test.go` |
| etude Roadmap 原文 | `docs/11-企业级Agent演进Roadmap.md` 核心共识（5）、Phase 2 |
| etude 开发规范（施工前必读） | `docs/05-开发规范.md` |
| etude 安全红线（凭据不得进 trace/日志） | `docs/07-Agent沙箱凭据隔离与出口代理安全.md` S13 |
