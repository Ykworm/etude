# Mock Mall · 商城模拟服务

为后续版本的 MCP / 工具网关测试准备的一组本地 mock 商城服务，用 Go 标准库实现，不引入第三方依赖。

| 服务 | 默认端口 | 数据文件 | 职责 |
|---|---|---|---|
| IAM | `127.0.0.1:18101` | `data/iam.json` | 账号登录、令牌校验、角色与权限判定 |
| User | `127.0.0.1:18102` | `data/users.json` | 用户资料与收货地址查询 |
| Product | `127.0.0.1:18103` | `data/products.json` | 商品列表、搜索、详情与分类 |
| Inventory | `127.0.0.1:18104` | `data/inventory.json` | 仓库库存查询、预约、释放、确认 |
| Order | `127.0.0.1:18105` | `data/orders.json` | 订单查询、创建与状态流转 |

端口都绑定在本机回环地址，避开仓库现有端口（PostgreSQL 55432、网站 8090、文档服务 1235/1236、前端 5174）。

## 目录结构

```
mock-mall/
├── go.mod
├── cmd/
│   ├── mall/         # 一次启动全部 5 个服务
│   ├── iam/          # 单独启动 IAM
│   ├── user/         # 单独启动用户服务
│   ├── product/      # 单独启动商品服务
│   ├── inventory/    # 单独启动库存服务
│   └── order/        # 单独启动订单服务
├── internal/
│   ├── httpx/        # Result 返回体、分页、请求 ID、日志、panic 恢复
│   ├── server/       # HTTP 服务启动与优雅关闭
│   ├── ports/        # 端口与数据目录约定
│   ├── clock/        # Asia/Shanghai 时间格式
│   ├── jsonfile/     # JSON 文件加载
│   └── iam/ user/ product/ inventory/ order/
└── data/             # 所有 mock 数据（JSON）
```

## 快速开始

前置：Go 1.22+（本机验证用 Go 1.27）。

### 一键后台启动（推荐给测试程序调用）

```bash
cd mock-mall

./start.sh              # 编译 + 后台启动，等 5 个服务 /health 全部就绪后返回 0
./stop.sh               # 优雅停止

# 自定义端口 / 数据目录
./start.sh -base-port 18200 -data ./data
```

- `start.sh` 成功时退出码为 0，失败为非 0（会打印日志尾部）；PID 写入 `.run/mock-mall.pid`，日志写入 `.run/mock-mall.log`。
- 重复执行 `start.sh` 时，若服务已在运行且健康，直接返回 0，不会重复启动。
- 测试脚本里可以直接这样用：

```bash
mock-mall/start.sh || exit 1
# ... 调用 http://127.0.0.1:18101 ~ 18105
mock-mall/stop.sh
```

### 前台运行

```bash
cd mock-mall

# 一次启动全部服务（Ctrl+C 统一退出）
go run ./cmd/mall

# 也可以单独启动某个服务
go run ./cmd/iam
go run ./cmd/user
go run ./cmd/product
go run ./cmd/inventory
go run ./cmd/order

# 换端口 / 换数据目录
go run ./cmd/mall -base-port 18200 -data ./data
go run ./cmd/product -addr 127.0.0.1:19103
```

数据目录查找顺序：`-data` 参数 → 环境变量 `MALL_DATA_DIR` → 当前目录 `./data` → 当前目录 `./mock-mall/data`。

## 通用约定

- 所有接口返回统一包装：成功 `{"code":"0","message":"ok","data":...}`；失败 `data` 为 `null`，`code` 为业务错误码，HTTP 状态码同步对应。
- 每个响应带 `X-Request-Id` 响应头。
- 列表接口 `data` 为 `{"items":[...],"page":{"page":1,"pageSize":20,"total":137}}`；空列表返回 `[]`，不返回 404。`page` 默认 1，`pageSize` 默认 20、最大 100。
- 时间格式 `YYYY-MM-DD HH:mm:ss`，时区 `Asia/Shanghai`。
- 服务启动时从 JSON 读取数据。写操作（订单创建 / 状态流转、库存预约 / 释放 / 确认）只修改进程内存，**重启后恢复为 JSON 中的初始数据**；改 JSON 后重启服务生效。
- 密码明文写在 `data/iam.json` 中，仅用于本地 mock。

