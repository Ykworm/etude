## 5.4 成员与组织

本节覆盖企业控制台「成员与组织」下的页面：A-02 成员、A-03 添加成员、A-04 成员详情、A-22 虚拟 Key、A-05 部门、A-06 管理员、A-07 登录与同步、A-21 企业设置。共 32 个功能点。

通用约定（不再逐块重复）：

- 鉴权一律 `Authorization: Bearer <accessToken>`；令牌由网站 IAM 模块签发与吊销。权限判定全部在网站服务端做（方案 §3.2）。
- 所有响应带 `X-Request-Id`，与日志、审计关联（CONVENTIONS §5）。
- 时间字段用 `YYYY-MM-DD HH:mm:ss`，日期用 `YYYY-MM-DD`（CONVENTIONS §6）；原型 `mock.js` 里 `lastLoginAt` 等只到分钟，实施时补齐秒。
- 成员实体字段名照抄 `prototype/data/mock.js` 的 `members` 结构（`id` / `name` / `account` / `email` / `phone` / `deptId` / `role` / `status` / `source` / `vkey` / `lastLoginAt` / `createdAt`）。其中虚拟 Key 对象在接口层统一叫 `virtualKey`（CONVENTIONS §6 定的名字），内部字段 `name` / `status` / `createdAt` / `expiresAt` / `rotatedAt` 与原型 `vkey` 一一对应；原型里的 `vkey` 只是页面内存字段名。
- 网关侧（Bifrost）凭据只存在服务端，IAM 用 `X-Bifrost-Setup-Token`（或受保护字段所需的管理员会话）调用；控制台不暴露 Bifrost 自带后台（方案 §9）。
- 成员虚拟 Key 在网关里的名字由 IAM 按「租户编号 + 成员编号」生成：`bf-{tenantId 去横线}-{memberId 去横线}`，例如 `bf-E1001-M1004`；Bifrost 里名字唯一，重试与对账靠这个名字对上记录（方案 §9）。


### 页面索引

| 页面 | 文件 |
|---|---|
| A-02 成员 | [A-02-成员.md](A-02-成员.md) |
| A-03 添加成员 | [A-03-添加成员.md](A-03-添加成员.md) |
| A-04 成员详情 | [A-04-成员详情.md](A-04-成员详情.md) |
| A-22 虚拟 Key | [A-22-虚拟Key.md](A-22-虚拟Key.md) |
| A-05 部门 | [A-05-部门.md](A-05-部门.md) |
| A-06 管理员 | [A-06-管理员.md](A-06-管理员.md) |
| A-07 登录与同步 | [A-07-登录与同步.md](A-07-登录与同步.md) |
| A-21 企业设置 | [A-21-企业设置.md](A-21-企业设置.md) |

#### 5.4 页面 ↔ 接口总表

| 页面 | 页面名 | 功能点数 | 接口清单（方法 路径） | 可用身份 |
|---|---|---|---|---|
| A-02 | 成员 | 6 | `GET /api/tenants/{tenantId}/members`、`POST /api/tenants/{tenantId}/members/{memberId}/deactivate`、`POST /api/tenants/{tenantId}/members/{memberId}/activate`、`POST /api/tenants/{tenantId}/members/{memberId}/rotate-key`、`POST /api/tenants/{tenantId}/members/{memberId}/department`、`GET /api/tenants/{tenantId}/members/{memberId}`、`GET /api/tenants/{tenantId}/members/{memberId}/projects` | owner、deputy |
| A-03 | 添加成员 | 2 | `POST /api/tenants/{tenantId}/members`、`POST /api/tenants/{tenantId}/members/import` | owner、deputy |
| A-04 | 成员详情 | 3 | `GET /api/tenants/{tenantId}/members/{memberId}`、`GET /api/tenants/{tenantId}/members/{memberId}/projects` | owner、deputy |
| A-22 | 虚拟 Key | 1 | `GET /api/tenants/{tenantId}/virtual-keys` | owner、deputy |
| A-05 | 部门 | 8 | `GET /api/tenants/{tenantId}/departments`、`POST /api/tenants/{tenantId}/departments`、`GET /api/tenants/{tenantId}/departments/{departmentId}`、`PATCH /api/tenants/{tenantId}/departments/{departmentId}`、`DELETE /api/tenants/{tenantId}/departments/{departmentId}`、`GET /api/tenants/{tenantId}/members?deptId=`、`GET /api/tenants/{tenantId}/departments/{departmentId}/quota`、`PATCH /api/tenants/{tenantId}/department-quotas/{quotaId}` | owner、deputy |
| A-06 | 管理员 | 3 | `GET /api/tenants/{tenantId}/admins`、`POST /api/tenants/{tenantId}/admins`、`DELETE /api/tenants/{tenantId}/admins/{memberId}` | owner、deputy（任命与撤销仅 owner） |
| A-07 | 登录与同步 | 7 | `GET /api/tenants/{tenantId}/login-methods`、`PATCH /api/tenants/{tenantId}/login-methods/{methodId}`、`GET /api/tenants/{tenantId}/sync-config`、`PATCH /api/tenants/{tenantId}/sync-config`、`GET /api/tenants/{tenantId}/sync-logs`、`POST /api/tenants/{tenantId}/sync-config/run` | owner、deputy |
| A-21 | 企业设置 | 2 | `GET /api/tenants/{tenantId}/settings`、`PATCH /api/tenants/{tenantId}/settings` | owner、deputy |
