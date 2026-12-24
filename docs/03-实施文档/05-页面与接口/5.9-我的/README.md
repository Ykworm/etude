## 5.9 「我的」

本节覆盖「我的」三页：M-01 我的项目、M-03 我的用量、M-04 个人中心。共 9 个功能点。

通用约定（不再逐块重复）：

- 路径前缀 `/api/me`，取当前登录者自己的数据，身份从登录令牌判定，不接受 `memberId` 之类的入参（CONVENTIONS §4）。
- 守卫身份是 member——这三页是普通成员的页面，owner、deputy 打开返回 `40301`；平台不可见。与原型的权限守卫一致。
- 可见范围由网站判定：客户端只负责显示（方案 §3.1、§3.2）。
- 用量口径与管理员「用量」页一致：以网关用量日志为准（方案 §9、A8）。
- 所有响应带 `X-Request-Id`。


### 页面索引

| 页面 | 文件 |
|---|---|
| M-01 我的项目 | [M-01-我的项目.md](M-01-我的项目.md) |
| M-03 我的用量 | [M-03-我的用量.md](M-03-我的用量.md) |
| M-04 个人中心 | [M-04-个人中心.md](M-04-个人中心.md) |

#### 5.9 页面 ↔ 接口总表

| 页面 | 页面名 | 功能点数 | 接口清单（方法 路径） | 可用身份 |
|---|---|---|---|---|
| M-01 | 我的项目 | 2 | `GET /api/me/projects`、`GET /api/me/projects/{projectId}` | member |
| M-03 | 我的用量 | 1 | `GET /api/me/usage` | member |
| M-04 | 个人中心 | 6 | `GET /api/me/profile`、`PATCH /api/me/profile`、`GET /api/me/login-methods`、`POST /api/me/login-methods/{methodId}/bind` | member |
