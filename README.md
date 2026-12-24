# Tako-j · 企业员工 AI 工作搭子

本仓库有两层内容：

- **方案与原型**（`docs/`、`prototype/`）：总体方案、实施文档（112 个功能点）、24 页控制台原型、公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`。
- **第一版最小竖切代码**（`db/`、`server/`、`doc-service/`、`web/`）：只做 **最小 IAM + 在线文档**，用真实技术栈跑通「登录 → 我的项目 → 文档 → 写锁 → 多人实时协作」，文档支持**富文本与 Markdown 源码两种编辑模式**，可在页面里切换。

技术栈按方案 §13：Java 21 + Spring Boot 3 + sa-token、PostgreSQL 17、Node + Hocuspocus（Yjs）+ Tiptap、Vue 3 + TypeScript + Vite。部署不用容器（Docker 只用来起本机开发用的 PostgreSQL）。

## 目录

| 目录 | 内容 |
|---|---|
| `db/init.sql` | 最小表（租户 / 成员 / 项目 / 项目成员 / 文档 / 写锁 / 文档正文）+ 种子数据 |
| `server/` | Spring Boot 3 网站：登录、我的项目、项目文档、写锁、`POST /api/internal/doc-permissions` |
| `doc-service/` | 在线文档服务（Hocuspocus）：协作通道 WS、权限回调、正文落 PostgreSQL；`scripts/seed-docs.mjs` 写种子正文 |
| `web/` | Vue 3 前端：登录 / 我的项目 / 项目文档 / 文档协作页（Tiptap 富文本 + CodeMirror 6 Markdown 源码） |
| `docs/`、`prototype/`、`HANDOFF` | 方案、原型、发布脚本；与前四者互不影响 |

## 端口约定

| 服务 | 端口 | 说明 |
|---|---|---|
| PostgreSQL | `127.0.0.1:55432` | Docker 容器 `tako-pg`（避开本机已占用的 5433 等端口） |
| 网站（Spring Boot） | `127.0.0.1:8090` | 接口全部 `/api/**`，健康检查 `GET /api/health` |
| 文档服务（Hocuspocus） | `127.0.0.1:1235`（WS） | 健康检查单独一个端口 `1236`（`GET /health`） |
| 前端（Vite dev） | `127.0.0.1:5174` | `/api` 代理到 8090；浏览器直连文档服务 `ws://127.0.0.1:1235` |

## 启动

前置：Java 21、Maven 3.8+、Node 22+、Docker。

```bash
cd /Users/yuweikang/dev/ykcode/tako-j

# 1) PostgreSQL（已有容器可跳过 docker run，直接复用）
docker run -d --name tako-pg -p 127.0.0.1:55432:5432 \
  -e POSTGRES_USER=tako -e POSTGRES_PASSWORD=tako -e POSTGRES_DB=tako postgres:17-alpine

# 2) 建表 + 种子数据（脚本开头会 DROP 重建 7 张表）
docker exec -i tako-pg psql -U tako -d tako -v ON_ERROR_STOP=1 -q < db/init.sql

# 3) 网站（先打包再跑 jar）
cd server && mvn -B -q -DskipTests package && java -jar target/tako-server-0.1.0-SNAPSHOT.jar
# 另开终端 →

# 4) 文档服务（首次先 npm install）
cd doc-service && npm install
node scripts/seed-docs.mjs        # 给 5 份种子文档写入初始正文（已存在则跳过）
TAKO_DOC_PORT=1235 TAKO_DOC_HEALTH_PORT=1236 npx tsx src/server.ts
# 另开终端 →

# 5) 前端（首次先 npm install）
cd web && npm install && npm run dev
# 浏览器打开 http://127.0.0.1:5174
```

> 网站 `8090` 是纯接口服务（`/api/**`），本身没有页面：浏览器直接打开 `http://127.0.0.1:8090/` 会 302 跳到前端 `5174`；访问不存在的路径返回 `404` + `{"error":{"code":"40401","message":"接口不存在"}}`（不再误报 500）。

配置都在进程环境变量或 `server/src/main/resources/application.yml` 里，默认值即上表；两个服务间的开发凭据 `tako-internal-dev-7f3a9c2e`（请求头 `X-Service-Credential`）只用于本机，**上线前必须替换**。

## 演示账号（密码都是 `tako1234`）

登录页**已预填默认账号** `lin.zhiyuan` / `tako1234`，打开直接点「登 录」即可；要换人则点一下页面上对应的演示账号。

| 账号 | 姓名 | 企业 / 身份 | 在项目里的角色 |
|---|---|---|---|
| `lin.zhiyuan` | 林知远 | 星云智造 · 成员 | 官网改版 负责人（可编辑）、移动端改版 成员 |
| `su.wanqing` | 苏婉青 | 星云智造 · 成员 | 官网改版 成员（可编辑）、移动端改版 只读 |
| `han.sicheng` | 韩思成 | 星云智造 · 成员 | 官网改版 只读 |
| `chen.li` | 陈立 | 星云智造 · 主管理员 | 移动端改版 负责人 |
| `zhou.mingyuan` | 周明远 | 云帆科技 · 主管理员 | 品牌升级 负责人（另一企业，用来验证租户隔离） |

种子项目：`P-2001 官网改版`（3 份文档 DOC-3001 / 3002 / 3003）、`P-2002 移动端改版`、`P-2003 品牌升级`（E-1002）。

## 五分钟看效果：双标签页协作

1. 浏览器开**两个标签页**，都访问 `http://127.0.0.1:5174`（会话存在 `sessionStorage`，两个标签页可各登录各的）。
2. 标签页 A 登录 `lin.zhiyuan`（林知远），标签页 B 登录 `su.wanqing`（苏婉青）。
3. 两个标签页都进入「官网改版 → 官网改版需求清单（DOC-3001）」。
4. A 点右上「开始编辑」领写锁，正文变为可编辑；B 在 3 秒轮询内看到徽标变「成员编辑中」、提示「文档正被『林知远』编辑」，开始编辑按钮置灰。
5. A 打字，B 不刷新就能实时看到（Yjs / Hocuspocus 同步）；B 此时打字无效（连接是只读的）。
6. A 点「结束编辑」释放写锁 → B 的按钮恢复可点 → B 领锁继续改，A 实时看到。
7. 刷新任意标签页：正文（来自 PostgreSQL `doc_content`）和写锁（`doc_lock`）都还在。
8. 再用 `han.sicheng` 打开同一文档：能看、不能改（项目只读角色），连接时由 `/api/internal/doc-permissions` 判定。

### 富文本 ⇄ Markdown 源码（模式切换）

文档页右上角（协作通道那一栏的右侧）有「富文本 / Markdown 源码」切换，**只有持有写锁的人能切**；切换结果同步给所有在线的人（存进同一个 Yjs 文档的 `meta.mode`，刷新后保持）：

1. **富文本模式**：Tiptap 编辑器，正文在 `Y.XmlFragment('default')` 里，多人实时协作（原功能不变）。编辑器上方有一排工具栏：撤销 / 重做、正文 / H1 / H2 / H3、加粗 / 斜体 / 下划线 / 删除线 / 行内代码、引用 / 无序列表 / 有序列表 / 代码块 / 分隔线、链接（只接受 `http(s)://`、`mailto:`）/ 清除格式；按钮随光标所在位置高亮，未持锁时整排禁用。
2. **Markdown 源码模式**：左侧是 CodeMirror 6（`y-codemirror.next` 绑定同一个 Yjs 文档里的 `Y.Text('markdown')`），纯源码协同——多人同时改同一段不冲突；右侧是 `markdown-it` 实时预览（监听 Y.Text 变化即刷新）。
3. **切换时转换**：富文本 → Markdown 用 `turndown`（标题 / 列表 / 引用 / 代码块 / 粗体 / 斜体 / 删除线 / 链接 / 分隔线）；Markdown → 富文本用 `markdown-it` 渲染成 HTML 再由 ProseMirror 解析写回 `Y.XmlFragment`，所以切回富文本后仍是可编辑的富文本节点。
4. 写锁、只读角色、实时同步的规则在两种模式下完全一致（非持锁人的源码编辑器是只读的，模式切换按钮禁用）。
5. 预览安全：`markdown-it` 设 `html: false`，源码里的原始 HTML 会被转义显示；`javascript:` 链接不生成可点链接。
6. 存储仍是同一份 `doc_content.ydoc`（`bytea`）：`default`（富文本）+ `markdown`（源码）+ `meta`（模式）都存在这份 Yjs 状态里。

## 接口与数据

- 网站：`POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/me/profile`、`GET /api/me/projects`、`GET /api/me/projects/{projectId}`、`GET /api/tenants/{tenantId}/documents`、`GET /api/tenants/{tenantId}/documents/{documentId}`、`POST /api/tenants/{tenantId}/documents/{documentId}/locks`、`DELETE /api/tenants/{tenantId}/documents/{documentId}/locks`、`POST /api/internal/doc-permissions`（服务间）、`GET /api/health`。
- 错误体统一 `{ "error": { "code", "message", "details" } }`；未登录 `40101`，只读角色领锁 `40302`，写锁被占 `40901`。
- 文档权限：可读 = 项目成员（负责人 / 成员 / 只读）或本企业 owner / deputy；可写 = owner / deputy 或项目负责人 / 成员（`doc-permissions` 实时判定，无缓存）；与项目无关的成员连接文档服务会被拒。
- 正文持久化：Hocuspocus `@hocuspocus/extension-database` 把 Yjs 状态写进 `doc_content(document_id, ydoc bytea)`。

## 已验证

- 接口曲线（curl）：未登录 401、登录、我的项目统计、项目详情、文档详情、领锁 / 幂等 / 冲突 / 放锁、`doc-permissions` 三种角色。
- 协作核心（Node 客户端模拟，`yjs` + `@hocuspocus/provider`）：**PASS 9 / FAIL 0** —— 两个可写客户端并发插入合并一致、只读成员写入被挡、断线重连正文仍在、无 token 被拒、跨企业成员被拒。
- 浏览器端到端（headless Chrome 四标签页，脚本 `/tmp/tako-e2e.mjs`）：**PASS 28 / FAIL 0** —— 登录 → 我的项目 → 项目文档 → 文档页；写锁互斥、实时同步、只读拦截、写锁交接、刷新持久化、只读成员、错误密码、退出登录、无控制台报错。
- Markdown 模式端到端（headless Chrome 双标签页，脚本 `/tmp/tako-md-e2e.mjs`）：**PASS 20 / FAIL 0** —— 富文本转源码（标题/列表/引用）、markdown-it 预览、第二标签页自动跟随模式且只读、源码实时同步、只读拦截、原始 HTML 转义（不执行 onerror）、写锁交接后 B 改源码、切回富文本（新标题/列表成为富文本节点、A 自动跟随）、刷新持久化、无控制台报错。
- Markdown 源码并发（Node 双客户端，`/tmp/tako-collab-test/md-test.mjs`）：**PASS 5 / FAIL 0** —— 两个可写客户端在同一位置并发写 `Y.Text`，收敛一致且两段都在；只读成员重连读到完整源码。
- 富文本工具栏端到端（headless Chrome，脚本 `/tmp/tako-toolbar-e2e.mjs`）：**PASS 21 / FAIL 0** —— 18 个按钮显示与只读禁用、加粗/斜体/下划线/删除线、H2、无序列表、代码块、引用、分隔线、清除格式、链接合法/非法协议、撤销/重做、切 Markdown 隐藏且切回可用、无控制台报错。
- 前端 `npm run typecheck`（vue-tsc）与 `npm run build` 均通过（含 CodeMirror / y-codemirror.next / markdown-it / turndown）。

## 已知简化与边界（竖切一内，诚实记录）

- `doc_lock` 只约束网页端的领锁按钮；文档服务的只读由**项目角色**决定，不按写锁逐条拦 WS 写入（持有写锁的成员与普通可写成员在 WS 层权限相同）。演示里的互斥靠界面按钮 + 连接只读；第二版按块写入时再把写锁做到服务端强制。
- `updated_at` / `updated_by` 不随协作编辑更新（还是种子里的值）。
- `POST /api/auth/refresh` 未实现；sa-token 会话存在网站进程内存，**重启网站后需要重新登录**。
- `/api/me/projects` 对 owner / deputy 也开放（D6），只返回他参加的项目；控制台 24 页 CRUD、成员管理、网关与虚拟 Key、DSH 客户端与策略插件、Agent 写文档（D34 退二版）都不在这条竖切里。
- 没有做块级存储 / 导出 / 评论、没有 Redis / 多实例 / SSO / 知识库 / MCP。
- 双模式共存于同一 Yjs 文档的两个字段，切换模式时用源字段覆盖目标字段；只覆盖 StarterKit 用到的格式（下划线转成纯文本，图片 / 表格 / 任务列表等不支持）。模式由持锁人统一切换，不支持两个人一个看富文本一个改源码同时写（内容会以最后一次转换的字段为准）。

## 下一步（按已定顺序）

1. 竖切二：模型网关 + 虚拟 Key（A7–A10）。
2. 竖切三：DSH 桌面客户端 + 策略插件（A1、A6）。
3. 补控制台 24 页 CRUD。
