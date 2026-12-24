### A-22 虚拟 Key

> **页面** `A-22` 虚拟 Key · 原型 `prototype/admin/a-22-virtual-keys.html` · 守卫身份 owner、deputy · 功能点 1 个 · 涉及网关接口：列出虚拟 Key 并读取 `value`

原型原先只有成员页和成员详情里的虚拟 Key 状态、Key 名，没有可复制的明文。本页补上这一块。

#### FEAT-A-22-01 成员虚拟 Key 列表与复制

| 项 | 内容 |
|---|---|
| 页面 | A-22 虚拟 Key → 表格（成员、账号、部门、Key 名、状态、虚拟 Key、复制） |
| 权限 | owner、deputy（member 无权限） |
| 接口 | `GET /api/tenants/{tenantId}/virtual-keys` |
| 请求 | 查询参数：`page`（integer，选填，默认 1）；`pageSize`（integer，选填，默认 20）；`q`（string，选填）同时匹配姓名、账号、Key 名。无请求体 |
| 响应 | 200，列表信封：<br>`{ "items": [ { "memberId": "M-1004", "memberName": "林知远", "account": "lin.zhiyuan", "deptId": "D-1001", "deptName": "研发部", "name": "bf-E1001-M1004", "status": "已开通", "value": "sk-bf-…", "createdAt": "2026-09-05", "expiresAt": "2027-03-05", "rotatedAt": null } ], "page": { "page": 1, "pageSize": 20, "total": 6 } }` |
| 错误 | `40101` 未登录或令牌失效；`40301` 身份不足；`40402` 不属于本企业；`40001` 查询参数不合法；`50201`；`50301` |
| 校验 | 只返回本企业成员；已开通的 Key 才返回 `value`，停用中或已停用返回 `value: null`；明文从网关现读，网站不落库、不写日志 |
| 失败与补偿 | 读取前先把本企业正常成员里还没落到网关的虚拟 Key 补齐，并回写本地 `gateway_id`。网关不可用返回 `50301` |
| 验收 | 管理员能看到每个已开通成员的 Key，并能复制 |

