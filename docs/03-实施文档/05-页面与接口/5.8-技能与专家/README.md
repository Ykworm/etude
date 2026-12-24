## 5.8 技能与专家

本节覆盖 A-10（技能与专家）。字段名沿用 mock.js 的 `skills` 与 `experts`（`name`、`description`、`delivery`、`updatedAt`）。

- **下发策略**：CONVENTIONS 第 6 节规定 `{ "mode": "all" \| "whitelist" \| "blacklist" \| "none", "departments": [], "members": [] }`，**黑名单优先**，与原型 A-10 一致。


### 页面索引

| 页面 | 文件 |
|---|---|
| 5.8.1 A-10 技能与专家 | [A-10-技能与专家.md](A-10-技能与专家.md) |

#### 5.8.1 小节 · 页面 ↔ 接口总表

| 页面 | 页面名 | 功能点数 | 接口清单（方法 路径） | 可用身份 |
|---|---|---|---|---|
| A-10 | 技能与专家 | 5 | `GET /api/tenants/{tenantId}/skills`、`GET /api/tenants/{tenantId}/skills/{skillId}`、`PATCH /api/tenants/{tenantId}/skills/{skillId}`、`GET /api/tenants/{tenantId}/experts`、`GET /api/tenants/{tenantId}/experts/{expertId}`、`PATCH /api/tenants/{tenantId}/experts/{expertId}` | owner、deputy |

---

> 上面的「5.7 小节」与「5.8.1 小节」两张表已覆盖本节全部 6 个页面，负责人合并进总表时直接取那两张，避免重复行。
