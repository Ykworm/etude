# Tako-j · 企业员工 AI 工作搭子

本仓库有两层内容：

- **方案与原型**（`docs/`、`prototype/`）：总体方案、实施文档（121 个功能点）、25 页控制台原型、公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`。
- **第一版代码**（`db/`、`server/`、`doc-service/`、`web/`）：已跑通登录、我的项目、在线文档协作，以及企业控制台里的成员与组织、模型供应商密钥、企业 / 部门月度额度。文档支持**富文本与 Markdown 源码两种编辑模式**，可在页面里切换；富文本里可以**上传图片**（内嵌在网站里的图片存储，不另起文件服务）。进度见 `docs/08-实施进度.md`。

技术栈按方案第 13 节：Java 21 + Spring Boot 3 + MyBatis-Plus + sa-token、PostgreSQL 17、Node + Hocuspocus（Yjs）+ Tiptap、Vue 3 + TypeScript + Vite。部署不用容器（Docker 只用来起本机开发用的 PostgreSQL）。

## 目录

| 目录 | 内容 |
|---|---|
| `db/init.sql` | 最小表（租户 / 成员 / 项目 / 项目成员 / 文档 / 写锁 / 文档正文 / 图片对象 / 供应商密钥归属）+ 种子数据 |
| `server/` | Spring Boot 3 网站：登录、我的项目、项目文档、写锁、文档图片、成员与组织、供应商密钥、企业 / 部门额度、`POST /api/internal/doc-permissions` |
| `doc-service/` | 在线文档服务（Hocuspocus）：协作通道 WS、权限回调、正文落 PostgreSQL；`scripts/seed-docs.mjs` 写种子正文 |
| `web/` | Vue 3 前端：登录 / 我的项目 / 文档协作页，以及企业控制台（成员、虚拟 Key、部门、管理员、登录与同步、模型、企业设置） |
| `docs/`、`prototype/`、`HANDOFF` | 方案、原型、发布脚本；与前四者互不影响 |
| `docs/05-开发规范.md` | 网站分层、MyBatis-Plus、统一返回体、文件接口包装；`AGENTS.md` 引用这份规范 |
| `docs/06-未来规划.md` | v2 及以后的阶段规划草案（云端执行打地基、持续运行 Agent、成熟与规模化） |
| `docs/07-Agent沙箱凭据隔离与出口代理安全.md` | 云端沙箱与 Always-on Agent 的凭据隔离、出口代理注入模型：威胁模型、攻击链、防线与验收清单（讨论稿） |
| `mock-mall/` | Go 商城 mock 服务（IAM / 用户 / 订单为 HTTP REST，商品 / 库存为 gRPC 并开启 Server Reflection），数据直接读 `mock-mall/data/*.json`；为后续 MCP Gateway 测试准备，见 `mock-mall/README.md` |

## 端口约定

| 服务 | 端口 | 说明 |
|---|---|---|
| PostgreSQL | `127.0.0.1:55432` | Docker 容器 `tako-pg`（避开本机已占用的 5433 等端口） |
| 网站（Spring Boot） | `127.0.0.1:8090` | 接口全部 `/api/**`，健康检查 `GET /api/health` |
| 文档服务（Hocuspocus） | `127.0.0.1:1235`（WS） | 健康检查单独一个端口 `1236`（`GET /health`） |
| 前端（Vite dev） | `127.0.0.1:5174` | `/api` 代理到 8090；浏览器直连文档服务 `ws://127.0.0.1:1235` |
| 商城 mock 服务（`mock-mall/`） | `127.0.0.1:18101`–`18105` | IAM(HTTP) / 用户(HTTP) / 商品(gRPC) / 库存(gRPC) / 订单(HTTP)，不依赖数据库；`./mock-mall/start.sh` 后台一键启动、`./mock-mall/stop.sh` 停止（或 `cd mock-mall && go run ./cmd/mall` 前台运行），详见 `mock-mall/README.md` |

## 启动

前置：Java 21、Maven 3.8+、Node 22+、Docker。

```bash
cd /Users/yuweikang/dev/ykcode/tako-j

# 1) PostgreSQL（已有容器可跳过 docker run，直接复用）
docker run -d --name tako-pg -p 127.0.0.1:55432:5432 \
  -e POSTGRES_USER=tako -e POSTGRES_PASSWORD=tako -e POSTGRES_DB=tako postgres:17-alpine

# 2) 建表 + 种子数据（脚本开头会 DROP 重建；已有库不要跑 init.sql）
docker exec -i tako-pg psql -U tako -d tako -v ON_ERROR_STOP=1 -q < db/init.sql
# 已有库若还没有供应商密钥表：
# docker exec -i tako-pg psql -U tako -d tako -v ON_ERROR_STOP=1 -q < db/migrations/2026-12-provider-keys.sql

# 3) 网站（先打包再跑 jar）。供应商目录见 server/src/main/resources/provider-catalog.json，启动时同步到网关
# 本地开发凭据放仓库根目录 .env（0600，不入库）：cp .env.example .env 后填 TAKO_GATEWAY_SETUP_TOKEN
# （值是 Bifrost 启动环境里的 BIFROST_SETUP_TOKEN）；application.yml 会自动读取 .env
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

> 网站 `8090` 是纯接口服务（`/api/**`），本身没有页面：浏览器直接打开 `http://127.0.0.1:8090/` 会 302 跳到前端 `5174`；访问不存在的路径返回 `404` + `{"code":"40401","message":"接口不存在","data":null}`（不再误报 500）。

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
4. 两个标签页打开文档即可直接编辑（**可写成员之间不互斥**，没有「开始编辑 / 结束编辑」按钮，徽标是「可编辑」）：A、B 同时打字，两边的输入实时合并、互相看到（Yjs / Hocuspocus 同步）。
5. 任一人用工具栏加粗、插图片，另一人实时看到；侧栏「在线 N 人」跟着显示当前在线成员。
6. 任一人把右上角切到「Markdown 源码」：两边一起切过去，源码也是协同编辑的（都能改）；任一人切回「富文本」，两边一起回来、内容仍是富文本。
7. 刷新任意标签页：正文仍在（PostgreSQL `doc_content`），图片仍在（`file_object`）；刷新后可继续编辑。
8. 再用 `han.sicheng` 打开同一文档：能看、不能改（项目只读角色），连接时由 `/api/internal/doc-permissions` 判定。
9. 点工具栏「图片」选一张本地图片，或直接在正文里粘贴截图 / 图片（⌘/Ctrl+V，PNG / JPEG / GIF / WebP，≤ 5MB）：上传后插进正文，另一标签页不刷新就能看到；切到 Markdown 模式它变成 `![文件名](/api/files/F-…)`。

### 富文本 ⇄ Markdown 源码（模式切换）

文档页右上角（协作通道那一栏的右侧）有「富文本 / Markdown 源码」切换，**可写成员都能切**（只读角色按钮禁用）；整篇文档同一时刻只有一个模式，切换结果同步给所有在线的人（存进同一个 Yjs 文档的 `meta.mode`，刷新后保持）：

1. **富文本模式**：Tiptap 编辑器，正文在 `Y.XmlFragment('default')` 里，多人实时协作（原功能不变）。编辑器上方有一排工具栏：撤销 / 重做、正文 / H1 / H2 / H3、加粗 / 斜体 / 下划线 / 删除线 / 行内代码、引用 / 无序列表 / 有序列表 / 代码块 / 分隔线、链接（只接受 `http(s)://`、`mailto:`）/ 图片 / 清除格式；按钮随光标所在位置高亮，只读角色整排禁用。
2. **Markdown 源码模式**：左侧是 CodeMirror 6（`y-codemirror.next` 绑定同一个 Yjs 文档里的 `Y.Text('markdown')`），纯源码协同——多人同时改同一段不冲突；右侧是 `markdown-it` 实时预览（监听 Y.Text 变化即刷新）。
3. **切换时转换**：富文本 → Markdown 用 `turndown`（标题 / 列表 / 引用 / 代码块 / 粗体 / 斜体 / 删除线 / 链接 / 分隔线）；Markdown → 富文本用 `markdown-it` 渲染成 HTML 再由 ProseMirror 解析写回 `Y.XmlFragment`，所以切回富文本后仍是可编辑的富文本节点。
4. 可写成员在两种模式下都能编辑、也能切模式；只读角色的源码编辑器与模式切换按钮是禁用的；实时同步规则两边一致。
5. 预览安全：`markdown-it` 设 `html: false`，源码里的原始 HTML 会被转义显示；`javascript:` 链接不生成可点链接。
6. 布局：文档页用宽容器（`max-width: min(1760px, 96vw)`，侧栏 280px），大屏上编辑器面板占用更多宽度；富文本编辑区最小高度 `max(480px, 62vh)`，Markdown 源码 / 预览高度 `clamp(520px, 66vh, 920px)`。**Markdown 模式的源码与预览之间有一条可左右拖动的分隔线**（20%–80%，双击恢复等宽；比例存 `localStorage` 的 `tako_md_split`）。
7. 存储仍是同一份 `doc_content.ydoc`（`bytea`）：`default`（富文本）+ `markdown`（源码）+ `meta`（模式）都存在这份 Yjs 状态里。

### 图片（内嵌在网站里的图片存储）

不另起文件服务进程、不引额外依赖：图片二进制直接存进 PostgreSQL 的 `file_object` 表（`bytea`），上传 / 读取两个接口都在现有 Spring Boot 网站里。

1. 插入方式（项目可写成员可用；只读角色禁用）：① 富文本工具栏点「图片」选本地图片；② **直接粘贴**剪贴板里的截图 / 图片（⌘/Ctrl+V）——富文本里粘成图片节点（多张依次插），Markdown 源码里在光标处插入 `![文件名](/api/files/F-…)`。剪贴板里不是图片（普通文字 / HTML）仍走原来的粘贴。
2. 上传走 `POST /api/tenants/{tenantId}/documents/{documentId}/images`（multipart，字段名 `file`）→ 返回统一包装，业务数据是 `{ id, url: "/api/files/F-…", name, mime, size }` → 插到光标处（`alt` 是原文件名）；只收 PNG / JPEG / GIF / WebP（≤ 5MB）。
3. 图片是富文本节点（`@tiptap/extension-image`），跟着 Yjs 文档同步：别的标签页不刷新就能看到；刷新页面后仍在（正文在 `doc_content`，图片在 `file_object`，按 `doc_content → document → file_object` 级联）。正文里保存的地址仍是 `/api/files/F-…`。
4. 切到 Markdown 模式：图片变成 `![文件名](/api/files/F-…)`；预览时前端再去读图接口还原显示。切回富文本后仍是图片节点（`markdown-it` 渲染 → ProseMirror 解析，schema 里有 `image` 节点）。
5. 读图 `GET /api/files/{fileId}`：**不校验登录**，靠 `F-` + 32 位随机十六进制 ID 不可枚举。接口返回 JSON 包装，图片内容放在 `data.contentBase64`，不直接输出二进制。前端拿到后再转成 blob URL 显示。只存位图图片（按文件头魔数判定，不信客户端 Content-Type），**不接受 SVG**（可夹带脚本）。
6. 上传校验：必须登录 + 对该文档可写（同正文：项目负责人 / 成员或企业 owner / deputy；只读 `40302`）；空文件 `40004`（400）；超过 5MB `40002`（413，Spring multipart 上限 6MB 兜底）；非 PNG/JPEG/GIF/WebP `40003`（415）。

## 接口与数据

- 网站：`POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/me/profile`、`GET /api/me/projects`、`GET /api/me/projects/{projectId}`、`GET /api/tenants/{tenantId}/documents`、`GET /api/tenants/{tenantId}/documents/{documentId}`、`POST /api/tenants/{tenantId}/documents/{documentId}/locks`、`DELETE /api/tenants/{tenantId}/documents/{documentId}/locks`（写锁接口保留给第二版 Agent 写入 / 旧调用，**网页端已不再用**）、`POST /api/tenants/{tenantId}/documents/{documentId}/images`（multipart 上传图片）、`GET /api/files/{fileId}`（读图，不校验登录）、`POST /api/internal/doc-permissions`（服务间）、`GET /api/health`。控制台成员与组织、供应商密钥、企业 / 部门额度的接口见 `docs/08-实施进度.md` 和对应页面规格。
- 返回体统一 `{ "code", "message", "data" }`：成功时 `code` 为 `"0"`，业务数据在 `data`；失败时 `code` 为业务错误码，HTTP 状态码仍按错误码表返回。未登录 `40101`，只读角色上传图片 / 调用写锁 `40302`，写锁被占 `40901`，图片超 5MB `40002`（413）、格式不支持 `40003`（415）、空文件 `40004`（400）。
- 网站按阿里巴巴 Java 开发手册分层：`controller` / `service` / `mapper` / `entity`（DO）/ `dto` / `vo`；持久化用 MyBatis-Plus，不再手写 `JdbcTemplate`。
- 编辑权：网页端编辑权 = 文档详情的 `canWrite`（企业 owner / deputy 或项目负责人 / 成员）——**可写成员可多人同时编辑**；只读角色只读。文档服务连接只读由 `/api/internal/doc-permissions` 的 `canWrite` 判定（与前端一致）；写锁表 `doc_lock` 与锁接口保留但网页端不再领放。
- 图片存储：`file_object(id, tenant_id, document_id, name, mime, size_bytes, content bytea, created_by, created_at)`，`id` 是 `F-` + 32 位随机十六进制；读图接口 `GET /api/files/{fileId}` 在 `WebConfig` 里放行（不走 sa-token 登录校验），返回 JSON 而不是二进制。
- 文档权限：可读 = 项目成员（负责人 / 成员 / 只读）或本企业 owner / deputy；可写 = owner / deputy 或项目负责人 / 成员（`doc-permissions` 实时判定，无缓存）；与项目无关的成员连接文档服务会被拒。
- 正文持久化：Hocuspocus `@hocuspocus/extension-database` 把 Yjs 状态写进 `doc_content(document_id, ydoc bytea)`。

## 已验证

- 接口曲线（curl）：未登录 401、登录、我的项目统计、项目详情、文档详情、领锁 / 幂等 / 冲突 / 放锁、`doc-permissions` 三种角色。
- 协作核心（Node 客户端模拟，`yjs` + `@hocuspocus/provider`）：**PASS 9 / FAIL 0** —— 两个可写客户端并发插入合并一致、只读成员写入被挡、断线重连正文仍在、无 token 被拒、跨企业成员被拒。
- 浏览器端到端（headless Chrome 四标签页，脚本 `/tmp/tako-e2e.mjs`）：**PASS 28 / FAIL 0** —— 登录 → 我的项目 → 项目文档 → 文档页；写锁互斥、实时同步、只读拦截、写锁交接、刷新持久化、只读成员、错误密码、退出登录、无控制台报错。
- Markdown 模式端到端（headless Chrome 双标签页，脚本 `/tmp/tako-md-e2e.mjs`）：**PASS 20 / FAIL 0** —— 富文本转源码（标题/列表/引用）、markdown-it 预览、第二标签页自动跟随模式且只读、源码实时同步、只读拦截、原始 HTML 转义（不执行 onerror）、写锁交接后 B 改源码、切回富文本（新标题/列表成为富文本节点、A 自动跟随）、刷新持久化、无控制台报错。
- Markdown 源码并发（Node 双客户端，`/tmp/tako-collab-test/md-test.mjs`）：**PASS 5 / FAIL 0** —— 两个可写客户端在同一位置并发写 `Y.Text`，收敛一致且两段都在；只读成员重连读到完整源码。
- 富文本工具栏端到端（headless Chrome，脚本 `/tmp/tako-toolbar-e2e.mjs`）：**PASS 21 / FAIL 0** —— 18 个按钮显示与只读禁用（该轮工具栏 18 按钮；加「图片」按钮后现为 19）、加粗/斜体/下划线/删除线、H2、无序列表、代码块、引用、分隔线、清除格式、链接合法/非法协议、撤销/重做、切 Markdown 隐藏且切回可用、无控制台报错。
- 图片端到端（headless Chrome 三标签页，脚本 `/tmp/tako-image-e2e.mjs`）：**PASS 21 / FAIL 0** —— 图片按钮未领锁禁用 / 领锁可用、点按钮弹出文件选择、上传后正文出现 `/api/files/F-…` 图片节点并加载、alt 是原文件名、读图接口公开 200 + `image/png` + `nosniff`、第二标签页（苏婉青）不刷新看到图片且按钮禁用、切 Markdown 源码含 `![tako-test.png](/api/files/F-…)` 且预览加载、切回富文本图片节点还在、刷新后仍在、SVG 与 5.5MB 图片被前端拦下、只读成员能看到图但按钮禁用且绕过界面调上传接口得 403 `40302`、无控制台报错。另用 curl 验证：只读 `40302`、跨企业 `40402`、非图片 `40003`、5.5MB `40002`、缺文件 `40004`、未知文件 ID `40401`、未登录上传 `40101`。
- 回归（图片改动后）：`/tmp/tako-e2e.mjs` **PASS 28 / FAIL 0**、`/tmp/tako-md-e2e.mjs` **PASS 20 / FAIL 0**、`/tmp/tako-toolbar-e2e.mjs` **PASS 21 / FAIL 0**。
- 多人同时编辑端到端（headless Chrome 三标签页，脚本 `/tmp/tako-multi-e2e.mjs`）：**PASS 24 / FAIL 0** —— 可写成员（林知远 / 苏婉青）打开即可编辑、无「开始编辑 / 结束编辑」按钮、徽标「可编辑」、双方同时打字合并、B 用工具栏加粗 A 实时出现 `<strong>`、A 上传图片 B 实时看到、任一人切 Markdown 全员跟随且 B 也能编辑源码、B 切回富文本 A 跟随且图片节点仍在、Markdown 模式两人并发写收敛、只读成员（韩思成）徽标只读且工具栏/模式切换禁用、只读成员调上传接口 403 `40302`、刷新后仍可编辑文字图片都在、侧栏在线协作者显示、无控制台报错。前端 `npm run typecheck` / `npm run build` 通过。
  - 说明：旧脚本 `/tmp/tako-e2e.mjs`、`/tmp/tako-md-e2e.mjs`、`/tmp/tako-toolbar-e2e.mjs`、`/tmp/tako-image-e2e.mjs` 是按「写锁互斥」流程写的（会点「开始编辑」按钮），改成多人同时编辑后已不适用，保留作历史记录；协作核心 `tako-collab-test` 仍有效。
- 粘贴图片端到端（headless Chrome 三标签页，脚本 `/tmp/tako-paste-e2e.mjs`）：**PASS 13 / FAIL 0** —— 富文本粘贴截图被接住并上传插入（alt=原文件名、可读 200 image/png 70 字节）、第二标签页实时看到、粘贴普通文字照常进正文、Markdown 源码粘贴插入 `![md-shot.png](/api/files/F-…)` 且预览两张图都加载、B 的源码同步、切回富文本两节点都在、只读成员粘贴不上传不插入、工具栏图片按钮仍可用、无控制台报错。
- 布局与可拖动分隔线端到端（headless Chrome 1920×1080，脚本 `/tmp/tako-layout-e2e.mjs`）：**PASS 17 / FAIL 0** —— 文档页主容器 1760px（原 1120）、编辑卡片 1418px、富文本编辑区高度 616px；Markdown 初始等宽 0.5、源码/预览高 655px、分隔线 10px；向右拖 240px 左栏从 708→949（0.67）并写 `localStorage`、拖过头夹在 80% / 20%、双击恢复 50%、拖到 65% 刷新后仍 0.65；拖动后源码仍可输入、预览仍渲染、切回富文本正常、无控制台报错。
- 前端 `npm run typecheck`（vue-tsc）与 `npm run build` 均通过（含 CodeMirror / y-codemirror.next / markdown-it / turndown / @tiptap/extension-image）。

## 已知简化与边界（竖切一内，诚实记录）

- **编辑权按项目角色判定，成员之间不互斥**：可写成员（项目负责人 / 成员、企业 owner / deputy）打开文档即可编辑，多人同时编辑同一份文档（冲突由 Yjs 合并）；只读角色只读。`doc_lock` 表与 `POST/DELETE .../locks` 接口保留（第二版 Agent 写入 / 旧调用），网页端已不再领放写锁；文档服务 WS 层按角色判只读，与前端一致。
- `updated_at` / `updated_by` 不随协作编辑更新（还是种子里的值）。
- `POST /api/auth/refresh` 未实现；sa-token 会话存在网站进程内存，**重启网站后需要重新登录**。
- `/api/me/projects` 对 owner / deputy 也开放（D6），只返回他参加的项目。成员管理、模型密钥和部门额度已经进控制台；可见范围写入、用量、日志、平台后台、DSH 客户端与策略插件、Agent 写文档（D34 退二版）还没做。
- 没有做块级存储 / 导出 / 评论、没有 Redis / 多实例 / SSO / 知识库 / MCP。
- 双模式共存于同一 Yjs 文档的两个字段，切换模式时用源字段覆盖目标字段；只覆盖 StarterKit + Image 用到的格式（下划线转成纯文本，表格 / 任务列表等不支持）。可写成员任一人切模式、所有在线成员跟着切（模式存在 `meta.mode`）；切换那一刻如果别人正在另一种模式的字段上打字，那一下的输入可能被覆盖（切换后大家在同一字段里编辑不受影响）。
- 图片：支持工具栏选文件与直接粘贴截图（富文本与 Markdown 源码都行），只收 PNG / JPEG / GIF / WebP（≤ 5MB）；不支持拖拽上传（拖进编辑区不会上传）、不支持直接贴外链图片（外链仍可在 Markdown 模式手写 `![alt](https://…)`，但切回富文本会丢）；删除正文里的图片不会删除 `file_object` 行（无孤儿文件清理、无图片管理界面、无缩放/对齐/替换）；上传校验「对文档可写」（只读 40302），与正文一致；读图接口不校验登录，靠 32 位随机 ID 不可枚举（要收紧需改成签名 URL 或 cookie 会话）。

## 下一步（按已定顺序）

1. A-08 剩下的可见范围写入；A-19 用量、A-20 日志。
2. 平台后台，包括给企业设置月度额度上限。
3. 其余控制台页面，以及 DSH 桌面客户端。
