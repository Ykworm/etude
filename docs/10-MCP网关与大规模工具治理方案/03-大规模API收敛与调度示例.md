# 03 · 大规模 API 收敛与调度示例（千级工具场景）

当企业后端有 1000+ 微服务接口时，不能把所有 API 直接塞进模型上下文：
- 1 个工具定义（名称 + 描述 + JSON Schema）约 250~400 token，1000 个工具会直接消耗 **25 万~40 万 token**；
- 候选工具超过 ~30 个后，模型注意力严重稀释，工具选错率与参数编造率显著升高。

解决方案是**四层漏斗收敛**：`1000+ 原始接口` →（第 1 层：BFF 聚合）`~200 业务工具` →（第 2 层：Virtual Server 分域）`15~30/域` →（第 3 层：Meta-Tools 渐进式发现）`3 个元工具 + 按需加载 3~5 个 Schema` →（第 4 层：Skill SOP 与子 Agent 路由）。

---

## 第 1 层：BFF 业务聚合示例（`order_get_fulfillment_context`）

不把底层细粒度接口 1:1 暴露给 Agent，而是把高频连调的「查订单 + 查用户 + 查地址 + 查各仓库存」收拢成 1 个语义清晰的复合工具，部署在轻量 **MCP BFF Server** 中并注册到 ContextForge。

### 1.1 MCP 工具定义

```json
{
  "name": "order_get_fulfillment_context",
  "description": "根据订单号一次获取订单详情、下单用户状态、默认收货地址及各商品当前各仓库存情况，用于发货前核验或异常排查。",
  "inputSchema": {
    "type": "object",
    "properties": {
      "orderId": {
        "type": "string",
        "description": "订单编号，例如 ORD-20261201-0001"
      }
    },
    "required": ["orderId"]
  }
}
```

### 1.2 内部编排逻辑（多协议并发）

```text
order_get_fulfillment_context(orderId="ORD-20261201-0001")
  │
  ├─ 1. [HTTP REST] GET 127.0.0.1:18105/api/orders/ORD-20261201-0001
  │     提取 userId="U-1001"、items=[{sku:"SKU-1004", quantity:1}]
  │
  ├─ 2. 并发请求下游：
  │     ├─ [HTTP REST] GET 127.0.0.1:18102/api/users/U-1001
  │     └─ [gRPC]      127.0.0.1:18104 mall.v1.InventoryService/GetSKUStock(sku="SKU-1004")
  │
  └─ 3. 裁剪无关字段 + 预计算履约检查结论 (canFulfill / blockers)
```

### 1.3 返回给 Agent 的裁剪后结果

```json
{
  "order": {
    "orderId": "ORD-20261201-0001",
    "status": "PENDING_PAYMENT",
    "totalAmount": 199.0,
    "remark": "工作日白天配送"
  },
  "customer": {
    "userId": "U-1001",
    "name": "张伟",
    "memberLevel": "VIP2",
    "status": "ACTIVE",
    "defaultAddress": {
      "addressId": "ADDR-1001-1",
      "receiver": "张伟",
      "phone": "13800001001",
      "fullAddress": "上海市浦东新区张江路 88 号 3 号楼 501"
    }
  },
  "itemsWithStock": [
    {
      "sku": "SKU-1004",
      "name": "云端智能音箱 mini",
      "requiredQty": 1,
      "totalAvailable": 360,
      "sufficient": true,
      "suggestedWarehouse": {
        "warehouseId": "WH-SH",
        "warehouseName": "上海仓",
        "available": 200
      }
    }
  ],
  "fulfillmentChecks": {
    "canFulfill": false,
    "blockers": ["订单状态为 PENDING_PAYMENT，尚未支付"]
  }
}
```

**收益**：把原本 3~4 轮 LLM 往返压缩为 **1 次调用**，并消除模型跨接口拼接 ID 出错与 token 浪费。

---

## 第 2 层：Virtual Server 静态分域（常规场景直接止步于此）

对于 80% 的垂类任务（客服、运营、财务），通过 [02-分域与VirtualServer示例.md](./02-分域与VirtualServer示例.md) 的 Virtual Server 切分后，单个 Agent 看到的工具数已经降到 **10~25 个**，可直接走标准 `tools/list` + `tools/call`，无需引入额外检索延迟。

---

## 第 3 层：Meta-Tools 渐进式发现（跨多域 / 千级工具通用 Agent）

当通用型 Agent 需要横跨 10+ 业务域、面对 500~2000 个工具时，`tools/list` **不再返回全量业务工具**，而是固定只暴露 **3 个元工具（约 500 token）**：

### 3.1 三个元工具定义

