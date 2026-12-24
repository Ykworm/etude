# Mock Mall · 商城模拟服务

为后续版本的 MCP / 工具网关测试准备的一组本地 mock 商城服务（混合 **HTTP REST + gRPC**），用于同时验证 MCP Gateway 封装 REST API 与 gRPC API 的能力。

| 服务 | 协议 | 默认端口 | 数据文件 | 职责 |
|---|---|---|---|---|
| IAM | HTTP REST | `127.0.0.1:18101` | `data/iam.json` | 账号登录、令牌校验、角色与权限判定 |
| User | HTTP REST | `127.0.0.1:18102` | `data/users.json` | 用户资料与收货地址查询 |
| Product | **gRPC** | `127.0.0.1:18103` | `data/products.json` | 商品列表、搜索、详情与分类（`mall.v1.ProductService`） |
| Inventory | **gRPC** | `127.0.0.1:18104` | `data/inventory.json` | 仓库库存查询、预约、释放、确认（`mall.v1.InventoryService`） |
| Order | HTTP REST | `127.0.0.1:18105` | `data/orders.json` | 订单查询、创建与状态流转 |

- 端口都绑定在本机回环地址，避开仓库现有端口（PostgreSQL 55432、网站 8090、文档服务 1235/1236、前端 5174）。
- Product 与 Inventory 两个 gRPC 服务均已开启 **gRPC Server Reflection**（v1 / v1alpha）和标准 **gRPC Health Checking**（`grpc.health.v1.Health`），可直接被支持反射自动发现的 MCP Gateway（如 IBM ContextForge）或 `grpcurl` 接入；同时仓库提供 `.proto` 源码与编译好的 FileDescriptorSet（`proto/mall.pb`）。

## 目录结构

```
mock-mall/
├── go.mod
├── proto/
│   ├── mall/v1/      # common.proto / product.proto / inventory.proto
│   └── mall.pb       # FileDescriptorSet（含 source info，供不支持反射的工具使用）
├── gen/mall/v1/      # protoc 生成的 Go protobuf 与 gRPC 代码
├── cmd/
│   ├── mall/         # 一次启动全部 5 个服务（含 -healthcheck 检查模式）
│   ├── iam/          # 单独启动 IAM（HTTP）
│   ├── user/         # 单独启动用户服务（HTTP）
│   ├── product/      # 单独启动商品服务（gRPC）
│   ├── inventory/    # 单独启动库存服务（gRPC）
│   └── order/        # 单独启动订单服务（HTTP）
├── internal/
│   ├── httpx/        # HTTP Result 返回体、分页、请求 ID、日志、panic 恢复
│   ├── grpcx/        # gRPC 日志/panic 拦截器、Health、Reflection、分页
│   ├── server/       # HTTP / gRPC 统一启动与优雅关闭
│   ├── ports/        # 端口与数据目录约定
│   ├── clock/        # Asia/Shanghai 时间格式
│   ├── jsonfile/     # JSON 文件加载
│   └── iam/ user/ product/ inventory/ order/
└── data/             # 所有 mock 数据（JSON）
```

## 快速开始

前置：Go 1.24+（本机验证用 Go 1.27）。仅在修改 `.proto` 后重新生成代码时需要 `protoc`、`protoc-gen-go`、`protoc-gen-go-grpc`。

### 一键后台启动（推荐给测试程序调用）

```bash
cd mock-mall

./start.sh              # 编译 + 后台启动，等 5 个服务（3 HTTP + 2 gRPC）健康检查全部就绪后返回 0
./stop.sh               # 优雅停止

# 自定义端口 / 数据目录
./start.sh -base-port 18200 -data ./data
```

- `start.sh` 成功时退出码为 0，失败为非 0（会打印日志尾部）；PID 写入 `.run/mock-mall.pid`，日志写入 `.run/mock-mall.log`。
- 重复执行 `start.sh` 时，若服务已在运行且健康，直接返回 0，不会重复启动。
- 测试脚本里可以直接这样用：