错误码：

| code | HTTP | 含义 |
|---|---|---|
| `0` | 200 | 成功 |
| `40001` | 400 | 参数或请求体不合法 |
| `40101` | 401 | 未登录、令牌失效或用户名密码错误 |
| `40301` | 403 | 账号已停用 |
| `40401` | 404 | 资源不存在 / 接口不存在 |
| `40901` | 409 | 状态冲突（库存不足、订单状态不允许、预约单状态不允许） |
| `50000` | 500 | 服务内部错误 |

所有服务都提供 `GET /health`。

## 接口清单

### IAM（18101）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/login` | 登录，body `{"username","password"}`，返回 `token`、`expiresIn`、账号、角色与权限 |
| POST | `/api/auth/logout` | 注销当前令牌（`Authorization: Bearer <token>`） |
| GET | `/api/auth/me` | 当前令牌对应的账号、角色、权限 |
| GET | `/api/auth/introspect` | 校验令牌；支持 `Authorization: Bearer` 或 `?token=`，无效时返回 `{"active":false}` |
| GET | `/api/iam/accounts` | 账号列表；过滤 `q`、`status`、`role`、`tenantId`，分页 |
| GET | `/api/iam/accounts/{accountId}` | 账号详情（支持 accountId 或 username），含权限列表 |
| GET | `/api/iam/accounts/{accountId}/permissions` | 账号的角色与展开后的权限 |
| GET | `/api/iam/check` | 权限判定；参数 `accountId`、`permission`，返回 `allowed`、`matchedBy` |
| GET | `/api/iam/roles` | 角色列表，分页 |
| GET | `/api/iam/permissions` | 权限定义列表，分页 |
| GET | `/api/iam/tenants` | 租户列表，分页 |

令牌为进程内会话令牌，默认有效期 2 小时；角色权限含 `*` 时视为拥有全部权限。

### User（18102）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/users` | 用户列表；过滤 `q`（userId/username/姓名/手机/邮箱/部门）、`department`、`status`、`memberLevel`，分页 |
| GET | `/api/users/{userId}` | 用户详情（支持 userId 或 username），含收货地址 |
| GET | `/api/users/{userId}/addresses` | 用户收货地址列表，分页 |

### Product（18103）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/products` | 商品列表；过滤 `q`（名称/SKU/品牌/描述/标签）、`category`、`status`，分页 |
| GET | `/api/products/{productId}` | 商品详情（支持 productId 或 SKU） |
| GET | `/api/categories` | 分类及商品数量，分页 |

### Inventory（18104）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/inventory` | 库存列表；过滤 `sku`、`productId`、`warehouseId`、`lowStock=true`（可用 ≤ 安全库存）、`inStock=true`（可用 > 0），分页 |
| GET | `/api/inventory/{sku}` | 按 SKU 汇总各仓库存（`totalAvailable`、`totalReserved`、`warehouses`） |
| POST | `/api/inventory/reserve` | 预占库存，body `{"sku","quantity","warehouseId"?}`；不传仓库时自动选第一个可用量足够的仓 |
| POST | `/api/inventory/release` | 释放预约，body `{"reservationId"}`，库存回到 `available` |
| POST | `/api/inventory/confirm` | 确认预约（扣减 `reserved`，不返还 `available`），body `{"reservationId"}` |

预约单状态：`RESERVED` → `RELEASED` 或 `CONFIRMED`；已结束的预约单再次操作返回 `40901`。

### Order（18105）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/orders` | 订单列表；过滤 `userId`、`status`、`sku`，分页；按创建时间倒序 |
| GET | `/api/orders/{orderId}` | 订单详情 |
| POST | `/api/orders` | 创建订单，body `{"userId","items":[{"sku","productId"?,"name"?,"quantity","unitPrice"}],"remark"?}`；服务端计算 `subtotal` / `totalAmount`，初始状态 `PENDING_PAYMENT` |
| POST | `/api/orders/{orderId}/pay` | `PENDING_PAYMENT` → `PAID` |
| POST | `/api/orders/{orderId}/ship` | `PAID` → `SHIPPED` |
| POST | `/api/orders/{orderId}/complete` | `SHIPPED` → `COMPLETED` |
| POST | `/api/orders/{orderId}/cancel` | `PENDING_PAYMENT` → `CANCELLED` |

