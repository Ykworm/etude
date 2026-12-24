## 5.7 项目与文档

本节覆盖 A-13、A-14、A-15 三页。字段名沿用 `prototype/data/mock.js` 里 `projects` / `documents` 的既有字段（`leadId`、`memberIds`、`readonlyIds`、`docType`、`updatedBy`、`updatedAt`、`lockedBy`、`agentBlocks`），错误码只用 CONVENTIONS 第 5 节的固定表。

四条贯穿本节的硬规则：

1. **任务状态机**：`启动中 → 运行中 → 完成 / 失败`。第一版只有本机任务，任务表由客户端上报驱动：**任何情况都不自动重试**，由员工重新发起。客户端进程消失导致状态卡在「运行中」的，由对账与补偿任务按「长时间无新事件」兜底记为失败（见 §10）。
2. **对话数据只在员工电脑本地**：第一版网站不存任务行、不存会话事件（`session_event`）、也没有任务相关接口（裁定 D28）。
3. **编辑权与写锁**：编辑权按角色判定——企业 owner / deputy，或项目负责人 / 成员可写，只读角色只读；**可写成员可多人同时编辑同一份文档**，冲突由 Yjs 合并，网页端不领放写锁（D35）。写锁表 `doc_lock` 与 `POST`/`DELETE /api/tenants/{tenantId}/documents/{documentId}/locks` 保留给第二版 Agent 写块与旧调用；`holderType` 的 `agent` 只是第二版预留的枚举值（D34）。
4. **图片**：文档图片内嵌在网站数据库（`file_object` 表，`bytea`），不另起文件服务；上传要登录且对文档可写，只收 PNG / JPEG / GIF / WebP（≤ 5MB，按文件头魔数判定，不收 SVG）；读图 `GET /api/files/{fileId}` 不校验登录，靠不可枚举的随机 ID（`F-` + 32 位十六进制）访问。


### 页面索引

| 页面 | 文件 |
|---|---|
| 5.7.1 A-13 项目 | [A-13-项目.md](A-13-项目.md) |
| 5.7.2 A-14 项目详情 | [A-14-项目详情.md](A-14-项目详情.md) |
| 5.7.3 A-15 文档 | [A-15-文档.md](A-15-文档.md) |

#### 5.7 小节 · 页面 ↔ 接口总表

| 页面 | 页面名 | 功能点数 | 接口清单（方法 路径） | 可用身份 |
|---|---|---|---|---|
| A-13 | 项目 | 4 | `GET /api/tenants/{tenantId}/projects`、`POST /api/tenants/{tenantId}/projects`、`PATCH /api/tenants/{tenantId}/projects/{projectId}`、`DELETE /api/tenants/{tenantId}/projects/{projectId}` | owner、deputy |
| A-14 | 项目详情 | 4 | `GET /api/tenants/{tenantId}/projects/{projectId}`、`GET /api/tenants/{tenantId}/projects/{projectId}/members`、`PATCH /api/tenants/{tenantId}/projects/{projectId}/members`、`GET /api/tenants/{tenantId}/documents` | owner、deputy |
| A-15 | 文档 | 12 | `GET /api/tenants/{tenantId}/documents`、`GET /api/tenants/{tenantId}/documents/{documentId}`、`POST /api/tenants/{tenantId}/documents/{documentId}/images`、`GET /api/files/{fileId}`、`GET /api/tenants/{tenantId}/documents/{documentId}/blocks`、`GET /api/tenants/{tenantId}/documents/{documentId}/export`、`POST /api/tenants/{tenantId}/documents/{documentId}/locks`、`DELETE /api/tenants/{tenantId}/documents/{documentId}/locks`、`POST /api/internal/doc-permissions`（在线文档服务回调，见 FEAT-A-15-8） | owner、deputy（文档页对项目成员开放，只读成员只读） |