```bash
mock-mall/start.sh || exit 1
# ... HTTP: 18101/18102/18105, gRPC: 18103/18104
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

- **HTTP REST 服务**（IAM / User / Order）：
  - 统一包装：成功 `{"code":"0","message":"ok","data":...}`；失败 `data` 为 `null`，`code` 为业务错误码，HTTP 状态码同步对应。
  - 每个响应带 `X-Request-Id` 响应头，提供 `GET /health`。
  - 列表接口 `data` 为 `{"items":[...],"page":{"page":1,"pageSize":20,"total":137}}`；空列表返回 `[]`，不返回 404。
- **gRPC 服务**（Product / Inventory）：
  - 使用 Proto3 定义（`package mall.v1;`），非 TLS 明文（insecure），便于本地网关测试。
  - 每个响应头 metadata 带 `x-request-id`；内置标准健康检查 `grpc.health.v1.Health/Check` 与 Server Reflection。
  - 列表 RPC 均接受 `page`（默认 1）、`page_size`（默认 20、最大 100），返回 `items` 与 `page`（`PageInfo`）。
  - 错误码遵循标准 gRPC Status：`InvalidArgument`（参数错误）、`NotFound`（商品/SKU/预约单不存在）、`FailedPrecondition`（库存不足、预约单状态冲突）、`Internal`（服务内部错误）。
- **公共数据规则**：
  - 时间格式 `YYYY-MM-DD HH:mm:ss`，时区 `Asia/Shanghai`。
  - 服务启动时从 JSON 读取数据。写操作（订单创建 / 状态流转、库存预约 / 释放 / 确认）只修改进程内存，**重启后恢复为 JSON 中的初始数据**；改 JSON 后重启服务生效。
  - 密码明文写在 `data/iam.json` 中，仅用于本地 mock。

HTTP 业务错误码：

| code | HTTP | 含义 |
|---|---|---|
| `0` | 200 | 成功 |
| `40001` | 400 | 参数或请求体不合法 |
| `40101` | 401 | 未登录、令牌失效或用户名密码错误 |
| `40301` | 403 | 账号已停用 |
| `40401` | 404 | 资源不存在 / 接口不存在 |
| `40901` | 409 | 状态冲突（订单状态不允许） |
| `50000` | 500 | 服务内部错误 |

## 接口清单

### IAM（HTTP · `18101`）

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

### User（HTTP · `18102`）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/users` | 用户列表；过滤 `q`（userId/username/姓名/手机/邮箱/部门）、`department`、`status`、`memberLevel`，分页 |
| GET | `/api/users/{userId}` | 用户详情（支持 userId 或 username），含收货地址 |
| GET | `/api/users/{userId}/addresses` | 用户收货地址列表，分页 |

### Product（gRPC · `18103` · `mall.v1.ProductService`）

Proto 定义：`proto/mall/v1/product.proto`

| RPC 方法 | 请求 | 响应 | 说明 |
|---|---|---|---|
| `ListProducts` | `ListProductsRequest` (`query`, `category`, `status`, `page`, `page_size`) | `ListProductsResponse` | 商品列表检索与分页 |
| `GetProduct` | `GetProductRequest` (`product_id`) | `Product` | 商品详情（支持 `product_id` 或 `sku`）；不存在返回 `NotFound` |
| `ListCategories` | `ListCategoriesRequest` (`page`, `page_size`) | `ListCategoriesResponse` | 分类及商品数量，分页 |

### Inventory（gRPC · `18104` · `mall.v1.InventoryService`）

Proto 定义：`proto/mall/v1/inventory.proto`

| RPC 方法 | 请求 | 响应 | 说明 |
|---|---|---|---|
| `ListInventory` | `ListInventoryRequest` (`sku`, `product_id`, `warehouse_id`, `low_stock`, `in_stock`, `page`, `page_size`) | `ListInventoryResponse` | 库存明细列表与分页 |
| `GetSKUStock` | `GetSKUStockRequest` (`sku`) | `SKUStock` | 按 SKU 汇总各仓库存（`total_available`、`total_reserved`、`warehouses`） |
| `ReserveInventory` | `ReserveInventoryRequest` (`sku`, `quantity`, `warehouse_id`?) | `ReservationView` | 预占库存；不传 `warehouse_id` 时自动选第一个可用量足够的仓；不足返回 `FailedPrecondition` |
| `ReleaseReservation` | `ReleaseReservationRequest` (`reservation_id`) | `ReservationView` | 释放预约，库存回到 `available` |
| `ConfirmReservation` | `ConfirmReservationRequest` (`reservation_id`) | `ReservationView` | 确认预约（扣减 `reserved`，不返还 `available`） |