订单创建只校验字段与金额，不跨服务校验用户、商品或库存；需要多服务协作时由调用方（后续 MCP 工具 / Agent）按顺序调用各服务。

## 演示数据

- 用户：`U-1001` ~ `U-1008`，其中 `U-1007` 为 `DISABLED`；`zhang.wei` 有 2 个收货地址。
- 商品：`P-1001` ~ `P-1012` / `SKU-1001` ~ `SKU-1012`，`P-1012` 为 `OFF_SALE`；`P-1001` 对应 SKU 在深圳仓缺货，`P-1002` 北京仓低库存，`P-1005` 北京仓低库存。
- 订单：7 笔，覆盖 `PENDING_PAYMENT`、`PAID`、`SHIPPED`、`COMPLETED`、`CANCELLED`；`U-1001` 有 3 笔。
- IAM 账号：

| 账号 | 密码 | 角色 | 说明 |
|---|---|---|---|
| `zhang.wei` | `mall1234` | `customer` | 普通客户，`A-1001` / `U-1001` |
| `li.na` | `mall1234` | `customer` | 普通客户 |
| `wang.qiang` | `mall1234` | `customer` | 普通客户 |
| `liu.yang` | `mall1234` | `operator` | 商城运营，可写商品 / 库存 |
| `chen.jing` | `mall1234` | `customer` | 普通客户 |
| `zhao.lei` | `mall1234` | `operator` | 商城运营 |
| `admin` | `admin1234` | `admin` | 拥有 `*` 全部权限 |
| `sun.yue` | `mall1234` | `customer` | `DISABLED`，登录返回 40301 |

## 联调示例

```bash
# 1) IAM 登录拿令牌
TOKEN=$(curl -s -X POST http://127.0.0.1:18101/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"zhang.wei","password":"mall1234"}' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["token"])')

# 2) 校验令牌与权限
curl -s http://127.0.0.1:18101/api/auth/introspect -H "Authorization: Bearer $TOKEN"
curl -s 'http://127.0.0.1:18101/api/iam/check?accountId=A-1001&permission=product:write'

# 3) 查商品、查用户、查库存
curl -s 'http://127.0.0.1:18103/api/products?q=耳机'
curl -s 'http://127.0.0.1:18102/api/users?q=张伟'
curl -s 'http://127.0.0.1:18104/api/inventory?lowStock=true'

# 4) 预占库存 -> 下单 -> 支付
curl -s -X POST http://127.0.0.1:18104/api/inventory/reserve \
  -H 'Content-Type: application/json' -d '{"sku":"SKU-1003","quantity":2}'
curl -s -X POST http://127.0.0.1:18105/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"userId":"U-1001","items":[{"sku":"SKU-1003","productId":"P-1003","name":"极光机械键盘 K8","quantity":2,"unitPrice":359}]}'
curl -s -X POST http://127.0.0.1:18105/api/orders/ORD-20261224-0001/pay
```

## 后续接 MCP 的建议映射

当前只提供 REST 上游。后续版本接 MCP / 工具网关时，可以按服务拆 MCP Server 或在一个 MCP Server 里按前缀暴露工具：

| 服务 | 建议工具名 | 对应接口 |
|---|---|---|
| IAM | `iam_login` / `iam_introspect` / `iam_check_permission` / `iam_list_accounts` | `/api/auth/*`、`/api/iam/*` |
| User | `user_search` / `user_get` / `user_list_addresses` | `/api/users*` |
| Product | `product_search` / `product_get` / `product_list_categories` | `/api/products*`、`/api/categories` |
| Inventory | `inventory_check` / `inventory_list` / `inventory_reserve` / `inventory_release` / `inventory_confirm` | `/api/inventory*` |
| Order | `order_search` / `order_get` / `order_create` / `order_pay` / `order_ship` / `order_complete` / `order_cancel` | `/api/orders*` |

测试凭据隔离、权限拦截和审计时，可直接利用 IAM 的登录 / 令牌校验 / 权限判定接口，以及 `customer` / `operator` / `admin` 三种角色和 `DISABLED` 账号。

## 测试

```bash
cd mock-mall
go test ./...
```
