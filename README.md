# Etude · Agent 与协作工作台实验场

> **为什么叫 Etude（练习曲）？**
> 在音乐里，*Étude* 是为了攻克某种技法而写下的探索性作品。这个仓库也是一份持续演进的工程习作——以 **DSH（DeepSeek Harness）** 为核心基座，搭配 Etude 服务端控制面与协作空间，用真实可跑的全栈代码去探索几个值得深挖的命题：
> - **DSH 作为统一基座**：DSH 既是用户顺手的本地桌面端，也是未来 **Durable Agent** 的核心运行载体与插件宿主，承接本地执行与端云协同；
> - **Personal 能力（基于 DSH 插件生长）**：让 Agent 从「无状态工具」进化为真正认识你、陪你慢慢变化的个人搭档——围绕**连贯、自由、主权**三条原则，探索六层记忆架构（原始档案 / 工作记忆 / 情景记忆 / 用户模型 / 程序记忆 / 前瞻记忆）与昼夜整理（Dreaming）、降权/失效/删除三态遗忘、个人技能习得、注意力治理与记忆主权（可看、可改、可带走、防注入），并跨模型、跨设备跟着人走；
> - **海量 MCP 治理与调度（IBM ContextForge）**：面对成百上千个异构 HTTP / gRPC / 原生 MCP 接口，如何通过统一网关、Virtual Server 分域与四层收敛（先搜、再读 Schema、后调用），同时解决协议异构、上下文爆炸与凭据隔离；
> - **权限安全与端云可观测底座**：把确定性权限策略、沙箱凭据隔离、模型网关与虚拟 Key、OTel 全链路追踪以及实时协作文档（Yjs）打通，为 DSH 与后续所有探索提供真实、可控的实验场。

**核心技术栈**：DSH 插件生态 · Java 21 + Spring Boot 3 + MyBatis-Plus + sa-token · PostgreSQL 17 · Node + Hocuspocus（Yjs）+ Tiptap · Vue 3 + TypeScript + Vite · IBM ContextForge（Docker 仅用于本机起 PostgreSQL）。

## 演进 Roadmap

```text
  ●  Op. 0 · 基座连通与实验沙盘  [Done]
  │  意义：告别真空写 Demo——把 DSH 基座、服务端控制面、协作文档与模拟业务连成活系统
  │  重点：DSH 插件 PKCE 登录与模型路由 · 虚拟 Key 与额度 · Yjs 协同文档 · OTel 链路 · mock-mall
  │
  ◉  Op. 1 · 海量 MCP 治理与调度（IBM ContextForge）  [Next]
  │  意义：攻克协议异构与上下文爆炸，让 Agent 在千级 API 中依然找得准、调得稳
  │  重点：REST/gRPC 统一接入 ContextForge · Virtual Server 分域 · 四层收敛 (search/describe/invoke) · BFF 聚合
  │
  ○  Op. 2 · 权限与安全边界
  │  意义：给 Agent 的自主行动划出硬边界——真密钥不入沙箱、动作不越权、会话与凭据随时可收回
  │  重点：确定性权限策略 (禁止 > 需确认 > 允许) · 沙箱凭据隔离与出口代理注入 · 网关 Guardrail · 短效 Token 与实时吊销
  │
  ★  Op. 3 · Personal & Durable Agent（基于 DSH 插件生长）
  │  意义：核心跃迁——不只是「记住信息」，而是围绕「连贯 · 自由 · 主权」长出长期伴随、允许你改变、跨模型跟着你走的 Personal Agent
  │  重点：六层记忆与昼夜整理 (用户模型 / 程序记忆 / 前瞻记忆 / Dreaming) · 三态遗忘 (降权/失效/删除) · 记忆主权与防注入 · Durable 骨架与双向 IM 通道 (如飞书卡片)
  │
  ○  Op. 4 · 多 Agent 与人机同屏共创（远期探索）
  │  意义：待单兵能力、工具与安全跑通后，再探索 Agent 走出聊天框、与人同屏协作的新交互范式
  │  重点：多 Agent 直连 Y.Doc 实时共编 · 光标与修订来源感知 · 复杂多 Agent 编排
  │
  ◌  Op. ∞ · 开放实验场
     意义：不给未来设限——持续探索新的 Agent 原语、端云协同形态与未知的工程可能
```

## 目录结构

| 目录 / 文件 | 说明 |
|---|---|
| `server/` | Spring Boot 3 后端服务：认证、项目与文档、图片对象、组织与成员、供应商密钥、额度与权限回调 |
| `doc-service/` | Hocuspocus（Yjs）在线文档协作服务：WebSocket 实时同步、权限校验、正文持久化 |
| `web/` | Vue 3 前端应用：工作台（我的项目 / 文档协作）与企业控制台 |
| `db/` | PostgreSQL 建表脚本（`init.sql`）、增量迁移与种子数据 |
| `mock-mall/` | Go 商城 mock 服务（HTTP REST + gRPC），用于后续 MCP Gateway 测试，详见 [mock-mall/README.md](mock-mall/README.md) |
| `dsh-plugin/` | **DSH（DeepSeek Harness）桌面端插件**：本地桌面端与 Etude 服务端的桥梁（PKCE 登录、同步虚拟 Key、注册 `etude` 模型路由），详见 [dsh-plugin/README.md](dsh-plugin/README.md) |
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
- **MCP 网关与海量工具治理**：[docs/10-MCP网关与大规模工具治理方案/README.md](docs/10-MCP网关与大规模工具治理方案/README.md)
- **Personal 记忆机制参考**：[docs/reference/哲学视角-Personal-Agent的记忆机制如何设计.pdf](docs/reference/哲学视角-Personal-Agent的记忆机制如何设计.pdf)
- **演进规划与安全设计**：[docs/06-未来规划.md](docs/06-未来规划.md) · [docs/11-企业级Agent演进Roadmap.md](docs/11-企业级Agent演进Roadmap.md) · [docs/07-Agent沙箱凭据隔离与出口代理安全.md](docs/07-Agent沙箱凭据隔离与出口代理安全.md)
- **产品定位**：[docs/12-产品定位与WorkBuddy对标分析.md](docs/12-产品定位与WorkBuddy对标分析.md)
