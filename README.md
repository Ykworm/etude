# Etude · Agent 与协作工作台实验场

> **为什么叫 Etude（练习曲）？**
> 在音乐里，*Étude* 是为了攻克某种技法而写下的探索性作品。这个仓库也是一份工程习作——用一套真实可跑的全栈代码，动手验证几个我真正好奇的技术命题：
> - **“活着”的 Agent 怎么跑**：跳出「一问一答」的同步对话框，探索有记忆、能定时唤醒、关键写操作前挂起等待确认并断点续跑的服务端 Agent；
> - **海量异构接口怎么接**：当背后挂着几百个 HTTP / gRPC 接口时，怎样靠渐进式发现（先搜、再读 Schema、后调用）让模型既找得准、又不撑爆上下文；
> - **人机同屏写文档怎么做**：基于 CRDT（Yjs）让多个协作者——无论是人还是 Agent——在同一份富文本 / Markdown 文档里实时共编、互不覆盖；
> - **基础设施底座怎么兜底**：从零把多租户隔离、模型虚拟 Key 与额度控制、凭据隔离、全链路追踪（OTel）这一套完整工程链路搭通。

**核心技术栈**：Java 21 + Spring Boot 3 + MyBatis-Plus + sa-token · PostgreSQL 17 · Node + Hocuspocus（Yjs）+ Tiptap · Vue 3 + TypeScript + Vite（Docker 仅用于本机起 PostgreSQL）。

## 目录结构

| 目录 / 文件 | 说明 |
|---|---|
| `server/` | Spring Boot 3 后端服务：认证、项目与文档、图片对象、组织与成员、供应商密钥、额度与权限回调 |
| `doc-service/` | Hocuspocus（Yjs）在线文档协作服务：WebSocket 实时同步、权限校验、正文持久化 |
| `web/` | Vue 3 前端应用：工作台（我的项目 / 文档协作）与企业控制台 |
| `db/` | PostgreSQL 建表脚本（`init.sql`）、增量迁移与种子数据 |
| `mock-mall/` | Go 商城 mock 服务（HTTP REST + gRPC），用于后续 MCP Gateway 测试，详见 [mock-mall/README.md](mock-mall/README.md) |
| `dsh-plugin/` | DSH 客户端相关插件 |
| `prototype/` | 25 页控制台交互原型 |
| `docs/` | 总体方案、实施文档、开发规范、架构与演进规划 |
| `HANDOFF.md` | 项目交接文档与当前上下文汇总 |

## 端口约定

| 服务 | 地址 / 端口 | 说明 |
|---|---|---|
| PostgreSQL | `127.0.0.1:55432` | Docker 容器 `etude-pg` |
| 后端网站（Spring Boot） | `127.0.0.1:8090` | `/api/**` 纯接口服务，健康检查 `GET /api/health` |
| 文档服务（Hocuspocus） | `127.0.0.1:1235`（WS） | 健康检查 `127.0.0.1:1236`（`GET /health`） |
| 前端（Vite dev） | `127.0.0.1:5174` | `/api` 代理到 `8090`；浏览器直连 `ws://127.0.0.1:1235` |
| 商城 mock（`mock-mall/`） | `127.0.0.1:18101`–`18105` | `./mock-mall/start.sh` 启动、`./mock-mall/stop.sh` 停止 |

## 快速启动

前置依赖：Java 21、Maven 3.8+、Node 22+、Docker。

```bash
# 1) 启动 PostgreSQL（已有 etude-pg 容器可直接 docker start etude-pg）
docker run -d --name etude-pg -p 127.0.0.1:55432:5432 \
  -e POSTGRES_USER=etude -e POSTGRES_PASSWORD=etude -e POSTGRES_DB=etude postgres:17-alpine

# 2) 初始化表结构与种子数据（会 DROP 重建；已有库请改用 db/migrations/ 下对应迁移脚本）
docker exec -i etude-pg psql -U etude -d etude -v ON_ERROR_STOP=1 -q < db/init.sql

# 3) 准备本地凭据（不入库，权限 0600）并启动后端
cp .env.example .env   # 填入 ETUDE_GATEWAY_SETUP_TOKEN 等本地配置
cd server && mvn -B -q -DskipTests package && java -jar target/etude-server-0.1.0-SNAPSHOT.jar
```

另开终端启动文档服务与前端：

```bash
# 4) 文档服务（首次需 npm install；seed-docs.mjs 给种子文档写入初始正文，已存在则跳过）
cd doc-service && npm install
node scripts/seed-docs.mjs
ETUDE_DOC_PORT=1235 ETUDE_DOC_HEALTH_PORT=1236 npx tsx src/server.ts

# 5) 前端（首次需 npm install）
cd web && npm install && npm run dev
```

启动完成后访问 `http://127.0.0.1:5174`。

> - 后端 `8090` 无页面，直接访问根路径会 302 跳转至 `5174`；服务间默认开发凭据（`X-Service-Credential`）仅限本机开发，**上线前必须替换**。
> - 火山引擎 APM（OpenTelemetry OTLP）为可选接入：`ETUDE_APMPLUS_APP_KEY` 留空即关闭，详见 [docs/14-火山引擎APM接入.md](docs/14-火山引擎APM接入.md)。

## 演示账号

登录页已预填 `lin.zhiyuan`，所有演示账号密码均为 `etude1234`：

| 账号 | 姓名 | 企业 / 身份 | 项目角色 |
|---|---|---|---|
| `lin.zhiyuan` | 林知远 | 星云智造 · 成员 | 官网改版 负责人（可编辑）、移动端改版 成员 |
| `su.wanqing` | 苏婉青 | 星云智造 · 成员 | 官网改版 成员（可编辑）、移动端改版 只读 |
| `han.sicheng` | 韩思成 | 星云智造 · 成员 | 官网改版 只读 |
| `chen.li` | 陈立 | 星云智造 · 主管理员 | 移动端改版 负责人 |
| `zhou.mingyuan` | 周明远 | 云帆科技 · 主管理员 | 品牌升级 负责人（用于验证跨企业租户隔离） |

**快速验证多人协作**：开两个浏览器标签页（会话保存在 `sessionStorage`），分别登录 `lin.zhiyuan` 和 `su.wanqing` 进入「官网改版 → 官网改版需求清单」，即可体验多人同时编辑、富文本 ⇄ Markdown 源码切换、截图粘贴上传与刷新持久化；再用 `han.sicheng` 打开同一文档可验证只读权限拦截。

## 常用构建与检查

```bash
# 后端打包与测试
cd server && mvn -B package

# 前端类型检查与构建
cd web && npm run typecheck && npm run build
```

## 文档导航

- **开发规范（改代码前必读）**：[docs/05-开发规范.md](docs/05-开发规范.md)
- **项目交接与现状**：[HANDOFF.md](HANDOFF.md) · [HANDOFF-APM.md](HANDOFF-APM.md)
- **总体方案与实施进度**：[docs/01-总体方案.md](docs/01-总体方案.md) · [docs/08-实施进度.md](docs/08-实施进度.md)
- **演进规划与安全设计**：[docs/06-未来规划.md](docs/06-未来规划.md) · [docs/11-企业级Agent演进Roadmap.md](docs/11-企业级Agent演进Roadmap.md) · [docs/07-Agent沙箱凭据隔离与出口代理安全.md](docs/07-Agent沙箱凭据隔离与出口代理安全.md)
- **产品定位**：[docs/12-产品定位与WorkBuddy对标分析.md](docs/12-产品定位与WorkBuddy对标分析.md)