1. **`tool_search`**：按自然语言意图 + 可选 `domain` 检索（底层：`pgvector` 向量检索 + BM25 混合召回 + **当前用户 RBAC 前置过滤**），只返回 Top-K 工具摘要（**不含完整 Schema**）。
2. **`tool_describe`**：按工具名列表懒加载完整 `inputSchema` 与参数说明。
3. **`tool_invoke`**：实际执行调用（经网关策略、审批绑定、凭据注入与审计）。

### 3.2 完整交互 Trace 示例

**用户提问**：「帮我查一下张伟的订单 `ORD-20261201-0001` 能不能发上海仓，如果还没付款顺便看一下上海仓 `SKU-1004` 还有多少货。」

#### 第 1 步：检索候选工具（`tool_search`）

```json
// Agent 调用
{
  "name": "tool_search",
  "arguments": {
    "query": "查询订单详情 用户地址 库存",
    "domain": "mall-ops",
    "top_k": 5
  }
}

// 网关返回（已按当前用户 RBAC 过滤，无权工具不出现在结果里）
{
  "candidates": [
    {
      "name": "order_get_fulfillment_context",
      "domain": "mall-ops",
      "summary": "一次获取订单详情、用户状态、默认收货地址及各商品各仓库存"
    },
    {
      "name": "mall.v1.InventoryService.GetSKUStock",
      "domain": "mall-inventory",
      "summary": "按 SKU 汇总各仓可用与预占库存"
    },
    {
      "name": "mall_order_get",
      "domain": "mall-order",
      "summary": "按订单号查询订单基础详情"
    }
  ]
}
```

#### 第 2 步：按需加载 Schema（`tool_describe`）

Agent 发现 `order_get_fulfillment_context` 最匹配，只拉取这 1 个工具的完整 Schema：

```json
// Agent 调用
{
  "name": "tool_describe",
  "arguments": { "tool_names": ["order_get_fulfillment_context"] }
}

// 网关返回完整 inputSchema（仅 ~120 token，而不是 1000 个工具的 30 万 token）
{
  "tools": [
    {
      "name": "order_get_fulfillment_context",
      "risk": "read",
      "inputSchema": {
        "type": "object",
        "properties": { "orderId": { "type": "string" } },
        "required": ["orderId"]
      }
    }
  ]
}
```

#### 第 3 步：受控执行（`tool_invoke`）

```json
// Agent 调用
{
  "name": "tool_invoke",
  "arguments": {
    "tool_name": "order_get_fulfillment_context",
    "arguments": { "orderId": "ORD-20261201-0001" }
  }
}
```

网关校验权限、策略与参数后，返回裁剪后的履约上下文，Agent 直接回答用户：订单 `ORD-20261201-0001` 目前为 `PENDING_PAYMENT` 暂不能发货；上海仓 `SKU-1004` 当前可用库存为 200 件，充足。

---

## 第 4 层：Skill SOP 编排与域级 Sub-Agent 路由

上千个 API 下，光「找得到工具」还不够，跨服务顺序调用（尤其是失败回滚）需要确定性引导：

### 4.1 Skill SOP 示例（固化跨服务流程）

针对 `mock-mall` 高频履约流程，下发一条简短 Skill，Agent 命中该任务时直接按 SOP 顺序调工具，无需盲目探索：

```markdown
## 技能：商城标准下单与库存预占（mall-checkout-sop）
1. 先调用 `mall.v1.ProductService.GetProduct` 确认商品为 `ON_SALE` 且获取单价 `price`。
2. 调用 `mall.v1.InventoryService.ReserveInventory` 预占库存，记录返回的 `reservation_id`。
3. 调用 `mall_order_create` 创建订单；**若创建订单失败，必须立即调用 `ReleaseReservation(reservation_id)` 释放库存**。
4. 创建成功后，向用户展示订单号并提示确认支付（`mall_order_pay` 需人工审批确认）。
5. 支付成功后，调用 `mall.v1.InventoryService.ConfirmReservation(reservation_id)` 正式扣减库存。
```

### 4.2 域级 Sub-Agent 路由（超级入口场景）

若公司只有一个全能对话入口，主 Agent（Router）不直接挂载业务工具，而是只挂载少数几个**域级 Sub-Agent**：
- **主 Agent** 只负责拆解意图并派发：`"去查订单并核对员工报销资格"` → 拆成 2 个子任务分别发给 **商城子 Agent**（挂载 `mall-ops` Virtual Server）与 **财务子 Agent**（挂载 `finance` Virtual Server）。
- 每个 Sub-Agent 内部始终只面对 10~25 个工具，既避免单上下文工具过载，又实现跨部门权限隔离。
