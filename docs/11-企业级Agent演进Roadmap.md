# Etude 企业级 Agent 演进 Roadmap 与调研备忘

| 项目 | 内容 |
|---|---|
| 状态 | 草案（框架与技术调研基线） |
| 日期 | 2026-12-24 |
| 关联文档 | `docs/06-未来规划.md`、`docs/07-Agent沙箱凭据隔离与出口代理安全.md`、`docs/10-MCP网关与大规模工具治理方案/`、`docs/10-架构与设计评审/` |
| 参考 | Anthropic 公开 Personal Agent 实现框架（Inbox / Timers / Memory / Permissions / Outbox）；DeepSeek Super Agent 思路 |

---

## 一、演进 Roadmap

按 **“打穿业务闭环 → 补齐安全与可观测底线 → 做深多 Agent 协同”** 三阶段推进；纯生产交付与工程规模化成本（HA、多活、Helm/CI、运维自动化）交由未来工程团队承接，当前阶段只负责**架构验证、核心边界定义与可运行样板**。

| 阶段 | 目标 | 核心交付物（调研与原型范围） | 验收标准 |
|---|---|---|---|
| **Phase 1：业务闭环（Super Agent + Always-on 骨架）** | 让 Agent 从“问答工具”变成“能跨会话持续干企业活的专家团队” | 1. 服务端 Always-on 最小骨架（`Inbox` / `Timer` / `Memory` / `Deferred Tool Call` / `Outbox`）<br>2. 后台「专家与子 Agent 定义台」<br>3. 基于 `mock-mall/` 跑通电商多专家 + 子 Agent 调度 Demo<br>4. MCP 网关身份透传（OBO）与按角色动态下发工具 | 定时巡检 + 电商售后/库存多专家调度 + 审批挂起与恢复全链路跑通 |
| **Phase 2：安全与可观测底线** | 建立企业 CISO 可接受的架构防线与全链路排查能力 | 1. 凭据隔离 + 出口代理注入样板（对齐 `docs/07`）<br>2. 网关层基础 Guardrail（敏感词/密钥拦截、密级路由示范）<br>3. 客户端短效 Token 轮换与离职实时吊销（Web / DSH / WS）<br>4. 接入**火山引擎 APM**（OTLP 上报 LLM / Tool / SubAgent 全链路 Trace） | 敏感信息可拦截、真密钥不入沙箱、火山引擎 APM 可查看单次 Run 的完整调用瀑布树 |
| **Phase 3：多 Agent 文档协同与 ROI** | 打造产品核心差异化壁垒 | 1. 多 Agent 作为 Hocuspocus 协作客户端接入 `Y.Doc`<br>2. 人类 + 多个电商专家同时实时编辑同一份在线文档（带光标感知与修订块）<br>3. 基于火山引擎 APM + 网关日志输出部门/专家级用量与成功率统计 | 浏览器同屏看到人与多 Agent 并发写文档不冲突，过程可追溯 |
| **Phase 4：企业级工程交付（交由未来团队）** | 生产高可用与客户私有化交付 | Redis/PG 替换单机内存状态、定时对账补偿任务、Flyway 迁移、Docker Compose / Helm 私有化部署包、桌面端静默分发与灰度升级 | 当前阶段仅保留存储与扩展接口边界，不提前承担交付成本 |

> 进展（2026-12-24）：Phase 2 第 4 项「火山引擎 APM」已完成 **server / doc-service / web 透传** 接入（`docs/14-火山引擎APM接入.md`）：OTLP/gRPC + `X-ByteAPM-AppKey`、Key 缺失 noop、入口/出站 span、Bifrost `traceparent` 注入、doc-service 权限回调同 trace、web 只透传 context、dev 探针。Agent Worker 的 `invoke_agent` / `chat` / `execute_tool` 埋点与 MCP Gateway 接入待 Phase 1 / 网关侧继续；控制台数据待真实 AppKey 抽验。

---

## 二、核心议题简要记录

（1）**HITL 与断点续跑（Always-on / Durable Agent）**：本质是服务端的 Durable Agent 调度——靠 `Session 持久化 + Event Inbox + Deferred Tool Call` 实现。遇到审批/确认时挂起调用、发卡片、释放进程；用户回复作为新事件回流 Inbox，唤醒同一 Session 续跑，而非常驻进程死等。

（2）**内部系统接入与 MCP 治理边界**：框架层必须解决两件事——**用户身份透传（OBO）**和**按角色/专家动态下发工具集**；至于具体业务接口哪些只读、哪些需要写审批，不在框架调研期写死，只预留工具元数据声明位（如 `approvalRequired`），交由后续业务接入时按系统要求配置。

（3）**安全防线（从 0 到架构样板）**：当前几乎为 0，优先级高。先做架构级示范：沙箱凭据隔离与出口代理注入、网关层基础敏感信息检测/密级路由 Hook、收敛 A-22 明文虚拟 Key 暴露并跑通离职多端实时踢出。

（4）**专家与子 Agent 资产（电商模拟场景）**：利用现有 `mock-mall/`（IAM / 用户 / 商品 gRPC / 库存 gRPC / 订单 HTTP）在控制台做「专家与子 Agent 定义台」，配置 Prompt、Skills、MCP 工具范围与子 Agent 委派关系，模拟电商总控 + 售后订单专家 + 商品库存巡检专家的协同。

（5）**Trace 可观测性（火山引擎 APM）**：直接接入**火山引擎 APM**，不自研底层 Trace 存储。采用标准 OpenTelemetry（OTLP）协议：
- **Span 层级**：`Session` → `Run`（含触发源）→ `LLM / Tool / SubAgent / Memory / Approval` 子 Span；
- **链路透传**：统一透传 `traceparent` 与业务标签（`tenant_id`、`member_id`、`expert_id`、`run_id`），贯穿 Web、DSH/Agent Worker、Bifrost 网关与 MCP Gateway，统一上报至火山引擎 APM 查看瀑布流、耗时、报错与 Token 统计。

（6）**企业工程交付成本划分**：HA 无状态化（Redis）、定时对账补偿、Helm 私有化打包、多活与运维体系不作为当前个人调研阶段负担，交由未来工程团队落地；当前代码保持清晰接口分层，避免写死单机耦合。

（7）**业务闭环演进方向（Super Agent + Always-on）**：外层采用 Anthropic Personal Agent 五原语（Inbox / Timers / Memory / Permissions / Outbox）承接长期记忆与事件唤醒，内层结合 DeepSeek Super Agent 思路（强规划、多子 Agent 委派、工具编排）完成复杂任务执行。

（8）**安全与生产底线节奏**：紧跟 Phase 1 业务闭环之后落地，确保对外演示和后续企业试点时安全底座站得住。

（9）**多 Agent 编辑协作文档**：作为后期核心差异化亮点，复用现有 `doc-service/`（Hocuspocus + Yjs）。不再用粗暴的 HTTP 写锁覆盖，而是让多个专家 Agent 作为协作客户端直接接入 `Y.Doc`，与人类员工实时并发编辑同一份文档并展示各自光标与来源标识。
