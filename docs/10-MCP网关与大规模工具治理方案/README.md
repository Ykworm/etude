# MCP 网关与大规模工具治理方案（IBM ContextForge）

> 定位：面向 Tako-j 后续版本（v2 云端执行与企业内网/第三方 MCP 接入），给出基于 **IBM ContextForge（Apache-2.0）** 的微服务接入、Virtual Server 分域治理，以及千级 API 场景下的四层收敛与调度方案。所有示例均以仓库内 `mock-mall/`（3 HTTP REST + 2 gRPC）为具体参照。

## 1. 为什么需要 MCP 网关与四层治理

1. **协议异构**：企业内部既有 HTTP REST（OpenAPI），也有强类型 gRPC（Protobuf），还有第三方原生 MCP Server；不能要求每个业务微服务重写一套 MCP Server。
2. **凭据与权限边界**：Agent 运行在沙箱内，**不能持有**下游真实 Token、Cookie 或内部服务直连密钥（详见 [07-Agent沙箱凭据隔离与出口代理安全.md](../07-Agent沙箱凭据隔离与出口代理安全.md)）；鉴权、凭据注入、高风险拦截与审计必须收口到网关。
3. **上下文爆炸与决策退化**：若将上百上千个 API 直接放进 `tools/list`，光 Tool Schema 就会吃掉数十万 token，且模型在候选工具超过 ~30 个后选错工具与编造参数的概率显著上升。

## 2. 总体架构

```text
[Tako-j Agent / 专家 / 子 Agent]
        │  MCP (Streamable HTTP / SSE) + 运行身份 / Run Grant
        ▼
┌────────────────────────────────────────────────────────────────────┐
│                    IBM ContextForge (MCP Gateway)                  │
│  1. 北向入口：Virtual Server 分域端点 (/servers/{domain}/mcp)     │
│     或大规模场景下的 3 个 Meta-Tools (search / describe / invoke)  │
│  2. 治理插件：RBAC 权限校验、策略拦截 (禁止>需确认>允许)、脱敏、   │
│     凭据槽位注入、OpenTelemetry 审计                               │
│  3. 协议翻译：REST(OpenAPI) -> MCP / gRPC(Reflection) -> MCP       │
└───────┬──────────────────────────┬────────────────────────┬────────┘
        │                          │                        │
        ▼                          ▼                        ▼
 [HTTP REST 微服务]         [gRPC 微服务]            [MCP BFF / 原生 MCP]
  mock-mall:                 mock-mall:              复合业务工具层
  - IAM (18101)              - Product (18103)       - order_get_fulfillment_context
  - User (18102)             - Inventory (18104)     第三方 / RAG MCP Server
  - Order (18105)
```

## 3. 文档清单

| 文档 | 内容 | 核心示例 |
|---|---|---|
| [01-微服务接入示例.md](./01-微服务接入示例.md) | REST、gRPC 与原生 MCP 如何接入 ContextForge | `mock-mall` gRPC Reflection 注册、`tools/call` 到 Protobuf/HTTP 转换、凭据注入、错误码映射 |
| [02-分域与VirtualServer示例.md](./02-分域与VirtualServer示例.md) | 服务增多后如何打标、按域拆分 Virtual Server 与绑定权限 | `mall-readonly` / `mall-ops` 虚拟端点、专家角色绑定、风险分级策略 |
| [03-大规模API收敛与调度示例.md](./03-大规模API收敛与调度示例.md) | 上千个 API 场景下的四层收敛漏斗与端到端调用 Trace | BFF 聚合工具 `order_get_fulfillment_context`、Meta-Tools 三步懒加载、Skill SOP 与子 Agent 路由 |

## 4. 与 `mock-mall/` 的实验演进路线

1. **阶段 1（协议打通与分域实验）**：启动 `./mock-mall/start.sh`（IAM/User/Order 为 HTTP，Product/Inventory 为 gRPC 并开启 Reflection），在 ContextForge 中注册 5 个服务并拆分为 `mall-readonly` 与 `mall-ops` 两个 Virtual Server。
2. **阶段 2（聚合与流程编排实验）**：实现轻量 MCP BFF 工具 `order_get_fulfillment_context`，配合 Skill SOP 跑通「查商品 → 查履约上下文 → 预占库存 → 下单 → 支付 → 确认库存 / 失败释放」。
3. **阶段 3（千级工具压测与渐进式发现）**：灌入模拟的上千个多域接口定义，验证「RBAC 前置过滤 + `tool_search` / `tool_describe` / `tool_invoke`」在 token 消耗与工具选择准确率上的收益。
