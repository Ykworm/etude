# 02 · 分域与 Virtual Server 示例

当企业接入的微服务从 5 个增长到几十上百个时，必须按「业务域 + 角色权限」把工具池切开。IBM ContextForge 原生提供 **Tags（标签）+ Virtual Server（虚拟 MCP 服务器）** 来实现分域隔离。

---

## 1. 统一标签规范（Tags）

所有工具在注册进 ContextForge 时强制携带三类标签，方便后续自动分组与策略匹配：

| 标签维度 | 示例值 | 用途 |
|---|---|---|
| `domain:<域>` | `domain:mall-product`、`domain:mall-inventory`、`domain:mall-order`、`domain:hr`、`domain:devops` | 按业务域聚合 Virtual Server |
| `risk:<级别>` | `risk:read`、`risk:write`、`risk:high`（资金/删除/外发） | 绑定「禁止 > 需确认 > 允许」审批策略 |
| `proto:<协议>` | `proto:rest`、`proto:grpc`、`proto:mcp` | 观测与故障排查，Agent 侧无感知 |

---

## 2. 按域拆分的 Virtual Server 示例

**核心原则**：绝对不把全局注册表暴露给 Agent，而是针对不同业务域与角色拼装独立的 Virtual Server。每个 Virtual Server 都有自己的 MCP Endpoint、独立的 RBAC 与限流配置。

### 2.1 `mall-readonly`（商城只读域 · 面向客服 / 普通员工）

- **暴露端点**：`http://gateway:4444/servers/mall-readonly/mcp`
- **包含工具（7 个）**：
  - `mall.v1.ProductService.ListProducts`（gRPC）
  - `mall.v1.ProductService.GetProduct`（gRPC）
  - `mall.v1.ProductService.ListCategories`（gRPC）
  - `mall.v1.InventoryService.ListInventory`（gRPC）
  - `mall.v1.InventoryService.GetSKUStock`（gRPC）
  - `mall_user_get`（REST）
  - `mall_order_search` / `mall_order_get`（REST）
- **效果**：`ReserveInventory`、`mall_order_pay` 等写接口**根本不会出现在该端点的 `tools/list` 中**，客服 Agent 即使遭遇 Prompt Injection 也无法触发下单或扣库存。

### 2.2 `mall-ops`（商城履约域 · 面向运营专员 / 履约 Agent）

- **暴露端点**：`http://gateway:4444/servers/mall-ops/mcp`
- **包含工具（11 个，混编 REST + gRPC + 聚合 BFF）**：
  - 只读查询类（复用上述只读工具，或由聚合工具替代部分细粒度读）
  - `order_get_fulfillment_context`（MCP BFF 聚合工具）
  - `mall.v1.InventoryService.ReserveInventory` / `ReleaseReservation` / `ConfirmReservation`（gRPC，`risk:write`）
  - `mall_order_create` / `mall_order_pay` / `mall_order_ship` / `mall_order_cancel`（REST，`risk:write` / `risk:high`）

### 2.3 其他企业域（未来扩展示例）

- `hr-assistant`（`/servers/hr-assistant/mcp`）：员工信息、请假余额、考勤打卡、审批单（约 10 个工具）
- `devops-oncall`（`/servers/devops-oncall/mcp`）：告警查询、日志检索、K8s Pod 状态、工单流转（约 15 个工具）

---

## 3. 与 Tako-j 专家/策略体系的联动

在 Tako-j 控制台里，**专家（Expert）/ 技能包** 与 Virtual Server 一一绑定，叠加企业策略插件（`禁止 > 需确认 > 允许`）：

| 角色 / 专家 | 挂载的 Virtual Server | 工具级策略示例 |
|---|---|---|
| 售前客服助手 | `mall-readonly` | 全部只读工具 `ALLOW`；写工具不在列表内（天然不可见） |
| 商城运营专家 | `mall-ops` | `order_get_fulfillment_context` / `List*` / `Get*` → `ALLOW`<br>`ReserveInventory` / `order_create` → `ALLOW`（受单次任务配额限制）<br>`mall_order_pay` / `mall_order_cancel` → `REQUIRE_APPROVAL`（参数哈希绑定审批） |
| 外部 Webhook 触发的自动化任务 | `mall-readonly`（降权子集） | 自动收紧 manifest，仅允许查询订单与库存，禁止任何写操作 |