预约单状态：`RESERVED` → `RELEASED` 或 `CONFIRMED`；已结束的预约单再次操作返回 `FailedPrecondition`。

### Order（HTTP · `18105`）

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
# 1) IAM 登录拿令牌（HTTP）
TOKEN=$(curl -s -X POST http://127.0.0.1:18101/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"zhang.wei","password":"mall1234"}' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["token"])')

# 2) 校验令牌与权限、查用户（HTTP）
curl -s http://127.0.0.1:18101/api/auth/introspect -H "Authorization: Bearer $TOKEN"
curl -s 'http://127.0.0.1:18101/api/iam/check?accountId=A-1001&permission=product:write'
curl -s 'http://127.0.0.1:18102/api/users?q=张伟'

# 3) 通过反射发现并调用 Product / Inventory（gRPC，示例用 grpcurl）
grpcurl -plaintext 127.0.0.1:18103 list
grpcurl -plaintext -d '{"query":"耳机"}' 127.0.0.1:18103 mall.v1.ProductService/ListProducts
grpcurl -plaintext -d '{"low_stock":true}' 127.0.0.1:18104 mall.v1.InventoryService/ListInventory

# 4) 跨协议联调：gRPC 预占库存 -> HTTP 下单 -> HTTP 支付 -> gRPC 确认库存
grpcurl -plaintext -d '{"sku":"SKU-1003","quantity":2}' \
  127.0.0.1:18104 mall.v1.InventoryService/ReserveInventory
curl -s -X POST http://127.0.0.1:18105/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"userId":"U-1001","items":[{"sku":"SKU-1003","productId":"P-1003","name":"极光机械键盘 K8","quantity":2,"unitPrice":359}]}'
curl -s -X POST http://127.0.0.1:18105/api/orders/ORD-20261224-0001/pay
grpcurl -plaintext -d '{"reservation_id":"RSV-20261224-0001"}' \
  127.0.0.1:18104 mall.v1.InventoryService/ConfirmReservation
```

## 重新生成 Protobuf 代码

修改 `proto/mall/v1/*.proto` 后，在 `mock-mall/` 目录执行：

```bash
protoc -I proto \
  --go_out=gen --go_opt=paths=source_relative \
  --go-grpc_out=gen --go-grpc_opt=paths=source_relative \
  --include_imports --include_source_info \
  --descriptor_set_out=proto/mall.pb \
  proto/mall/v1/common.proto proto/mall/v1/product.proto proto/mall/v1/inventory.proto
```

## 后续接 MCP Gateway 的建议映射

| 服务 | 协议 | 建议工具名 | 对应接口 / RPC |
|---|---|---|---|
| IAM | HTTP REST | `iam_login` / `iam_introspect` / `iam_check_permission` / `iam_list_accounts` | `/api/auth/*`、`/api/iam/*` |
| User | HTTP REST | `user_search` / `user_get` / `user_list_addresses` | `/api/users*` |
| Product | gRPC | `product_list` / `product_get` / `product_list_categories` | `mall.v1.ProductService/*`（反射自动发现） |
| Inventory | gRPC | `inventory_list` / `inventory_get_sku` / `inventory_reserve` / `inventory_release` / `inventory_confirm` | `mall.v1.InventoryService/*`（反射自动发现） |
| Order | HTTP REST | `order_search` / `order_get` / `order_create` / `order_pay` / `order_ship` / `order_complete` / `order_cancel` | `/api/orders*` |

测试凭据隔离、权限拦截、多协议转换和审计时，可结合 IAM 的登录 / 令牌校验 / 权限判定接口、`customer` / `operator` / `admin` 角色、`DISABLED` 账号，以及 Product / Inventory 的 gRPC 读与写操作。

## 测试

```bash
cd mock-mall
go test ./...
```
