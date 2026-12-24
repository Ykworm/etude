# 原型进度与交接

这个文件是控制台原型的进度跟踪和交接文件。谁接手原型，先读它；每做完一件事就更新它。

| 项目 | 内容 |
|---|---|
| 原型目录 | `prototype/` |
| 原型计划 | `docs/02-控制台原型计划.md` |
| 产品方案 | `docs/01-总体方案.md` |
| 实施文档 | `docs/03-实施文档/README.md`（120 个功能点，§14.1 裁定 D1–D36） |
| 数据交互图 | `docs/04-数据交互图.md` / `.svg` / `.png` / `.html`（四件套必须一致） |
| 参照截图 | `docs/reference/workbuddy-enterprise/07-企业控制台/` |
| 线上站点 | `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`） |
| 线上页面 | 24 页（平台 3 + 登录 1 + 控制台 17 + 我的 3）+ 数据交互图 |
| 最近更新 | 2026-12-24 |

## 当前口径基线（2026-12-24，接手先看这一节）

这几条是最近几轮用户拍板后定下来的事实，**写任何页面或文档前先按这里对齐**，不要按旧记忆写。

| 事项 | 当前口径 | 依据 |
|---|---|---|
| 模型网关 | Bifrost 开源版，官方原生二进制（`npx -y @maximhq/bifrost`），**不换 LiteLLM** | 网关令牌额度原生、零外部依赖；LiteLLM 开源版 Project/Tag/Organization 全是 Enterprise，额度还改成美元制 |
| 部署 | **不用容器**：网站跑 jar、文档服务跑 Node 进程、网关跑原生进程；数据在 PostgreSQL + 网关本地 SQLite | 方案 §9、§13 |
| 网关管理凭据 | `X-Bifrost-Setup-Token` 头（`BIFROST_SETUP_TOKEN`）；不建管理员账号、不用管理 API Key | 开源版 `POST /api/api-keys` → 405，无用户目录 |
| 额度层级 | **只有企业 / 部门 / 成员三层，全部是月度令牌窗口**（`token_reset_duration: "1M"`） | 裁定 D23、D25 |
| 单日令牌上限 | **第一版不做**。接口、原型里都没有 `dailyTokens` | 裁定 D25（用户拍板） |
| 项目级额度 | **第一版不做**。项目只是协作容器（文档、成员名单），要预算就用部门（小组）承载 | 裁定 D23（开源版 Bifrost 没有 Project 资源） |
| 计量事实来源 | **网关是唯一事实来源**。三层已用令牌取网关 `token_current_usage`，超限由网关 429 拒绝；网站侧只读数展示，不自算 | 裁定 D24 |
| 客户端上报 token | **不上报**。第一版服务端也不存任何任务级令牌明细（任务与对话数据只在客户端本地） | 裁定 D24、D28 |
| 任务与对话数据 | **第一版只在员工电脑本地**：网站不存任务行、不存 `session_event`、没有任务接口；A-16 任务、A-17 任务详情、M-02 我的任务三页与 11 个功能点已取消，A-14 不再有「任务」标签 | 裁定 D28（用户拍板） |
| 导出文档（F-1107） | **有权限的人自己点**：A-15 文档页工具栏、文档列表、A-14 项目详情文档表各一个导出按钮，受 F-1107 策略控制（默认禁止所有成员→置灰） | 裁定 D27 |
| 额度周期 | **只做自然月**：`period` `YYYY-MM`，网关 `token_reset_duration=1M`，接口预留 `resetDuration` 恒为 `1M` | 裁定 D30 |
| 成员停用 | **旧虚拟 Key 立即失效**：先 `PUT virtual-keys/{vk_id}` 置 `is_active=false`（实测 403 `virtual key is inactive`），再 `DELETE` 删除 | 裁定 D31 |
| 平台运维身份 | **独立表 `platform_admin`**，不挂企业；权限固定三项（开通企业、指定/更换主管理员、停用企业）；登录走同一接口，令牌身份 `platform`、`enterpriseId=null` | 裁定 D32 |
| 验收编号 | 统一到 **A1–A11**，原型 R1–R6 已取消（改写成补充说明，§13.2 整节删除） | 裁定 D33 |
| 客户端 Agent 写文档 | **第一版不做，退到第二版**：`lockedBy` / `holderType` 的 `agent` 只是枚举占位、没有逻辑；客户端领写锁 / 按块写入 / 放锁（原 FEAT-CLIENT-6 / 7 / 8）移到 §7.2；第一版网页端按角色多人同时编辑、不领放写锁，写锁表与接口保留（FEAT-A-15-5 / 6，见 D35） | 裁定 D34（用户拍板） |
| 网页端编辑权与写锁 | **可写成员多人同时编辑**：企业 owner / deputy 或项目负责人 / 成员 `canWrite=true` 打开即可编辑（徽标「可编辑 / 只读」），没有「开始编辑 / 结束编辑」按钮，成员之间不互斥；只读角色只读；`doc_lock` 表与 `POST/DELETE .../locks` 接口保留给第二版 Agent / 旧调用，网页端不再调用；侧栏是「协作状态」+ Yjs awareness 在线协作者 | 裁定 D35（用户拍板） |
| 文档图片 | **内嵌在网站自己的 PostgreSQL**（`file_object` 表 `bytea`），不另起文件服务、不引额外依赖：上传 `POST .../documents/{documentId}/images`（PNG / JPEG / GIF / WebP ≤ 5MB，按文件头魔数判定，不收 SVG），读图 `GET /api/files/{fileId}` 公开（F- + 32 位随机十六进制不可枚举，响应带 `nosniff` 与 `immutable`）；工具栏「图片」按钮 + 富文本 / Markdown 源码直接粘贴 | D35 / 代码 `ddec619` |
| 富文本工具栏与 Markdown | 富文本工具栏 **19 个按钮**；「富文本 / Markdown 源码」分段切换（`meta.mode`，在线成员全员跟随）；Markdown 左源码（CodeMirror 6）右预览（markdown-it），中间分隔线 20%–80% 可拖、双击恢复 50%（本地偏好存 `etude_md_split`）；文档页宽容器 `min(1760px, 96vw)` | 代码 `ddec619` |
| 日志导出 | **第一版不做**。日志页只做查看与筛选，没有导出按钮、没有 `logs/export` 接口 | 裁定 D26（用户拍板） |
| 归属（任务/对话/项目） | 第一版不做；网关侧靠 `x-bf-session-id` / `x-bf-agent-correlation-id` / `x-bf-lh-*` 头，需要时再加 | 实测可用 |
| 供应商模型密钥 | **每家企业自己在 A-08「供应商与密钥」卡配置**（owner/deputy 增改、启停、删除；页面与接口只显示掩码）；真 Key 只存 Bifrost，网站库只存 `key_id` 归属（`tenant_provider_key`），不存明文；跨企业靠 VK `provider_configs[].key_ids` 显式绑定 + `allow_all_providers=false` 隔离；按部门可见范围展开到成员 VK（Team 无 `provider_configs`）；`base_url` 是供应商级配置（冲突拒写），P-03 只读看本企业密钥。原型新增 FEAT-A08-10～14，A-08 共 12 个、全文合计 120 个功能点 | 裁定 D36（用户拍板 2026-12-24） |

原型的数字与口径以 `docs/03-实施文档/README.md` 为准；本文件里的「决定」和「工作记录」记录**为什么这么定**。

## 怎么发布与验收

改完原型或文档，按这个顺序走一遍再发。

```bash
cd /Users/yuweikang/dev/ykcode/etude

# 1) 重建发布目录（rsync prototype/ → .deploy-site/，排除 HANDOFF.md，
#    再把 docs/04-数据交互图.html 复制成 .deploy-site/data-flow.html）
./deploy.sh

# 2) 验收（脚本都在 /tmp，不进项目）
node /tmp/etude-lead-audit.mjs     # 逐页查横向溢出与 JS 报错，期望：有问题的页面 0
node /tmp/etude-gw-check.mjs      # 真实点击 + 回读网关额度/对账那套，期望：PASS 16 / FAIL 0

# 3) 功能点计数核对：FEAT 块数 = §12 表内求和 = 文中声明
python3 - <<'PY'
import pathlib, re
s='\n'.join(p.read_text(encoding='utf-8') for p in pathlib.Path('docs/03-实施文档').rglob('*.md'))
ids=re.findall(r'^#### (FEAT-[A-Za-z0-9-]+)', s, re.M)
print(len(ids), len(set(ids)), re.search(r'合计功能点 (\d+) 个', s).group(1))
PY
```

发布（工具调用，参数别写错）：

```
website_deploy(path=<repo>/.deploy-site, source_path=<repo>/prototype,
               project_name='Etude 控制台原型', node_id='477037521035675')
```

- **`source_path` 必须是 `prototype/`**：仓库根里含 588MB 的 `docs/reference/workbuddy-enterprise`，源码包会被 200MB 上限拒掉。
- **`node_id` 必须带**：这是原地更新，线上地址与域名保持不变；不带会新建一个站点。
- `docs/01`–`docs/03` **不随站点发布**（只发图）。

数据交互图改了数据源就重生成，四件套（md/svg/png/html）必须一致：

```bash
node /tmp/etude-impl/build-diagram.js
cp docs/04-数据交互图.svg /tmp/etude-impl/diagram.svg
D=$(mktemp -d /tmp/etude-chrome-XXXX)
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu --no-first-run \
  --user-data-dir="$D" --window-size=1690,1300 --virtual-time-budget=4000 \
  --screenshot=/tmp/etude-impl/diagram.png "file:///tmp/etude-impl/diagram.svg"
cp /tmp/etude-impl/diagram.png docs/04-数据交互图.png
```

线上核对要注意：**curl 访问公网要加 `--noproxy '*'`，并且带 cache-buster**，否则会读到边缘缓存的旧文件。

```bash
B=https://0cn1o2xjn5lyj.space.mcode.cn; TS=$(date +%s)
curl -s --noproxy '*' "$B/admin/a-08-models.html?v=$TS" | grep -c "单日"
```

## 怎么看原型

- 双击 `prototype/index.html`：本地有会话就按身份进对应首页（owner/deputy 进企业控制台首页，member 进「我的项目」，platform 进平台后台的企业列表），没有会话进登录页。
- 登录页（`login.html`）：账号密码进入是主管理员；企业微信 / 飞书按钮进入是普通成员。任意输入都能登录。
- 切身份：顶栏的蓝色按钮就是身份切换，下拉里四种身份（平台运营 / 主管理员 / 副管理员 / 普通成员）随时切，切完整页按新身份重画，菜单立刻不同。
- 也可以直接打开任意页面，没会话时默认按主管理员处理；页面地址后面加 `?identity=deputy` 这样的参数可以直接以某个身份打开（演示和截图用）。
- 想清空会话回到登录页：顶栏右上角头像下拉里的「退出登录」。

## 阶段进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| 1 | 骨架：样式、菜单、顶栏、组件、假数据，加首页、成员、登录三个示范页 | 完成（负责人 2026-12-23 验收通过） |
| 2 | 其余 P0 页面：企业列表、开通企业、部门、管理员、模型、功能开关、日志 | 完成（负责人 2026-12-23 验收通过） |
| 3 | 平台后台其余页面，项目、文档、任务、待确认事项 | 完成（负责人 2026-12-23 验收通过；A-18 待确认事项后来随云端执行下线整页取消） |
| 4 | 用量、登录与同步、企业策略、企业设置、成员详情 | 完成（负责人 2026-12-23 验收通过） |
| 5 | 技能与专家、「我的」四页 | 完成（负责人 2026-12-23 验收通过） |
| 6 | 通走八条流程，对照参照截图修排版 | 未开始（页面口径已由第 7、8 轮收口，流程走查还没做） |
| 7 | 规格收口：模型网关实测取证、部署口径改「不用容器」、口径与文档统一 | 完成（2026-12-23～24） |
| 8 | 额度口径三连：删项目额度 → 删客户端上报 → 砍单日上限 | 完成（2026-12-24） |

阶段 3 到 5 的页面互不依赖，由四个代理并行做，分给谁见页面状态表的「负责」一栏。

## 页面状态

状态取值：未开始、进行中、待验收、完成。「待验收」表示做的人自测过了，等负责人验收。

### 平台后台

| 编号 | 页面 | 优先级 | 状态 | 负责 | 文件 |
|---|---|---|---|---|---|
| P-01 | 企业列表 | P0 | 完成 | 平台与策略 | `platform/p-01-enterprises.html` |
| P-02 | 开通企业 | P0 | 完成 | 平台与策略 | `platform/p-02-new-enterprise.html` |
| P-03 | 企业详情 | P1 | 完成 | 平台与策略 | `platform/p-03-enterprise-detail.html` |

### 登录

| 编号 | 页面 | 优先级 | 状态 | 负责 | 文件 |
|---|---|---|---|---|---|
| L-01 | 登录页 | P0 | 完成 | 骨架 | `login.html` |

### 企业控制台

| 编号 | 页面 | 优先级 | 状态 | 负责 | 文件 |
|---|---|---|---|---|---|
| A-01 | 首页 | P0 | 完成 | 骨架 | `admin/a-01-home.html` |
| A-02 | 成员 | P0 | 完成 | 骨架 | `admin/a-02-members.html` |
| A-03 | 添加成员 | P0 | 完成 | 骨架 | 成员页里的弹窗（`admin/a-02-members.html`） |
| A-04 | 成员详情 | P1 | 完成 | 成员与组织 | 成员页里的抽屉，`admin/a-04-member-detail.html` 可单独打开 |
| A-05 | 部门 | P0 | 完成 | 成员与组织 | `admin/a-05-departments.html` |
| A-06 | 管理员 | P0 | 完成 | 成员与组织 | `admin/a-06-admins.html` |
| A-07 | 登录与同步 | P1 | 完成 | 成员与组织 | `admin/a-07-login-sync.html` |
| A-08 | 模型 | P0 | 完成 | 平台与策略 | `admin/a-08-models.html` |
| A-10 | 技能与专家 | P2 | 完成 | 用量与资源 | `admin/a-10-skills.html` |
| A-11 | 功能开关 | P0 | 完成 | 平台与策略 | `admin/a-11-feature-toggles.html` |
| A-12 | 企业策略 | P1 | 完成 | 成员与组织 | `admin/a-12-policies.html` |
| A-13 | 项目 | P1 | 完成 | 项目与任务 | `admin/a-13-projects.html` |
| A-14 | 项目详情 | P1 | 完成 | 项目与任务 | `admin/a-14-project-detail.html` |
| A-15 | 文档 | P1 | 完成 | 项目与任务 | `admin/a-15-documents.html`（列表）、`admin/a-15-document.html`（文档页） |
| A-16 | 任务 | P1 | 完成 | 项目与任务 | `admin/a-16-tasks.html` |
| A-17 | 任务详情 | P1 | 完成 | 项目与任务 | `admin/a-17-task-detail.html` |
| A-18 | 待确认事项 | P1 | 取消 | — | 随云端执行整体下线取消（裁定 D22）：待确认只由云端任务产生，第一版只有本机任务，页面与后端都不做 |
| A-19 | 用量 | P1 | 完成 | 用量与资源 | `admin/a-19-usage.html` |
| A-20 | 日志 | P0 | 完成 | 平台与策略 | `admin/a-20-logs.html` |
| A-21 | 企业设置 | P1 | 完成 | 成员与组织 | `admin/a-21-settings.html` |

### 我的

| 编号 | 页面 | 优先级 | 状态 | 负责 | 文件 |
|---|---|---|---|---|---|
| M-01 | 我的项目 | P2 | 完成 | 用量与资源 | `me/m-01-my-projects.html` |
| M-02 | 我的任务 | P2 | 完成 | 用量与资源 | `me/m-02-my-tasks.html` |
| M-03 | 我的用量 | P2 | 完成 | 用量与资源 | `me/m-03-my-usage.html` |
| M-04 | 个人中心 | P2 | 完成 | 用量与资源 | `me/m-04-profile.html` |

### 已取消的编号（不要建页面）

| 编号 | 原页面 | 为什么取消 |
|---|---|---|
| A-09 | 知识库 | 知识库整体下线，检索改由外部 MCP 接入提供（方案 §6） |
| A-18 | 待确认事项 | 云端执行整体下线，待确认只由云端任务产生（裁定 D22） |
| A-03 | 添加成员 | 不是独立页面，是成员页里的弹窗 |
| FEAT-CLOUD-* | 云端任务 | 第一版只有本机任务（裁定 D22） |

## 约定

### 硬性约束

- 纯静态：HTML、CSS、原生 JavaScript。没有构建，没有框架，没有后端，没有 npm。
- 必须能双击 `prototype/index.html` 直接看。所以脚本用普通的 `<script src>`，不用 `type="module"` 和 `import`；不用 `fetch` 读本地文件，假数据放在脚本文件里；不引用任何外部网络的资源。
- 界面用中文。产品名用 Etude。原型里不出现 WorkBuddy、腾讯系产品的名称、标识和截图。
- 只在 `prototype/` 目录里写文件。**做页面的代理不碰 `docs/`**；`docs/` 由负责人按用户拍板改（改之前先在对话里给判断和改法、用户拍板后再动，2026-12-23～24 的第 7、8 轮就是这么做的）。计划有问题写到下面的「待决」里。
- 项目目录现在不是 git 仓库，不要初始化，不要提交。

### 参照怎么用

- 借布局、交互模式、信息层级，不照搬。
- 做每一页之前，先打开 `docs/reference/workbuddy-enterprise/07-企业控制台/` 下对应页面的 `index.html`，读正文，用看图工具看截图。对应关系见原型计划第 4 节的「参照」一栏。
- 参照截图不放进原型。

### 怎么自测

这个会话里的浏览器控制工具用不了。看页面效果用本机 Chrome 的无界面模式截图，再读图检查：

```
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu \
  --no-first-run --user-data-dir=/tmp/etude-chrome-<自己的名字> --window-size=1280,1800 \
  --virtual-time-budget=3000 --screenshot=/tmp/<页面名>.png "file:///绝对路径/页面.html"
```

每个代理用自己的 `--user-data-dir`，别和别人共用。不要去掉这个参数，否则会碰到平时用的浏览器配置。

### 写页面的规矩

写给做具体页面的代理。照抄就能跑，别发明第二套写法。

#### 1. 一个页面最少要写这些

```html
<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>成员 · Etude 企业控制台</title>
<link rel="stylesheet" href="../assets/app.css">   <!-- admin|platform|me 下的页面带 ../，根目录页面不带 -->
</head>
<body data-page="A-02">
<main id="content">
  <!-- 内容区只写这里。左侧导航、顶栏、面包屑由 layout.js 画 -->
</main>

<script src="../data/mock.js"></script>
<script src="../assets/layout.js"></script>
<script src="../assets/app.js"></script>
<script>
(function () {
  // 标准入口：等布局就绪再渲染（会话此时已确定）
  document.addEventListener('etude:ready', function () {
    if (!Etude.hasRole('owner', 'deputy')) {            // 权限守卫的标准写法
      document.getElementById('content').innerHTML = Etude.noPermission();
      return;
    }
    render();
  });

  function render() {
    // 拿数据、用 Etude 组件画内容。查询假数据用 MOCK.help.*，别自己 filter 出第二种口径
  }
})();
</script>
</body>
</html>
```

要点：

- 脚本引入顺序固定：`mock.js` → `layout.js` → `app.js`，页面自己的脚本放最后。
- `data-page` 填页面状态表里的编号（如 `A-02`），layout.js 按它高亮菜单、画面包屑。
- 占位页不用写 `<main>`，只写 `<body data-page="编号" data-stub="true" data-priority="P1">`，布局会自动渲染「建设中」面板；两个文件共用一个编号时（A-15）用 `data-stub-title="文档页示意"` 区分标题。
- 页面不在菜单里（如 `_components.html`）时，给 body 加 `data-crumb="组件示例"` 让面包屑有内容。
- 跳别的页面用 `Etude.go('admin/a-13-projects.html')`（路径相对原型根目录，自动补 `../`）。
- 操作只改内存（MOCK 对象），刷新后恢复，这是约定好的演示行为，不要写 localStorage 持久化业务数据。

#### 2. 工具函数一览（都在 `window.Etude` 上）

| 函数 | 一句话 |
|---|---|
| `Etude.table(mount, opts)` | 通用表格：搜索、筛选、分页、行内操作、行点击。返回 `{ el, toolsSlot, update(data), getFiltered() }`；`toolsSlot` 放页面级按钮。示例见成员页和组件页 |
| `Etude.confirm(opts) → Promise<boolean>` | 确认弹窗（danger 红色按钮 / tone: info）。`.then(ok => …)` |
| `Etude.modal({title, content, footer, width}) → {el, body, foot, close()}` | 表单弹窗底座；给 `foot.querySelector('[data-ok]')` 绑保存逻辑 |
| `Etude.drawer({title, content, footer, width}) → {el, close()}` | 右侧抽屉；footer 里 `data-close` 自动绑关闭 |
| `Etude.tabs(mount, [{key,label,render}]) → {setActive, activeKey}` | 标签页，切换时才渲染 |
| `Etude.policyCard(mount, {value, roster, onChange})` | 策略卡片四选一；`value` 取 `'all'|'whitelist'|'blacklist'|'none'`；选名单时自动展开名单选择器 |
| `Etude.rosterPicker(mount, {departments, members, value, onChange})` | 名单选择器；值形如 `{departments:[], members:[]}` |
| `Etude.validateForm(root) → {ok, errors}` | 表单校验；规则写在控件上：`data-required` / `data-type="email"` / `data-minlen` / `data-pattern`，控件带 `data-label`，`.form-item` 里放 `.form-error` |
| `Etude.clearFormErrors(root)` | 清掉校验提示 |
| `Etude.statCard({label, value, unit, hint})` | 统计卡片，返回 HTML 字符串 |
| `Etude.trendChart(values, {width, height, labels, yFormat})` | 内联 SVG 趋势图（网格、面积、最大值点），返回 SVG 字符串 |
| `Etude.sparkline(values, {width, height})` | 内联 SVG 迷你走势 |
| `Etude.statusTag(value)` | 业务状态标签，配色查 `Etude.STATUS_TONE`（'正常'、'停用中'、'运行中'、四种策略……都映射好了） |
| `Etude.badge(text, tone)` | 自定义文案标签，tone: success/warning/danger/info/primary/neutral |
| `Etude.empty({title, description, actionText, icon})` | 空状态；带 `actionText` 时自己绑 `[data-empty-action]` |
| `Etude.noPermission({title, description})` | 无权限提示块 |
| `Etude.toast(msg, kind)` | 顶部提示，kind: success/warning/danger/info |
| `Etude.icon(name, size)` | 内联 SVG 图标；可用名：search plus close check warn lock info ban refresh download upload doc folder user users key task arrow edit chart list settings shield log home book spark robot inbox enterprise play |
| `Etude.hasRole('owner', 'deputy')` | 当前身份是否在参数里 |
| `Etude.restrictOwner(el, '只有主管理员能任命')` | 非 owner 时禁用该控件并在点击时弹提示；「任命/撤销副管理员」的按钮必须用它包一下 |
| `Etude.session()` / `EtudeSession.roleLabel()` | 会话对象 `{role,userId,enterpriseId,name}` / 身份展示名 |
| `Etude.esc(s)` | HTML 转义，凡是不确定的文本过一遍 |
| `Etude.el(html)` | HTML 字符串 → DOM 节点 |
| `Etude.go(file)` | 按原型根目录相对路径跳页 |
| `Etude.fmtNumber / fmtTokens / relativeTime` | 千分位 / 令牌数（万） / '今天 09:41' 式时间 |

组件的可运行示例和参数说明全部在 `_components.html`，做页面前先打开它。

#### 3. 假数据（`data/mock.js`，挂 `window.MOCK`）

每个实体的字段含义写在 mock.js 开头的大注释里，做页面前先读那段注释。速查：

- `MOCK.enterprises` 三家企业（E-1001 星云智造正常、E-1002 蓝港数科刚开通、E-1003 峰岭能源已停用）。
- `MOCK.departments` 三个部门 D-1001 研发部（5 人）、D-1002 产品部（4 人）、D-1003 市场部（3 人）。
- `MOCK.members` 14 条：示例企业 12 名（1 主管理员 M-1001 + 2 副管理员 M-1002/M-1003 + 9 成员，其中 M-1012 停用中），另外两家各 1 名主管理员（M-2001/M-3001）。**控制台页面必须按 `m.enterpriseId === Etude.session().enterpriseId` 过滤**，这样成员数才能和首页对上。虚拟 Key 三种状态都有（M-1011 正常但 Key 已停用、M-1012 停用中）。
- `MOCK.projects` 4 个（P-2001~P-2004，各有 leadId/memberIds/readonlyIds）；`MOCK.documents` 18 份（`docType`: rich / docx / xlsx / pptx，只用于展示；`lockedBy` 第一版恒为 `null`、`agentBlocks` 恒为 `0`——第二版 Agent 写入预留，D34 / D35）。
- `MOCK.tasks` 10 个（本机 4 / 云端 6，状态覆盖启动中、运行中、完成、失败、待确认；每个任务带 sessionEvents 事件流、toolCalls 工具调用、modelCalls 每次模型调用的令牌数，失败的带 failureReason）；`MOCK.confirmations` 2 条待确认（C-1301/C-1302，挂在 T-4008/T-4009 上）。
- `MOCK.vendors` 3 家厂商；`MOCK.models` 6 个模型（单价、上下文长度、visible 可见范围）；`MOCK.quotas` 每个部门一笔额度（usedTokens 由代码按用量算好）；`MOCK.rateLimits` 每名成员一笔限流。
- `MOCK.knowledgeBases` 2 个、`MOCK.skills` 6 个、`MOCK.experts` 3 个（下发策略 mode + 名单）。
- `MOCK.featureToggles` 8 个功能开关，四种策略各两个。
- `MOCK.policies` 企业策略：fixedConfirm / fixedDeny 只读项、items 可配置三档、rules 文案。
- `MOCK.usage` 30 天用量：`byMember / byDepartment / byModel`（部门=成员之和、模型=各成员之和，代码算的，不会错）、`detail[memberId][modelId]` 分模型明细、`today / yesterday` 汇总。日期锚定 `MOCK.FIXED_TODAY = '2026-12-23'`。
- `MOCK.logs` 50 条（login/config/model/tool 四类都有，带 actorId、result）。
- `MOCK.loginMethods` / `MOCK.syncLogs` 登录方式开关和组织架构同步记录（A-07 用）。
- `MOCK.demoUsers` 四种身份对应的演示人物（platform 王恪 / owner 沈一舟 / deputy 顾晓岚 / member 林知远），身份切换时写入会话的就是他们。
- `MOCK.help` 查询辅助：`help.ent(id)`、`help.dept(id)`、`help.deptName(id)`、`help.member(id)`、`help.memberName(id)`（'agent'、'U-0000' 会显示成 Agent、平台）、`help.entMembers(entId)`、`help.project(id)`、`help.projectDocs(pid)`、`help.projectTasks(pid)`、`help.model(id)`、`help.vendorName(id)`、`help.task(id)`、`help.doc(id)`、`help.projectMemberIds(p)`。

#### 4. 身份判断

```js
// 只有主管理员能看的按钮
if (Etude.hasRole('owner')) { /* 渲染任命按钮 */ }
// 或者用现成的包装：非 owner 点了弹「只有主管理员能任命」
Etude.restrictOwner(appointBtn, '只有主管理员能任命');

// 管理页的标准守卫（成员与普通成员打开时显示无权限）
if (!Etude.hasRole('owner', 'deputy')) {
  mount.innerHTML = Etude.noPermission();
  return;
}
```

身份存 `localStorage['etude.session']`：`{role, userId, enterpriseId, name}`，四种取值 `platform / owner / deputy / member`。没有会话时 layout.js 默认建一个 owner 会话。

### 多个代理同时干活时

- 只改分给自己的页面文件。公共文件（`assets/` 和 `data/` 下的）不要改。
- 需要公共的改动时，先在自己页面里用局部办法解决，再把需要什么写到下面「待决」里，由负责人统一处理。
- 这个文件大家都会改。只改自己的行和自己的「工作记录」小节，改之前重新读一遍，改动越小越好。如果保存时提示文件变了，重读后再改。

## 决定

- 阶段 3 到 5 并行做，四个代理的分工见页面状态表的「负责」一栏：骨架、成员与组织、平台与策略、项目与任务、用量与资源。
- （骨架）主色用靛蓝 `#3a5be0`，成功/警告/danger 三种语义色；全部颜色、间距、圆角、字号在 `app.css` 的 `:root` CSS 变量里。没有外部资源：图标是 `Etude.icon()` 内联 SVG，图表是 `Etude.trendChart()` 内联 SVG。
- （骨架）菜单只定义在 `assets/layout.js` 的 `ETUDE_MENU` 一处：分组 → 页面，每项带编号 code、标题 title、文件 file、可见身份 roles。菜单里显示编号（小字），方便评审时对页面状态表。
- （骨架）假数据锚定 `FIXED_TODAY = '2026-12-23'`，用量和日志用带种子的伪随机数生成，每天打开数字都一样，评审时不会前后对不上。
- （骨架）首页、成员页等页面里跳转统一用 `Etude.go('admin/xxx.html')`，路径按原型根目录写，跨目录不用想 `../`。
- （骨架）停用成员做成两步：确认后「停用中」（Key 停用），再点「完成停用」变「已停用」（Key 删除），对应方案 15.2 的停用顺序。
- （骨架）成员页的批量导入是模拟的：点上传区域直接新增 2 名成员（王慕白、李一诺），虚拟 Key 已开通，用来演示流程 3。
- （骨架）成员页点行打开的「成员详情」抽屉是 A-04 的雏形（基本信息、虚拟 Key、近 30 天用量、所属项目），成员与组织代理可以直接在这基础上扩。
- （骨架）为了平台后台有数据，E-1002/E-1003 各配了 1 名主管理员（M-2001/M-3001）；控制台页面按会话的 enterpriseId 过滤成员，所以示例企业的数字始终是 12，不受影响。
- （骨架）成员 M-1011 是「正常但虚拟 Key 已停用」（设定：长期未登录被网关回收），这样虚拟 Key 三种状态（已开通、停用中、已停用）都有演示，又不破坏计划里「12 名成员其中 1 名停用中」的口径。
- （负责人，2026-12-23）骨架验收通过，阶段 1 收工。四个并行代理按页面状态表的「负责」一栏开工：成员与组织、平台与策略、项目与任务、用量与资源。
- （负责人）权限守卫口径，三个目录各一套，别自己发明：
  - `platform/` 三页只对 `platform` 开放：`if (!Etude.hasRole('platform')) { … Etude.noPermission(); return; }`
  - `admin/` 页面守卫 `owner` 和 `deputy`（写法照 `admin/a-01-home.html`）。
  - `me/` 四页只对 `member` 开放，M-04 个人中心也一样；其他身份直接打开显示无权限。
- （负责人）跨页状态：原型只有会话存在 `localStorage['etude.session']`，**业务数据不落盘**。跨页演示数据统一放 `sessionStorage` 里的 `Etude.demo`（本次浏览新增的企业、主管理员、项目、任务、模型调用用量），页面加载时由 `app.js` 统一并回 `MOCK`，关掉标签页就没了。不要自己另起 localStorage 存业务数据。
- （负责人）A-04 成员详情归成员与组织：允许改 `admin/a-02-members.html` 里点行打开的那个抽屉，把它做完整；`admin/a-04-member-detail.html` 单独打开时展示同一套内容（地址带 `?memberId=M-1002`，不带时用第一个成员）。除抽屉外不要改成员页别的部分。
- （负责人）HANDOFF 的并发改法：只用 edit 工具做定点替换，只改自己的状态行和自己那一节「工作记录」；不要用 write 整文件覆盖。edit 提示文件变了就重新读再改。
- （负责人，2026-12-23～24）**模型网关定为 Bifrost 开源版官方原生二进制，不换 LiteLLM**。依据是实测（镜像版与原生安装各测一遍，结论一致）：Bifrost 的虚拟 Key 自己按令牌计量、超限自己 429 拒绝，`rate_limit.token_max_limit` + `token_reset_duration` 就是令牌额度；LiteLLM 开源版的 Project / Tag / Organization 全是 Enterprise，额度单位还改成美元，换过去也解决不了项目额度，反而多一个必需数据库。详见第 7 轮。
- （负责人，2026-12-23）**部署不用容器**：网站跑可执行 jar、在线文档服务跑 Node 进程、模型网关跑 Bifrost 原生进程；数据落在 PostgreSQL（网站主库）和网关自己的本地 SQLite。
- （负责人，2026-12-23）**项目级额度第一版不做**（裁定 D23）：开源版 Bifrost 没有 Project 治理资源（`/api/governance/projects` 404、`x-bf-project-id` 被忽略、日志 `project_id` 恒为 null）。项目在产品里只做协作容器，需要预算时用部门（小组）承载。原型的「项目额度」块、「按项目」标签页已删。
- （负责人，2026-12-24）**客户端不上报 token**（裁定 D24）：网关就是唯一事实来源，网站侧只读网关现值展示，不自算；任务级令牌明细随 model 事件上报、由事件流算出，只作展示。
- （负责人，2026-12-24）**单日令牌上限第一版不做**（裁定 D25）：额度只有企业/部门/成员三层的月度窗口。实测证据：网关窗口支持 `1d`、三层各有一条独立限流记录（窗口长度互不影响、各自计数），但产品上不需要单日这档额度，就不在网站侧另记一本「日账」。原型与接口里的 `dailyTokens` 已全部清掉。

## 待决

### 当前待拍板（实施文档 03 §14.2）

**没有待拍板项**：Q1–Q11 全部收口（Q3 → D29、Q5 → D30、Q6 → D31、Q8 → D32、Q9 → D33、Q10 → D27、Q11 → D28）。

### 原型遗留（代理提的，等负责人定）

- （骨架提）A-15 有两个文件（`a-15-documents.html` 列表、`a-15-document.html` 文档页），菜单里只有列表页一条。文档页从项目详情进，不需要单独菜单项——请项目与任务代理在 A-14/A-15 里自己串起来；如果需要菜单，得改 `layout.js` 的 `ETUDE_MENU`，那要负责人统一处理。
- （骨架提）普通成员直接输地址打开管理页时，面包屑仍显示「企业控制台 / 首页 / 首页」（页面内容是无权限提示）。要不要对 member 隐藏这条面包屑，等评审定；不影响功能。
- （已处理 2026-12-23）（骨架提）「我的」四页目前是占位页，但普通成员登录默认落在 `me/m-01-my-projects.html`。用量与资源代理做这四页时，注意成员身份下的顶栏企业名仍显示所属企业，这符合直觉，不用改。
- （骨架提）mock.js 里 `MOCK.policies.items` 只配了 5 个可配置策略项，如果企业策略页（A-12）需要更多条目，直接往数组里加，字段见 mock.js 头部注释；改 mock.js 前先看「多个代理同时干活时」的规矩。
- （已处理 2026-12-23）（负责人）成员页表格行偏高：已把 `app.css` 的 `table.tbl td` 内边距从 11px 改成 8px，成员页操作列改成固定 132px 宽、两行排布，行高从约 95 像素降到 59 到 63 像素，一屏能看 10 行。
- （已处理 2026-12-23 联调第二批）（负责人）跨页联动的公共机制（开通企业 → 企业列表、发起任务 → 用量数字）已落地，见下一条。
- （负责人，2026-12-23 联调第二批）按「page 之间要连起来」的要求，跨页联动落地：新增 `Etude.demo`（sessionStorage 存本次浏览新增的演示数据：企业、主管理员、项目、任务、模型调用用量），页面加载时由 `app.js` 统一并回 `MOCK`。业务数据本身仍然不落盘，关掉标签页就没了。
- （负责人）页面连通性两条规则：面包屑每一级可点（`layout.js` 的 `renderCrumb`），每页底部有「相关页面」条（`layout.js` 的 `RELATED` 表 + `renderRelated`），只显示当前身份能看的页面。页面之间不用回左侧菜单找路。
- （已处理 2026-12-23）（成员与组织提）`Etude.drawer` 的遮罩层在点击时会关闭抽屉，而抽屉内部按钮的点击会冒泡到遮罩，导致点抽屉里的任何按钮（如「停用」「轮换 Key」）抽屉立即关掉。我在 `a-02-members.html` 的抽屉节点上加了 `e.stopPropagation()` 局部规避；建议负责人在 `assets/app.js` 的 `Etude.drawer` 里改成 `ov.addEventListener('click', function (e) { if (e.target === ov) api.close(); })`，其他页面用抽屉就不必各自绕。
- （已处理 2026-12-23）（成员与组织提）`Etude.restrictOwner(el, msg)` 对 `<button>` 会设 `el.disabled = true`，原生禁用按钮不派发 click，导致提示永远弹不出来（与「非 owner 点了弹提示」的预期不符）。我在 A-06 里改用 `<a class="btn/link-btn" role="button">` 接 `restrictOwner` 规避；建议 `assets/app.js` 不对 BUTTON 设 disabled，改为 `aria-disabled` + 样式禁用，这样文档示例里的 `<button>` 也能弹出提示。
- （成员与组织提）A-04 成员详情的展示与操作代码在 `a-02-members.html` 抽屉段和 `a-04-member-detail.html` 各有一份（规则不允许新增公共文件），两处口径保持一致；建议后续抽成公共片段（如 `assets/member-detail.js`），避免改一边漏一边。
- （成员与组织提）A-05 部门：`MOCK.departments` 是平铺结构（没有 parentId），所以部门树只做到「企业 → 部门」两层，没有子部门 / 添加子部门；参照文档里的子部门要等 mock 增加 parentId 字段后再补。新建的部门在 `MOCK.usage.byDepartment` 里没有用量数据，已用按 0 处理，设置额度后只在本页内存可见。
- （成员与组织提）A-21 企业标识：`MOCK.enterprises` 没有标识/头像字段，我在页面里给企业对象临时加了内存字段 `mark`（默认取名称首字，不改 mock.js、刷新即恢复）。建议 `data/mock.js` 的 enterprises 增加 `mark` 字段，并把登录页、顶栏企业头像统一接上；目前保存后只同步更新本页顶栏的 `.ent-chip` 企业名。
- （成员与组织提）A-12 可配置策略项沿用 `MOCK.policies.items` 现有的 5 条（安装软件 / 读取剪贴板 / 访问外部网址 / 批量读取文件 / 写入系统目录），页面三档切换正常；如评审认为条目不够（例如要补网络访问、外发文件等），请负责人统一往 `mock.js` 里加，页面会按 `items` 数组自动渲染。
- （已作废 2026-12-23，裁定 D22 云端执行整体下线）（项目与任务提）流程 6 收尾联动「发起云端任务后用量页数字要变」：A-16「发起云端任务」只改页内内存（新任务 T-4011 的 `modelCalls` 等），A-19 用量页的 `MOCK.usage.today.calls / tokens`、`byMember[发起人]` 最后一天、`byModel[模型]` 对应日期应相应增加。当前业务数据跨页不保留、A-19 也是别的代理的页面，页内状态对但没有跨页联动；需要负责人在第 6 阶段统一加跨页机制，并定口径（新任务用量按 `modelCalls` 相加，还是按发起时估算）。
- （项目与任务提）A-15 两个文件共用 `data-page="A-15"`：`layout.js` 的 `renderCrumb` 先按编号命中菜单，命中后不再读 body 的 `data-crumb`，所以文档页（`a-15-document.html`）的面包屑固定显示「企业控制台 / 项目 / 文档」，无法显示具体文档名或「文档页」字样。本轮未改公共文件，文档名显示在页头标题和页面标题里；若要让面包屑区分文档页，建议 `layout.js` 支持 `data-crumb` 覆盖菜单面包屑（或追加后缀）。
- （已作废 2026-12-23，裁定 D22 云端执行整体下线，不再分本机/云端）（项目与任务提）`MOCK.tasks` 实际数据与注释口径不一致：`mock.js` 头部注释和 HANDOFF 速查写「本机 4 / 云端 6」，但数组里 T-4010（扫描本地文档并生成迁移清单）的 `runtime` 是 `'local'`，按实际数据统计是本机 5 / 云端 5。A-16 统计卡与表格按数组实际值展示（本机 5 · 云端 5），请负责人定口径：改注释/HANDOFF 文案，还是把 T-4010 改成 `'cloud'`。
- （用量与资源提）A-19 的「与网关的对账」：`MOCK.usage` 里没有网关回传 / 差异 / 对账时间这些字段。页面里「网关回传令牌」用了同一份用量汇总（差异 0、状态「已对平」），并在卡上注明「演示数据：网关回传取自同一份用量汇总，不单独造数」；对账时间是写的演示文案 `2026-12-23 10:00`。如果要演示「有差异 / 对账失败」，建议 `mock.js` 增加字段（例如 `MOCK.usage.reconciliation = { lastAt, gatewayTokens, diff, status, items }`），页面再接上。
- （已处理 2026-12-24）（用量与资源提）A-19 的模型维度没有单独额度：`mock.js` 只有部门月度额度（`MOCK.quotas`）和成员限流（`MOCK.rateLimits`），没有模型额度。三个维度的额度余额分别是：部门=月度额度余额，成员=月度令牌额度剩余（2026-12-24 起由「每日令牌额度」改成月度，口径同部门：上限减 30 天令牌合计），模型=只展示单价并注明「计入部门额度」、没有余额。若评审要求模型维度也有月度额度，需要先在 mock.js 定字段口径。
- （已作废 2026-12-23，A-18 待确认整页取消）（用量与资源提）M-02 任务里的「待确认」只读展示：数据来自 `MOCK.confirmations`（目前只有林知远的 C-1301 / 周柏文的 C-1302），但确认入口 A-18 在「企业控制台」（只对 owner/deputy 开放），普通成员看不到。所以 M-02 任务详情里列出了待确认动作、依据策略和说明，没有放确认按钮。真实产品里由谁在哪个入口确认（员工客户端还是控制台），请负责人定，第 6 阶段再串。
- （用量与资源提）`Etude.noPermission()` 的默认文案是「这一页只有主管理员和副管理员能看」，不适用于 `me/` 四页（它们只对普通成员开放）。我在 `me/` 四页里传了自定义 `{ title:'这是普通成员的页面', description:… }`，没改公共文件；其他页面如果有非管理员角色的无权限场景，也建议各自传文案，或由负责人给 `noPermission` 加一个角色参数。
- （用量与资源提）A-19 / A-10 的标签页加了 `?tab=` 深链（`admin/a-19-usage.html?tab=dept|model`、`admin/a-10-skills.html?tab=expert`），方便评审和截图直接打开某个维度；不传时默认第一个标签（按成员 / 技能）。这是页面内读取 URL 参数，不涉及公共文件，如评审不喜欢这种参数可在页面里去掉。
- （用量与资源提）A-19 在部门维度里加了「调整额度」弹窗（改 `MOCK.quotas[].tokenQuota` 内存并即时重算本页的余额与概览卡）；A-05 部门页也有调额度入口。两边都是各改内存、互不可见（符合跨页状态不保留口径），第 6 阶段如需统一到一处再定。
- （平台与策略提）P-03 企业详情没有展示部门结构：`MOCK.departments` 只覆盖 E-1001，E-1002 / E-1003 没有部门数据；页面按计划只展示基本信息、主管理员、成员数、用量和趋势，没有自己造部门数据（成员数用 `MOCK.help.entMembers(id).length`，三家企业 12/1/1 与 `memberCount` 一致）。若评审要平台后台看部门结构或开通企业时带部门，需要先补 mock 口径。附带：A-08 的部门额度和成员限流依赖 E-1001 的部门和 `MOCK.rateLimits`，演示账号 owner/deputy 固定 E-1001 不受影响，其他企业登录控制台时这两块会为空。
- （平台与策略提）流程 1 的跨页衔接：P-02 开通后在页内内存里新增 `MOCK.enterprises` 一条（E-1004、状态「刚开通」）和对应主管理员成员（role=owner、虚拟 Key 已开通），走完给成功页与「去登录」；按负责人定的「跨页状态不保留」，新企业和新管理员不会出现在企业列表/登录后的页面，点「去登录」是清掉平台会话跳 `login.html`，账号密码入口仍固定以演示主管理员（沈一舟 / E-1001）进首页。第 6 阶段如果要真正串起流程 1，需要负责人定登录页如何承接新开通企业。
- （已处理 2026-12-23）（平台与策略提）`assets/app.css` 的 `body { min-width: 1280px; }`：在 1280 宽视口且页面出现纵向滚动条时（例如 A-08 成员限流 12 条，骨架页在 1280×800 下也一样），自定义滚动条占 8px 后 `documentElement.scrollWidth` 会比 `clientWidth` 大 8px，可能产生极小的横向滚动；页面自身内容没有超宽。是否需要调整公共样式请负责人定，各代理未改 app.css。
- （平台与策略提）停用企业口径：P-01 / P-03 的「停用企业」只把 `ent.status` 改成「已停用」并刷新本页（操作按钮消失、统计卡变化），没有同步改成员 / 虚拟 Key 状态（E-1003 主管理员在 mock 里本身是「已停用」，页面按原数据展示）。第 6 阶段若要演示停用后成员不可登录、Key 失效，需要定是否联动 `MOCK.members` / `vkey`。

- （已处理 2026-12-23）（负责人，验收发现）M-03 我的用量：「我的额度与限流」里「每日令牌额度」显示原始值 `3,000,000 令牌`，同一页其他位置和 A-19 用的是 `300.0 万`，口径不统一，联调时统一成 `Etude.fmtTokens`。
- （已处理 2026-12-23）（负责人，验收发现）M-04 个人中心：身份信息里「手机号」后面的「更换」和「邮箱」后面的「换绑」被挤到下一行，联调时修排版。
- （负责人，验收发现）A-17 任务详情：失败任务的四步时间线里，「运行中」节点没有时间（显示「—」），因为 mock 里失败任务没有运行中时间戳。联调时决定是补 mock 字段还是在节点上不显示时间。
- （已作废 2026-12-23，裁定 D22）（负责人，验收发现）任务运行位置口径：计划第 6 节写「本机 4 个、云端 6 个」，`MOCK.tasks` 实际是本机 5 / 云端 5（T-4010 是 local）。A-16 按数组实际值显示「本机 5 · 云端 5」。改数据还是改文案，等拍板。
- （项目与任务提）用户 2026-12-23 提出「改造为 H5 在手机体验」，负责人未在本轮授权改公共文件，但用户直接要求上线，本代理为交付手机可用的线上版本，已改了三处公共文件，请负责人复核：`assets/app.css` 末尾追加 `@media (max-width: 820px)` 移动端断点（放开 `min-width`、侧栏改抽屉 + 顶栏汉堡、`.kv-grid/.stat-grid/.form-grid/.roster` 变 1~2 列、`.tbl-wrap` 允许横向滚动且 `table.tbl { min-width: 680px }`、`.modal/.drawer` 全屏宽、`.tabs-bar` 可横滑、单元格姓名不折行）；`assets/layout.js` 加汉堡按钮 + 遮罩（`body.nav-open`），并把「原型根目录」识别从按 `prototype/` 字样改成按 `assets/*.js` 自身地址推算（部署在域名根路径、部署在子路径、file:// 本地打开都能算对）；`assets/app.js` 的 `Etude.go` 改用 `window.EtudeLayout.rootPrefix()`。桌面 1280 表现未变（15 个页面线上回归 scrollWidth ≤ 1280、无 JS 报错）。已部署到 https://qvwx8q8a9cgcf.space.mcode.cn （公网可访问，内容只有假数据）。仍待负责人定的：① 移动端断点是否保留为正式范围（目前按「原型附加能力」处理，未写进计划第 10 节「不做：移动端和窄屏适配」）；② 表格在手机上是「卡片内横向滚动」，如果评审要求「一行一卡」需要再改公共表格渲染；③ 线上地址是否长期保留。
- （项目与任务提）本地用手机看的方式：`cd etude && python3 -m http.server 8080`，手机同 Wi-Fi 开 `http://<Mac IP>:8080/prototype/index.html`（URL 必须保留 `/prototype/`；本轮已把根目录识别改成不依赖该前缀，但用原方式最稳）。

## 工作记录

每个代理一节，写做了什么、自测结果、留下的问题。

### 骨架

2026-12-23，阶段 1。

**做了什么**

- 目录和公共文件：`index.html`（入口跳转）、`login.html`（L-01）、`_components.html`（组件示例页，十个组件都有可运行示例和用法说明）、`assets/app.css`（全部样式，设计变量集中在 `:root`）、`assets/layout.js`（会话 + ETUDE_MENU 菜单 + 左侧导航/顶栏/面包屑 + 身份切换）、`assets/app.js`（window.Etude，表格/弹窗/抽屉/标签页/策略卡片/名单选择器/校验/图表/空状态等工具函数）、`data/mock.js`（全部假数据，字段说明在文件头注释）。
- 三个示范页：`admin/a-01-home.html`（企业信息、成员数 12、项目数 4、今日模型调用、30 天趋势图、四步指引）、`admin/a-02-members.html`（搜索、部门/状态/角色筛选、行内停用/启用/完成停用/轮换 Key/调整部门、行点击开详情抽屉、添加成员弹窗含手动添加和批量导入两个标签）。
- 其余 25 个页面全部生成了占位页（`data-stub="true"`），从菜单都能点进去，没有死链。
- 页面状态表里 L-01、A-01、A-02、A-03 改为待验收，阶段 1 改为待验收；「写页面的规矩」一节已补全（页面模板、函数清单、假数据字段、身份判断）。

**自测**（Chrome 无界面截图，1280 宽，`--user-data-dir=/tmp/etude-chrome-foundation`）

- 截了：登录页、owner 首页、owner 成员页、owner 组件示例页整页、A-11 占位页、platform 平台后台、deputy 首页、member 打开首页（无权限提示）、member 的「我的项目」、index.html 有会话跳转、清会话后进登录页、添加成员弹窗、确认弹窗+抽屉、`?identity=` 的身份提示 toast。逐张看过：布局无错位、无横向滚动条、菜单随身份变化正确、首页成员数 12 与成员页「共 12 条」一致、部门人数 5+4+3=12。
- 修过的问题：主管理员行不再显示「停用」按钮（原来点了只弹提示，不如不显示）；`layout.js` 支持 `?identity=` 深链（也方便后面代理带身份截图）。

**留下的问题**

- 表格分页只有页码和上/下页，没有「每页 N 条」选择器，目前没人要，等评审。
- toast 在无界面截图的 `--virtual-time-budget` 大于 2.6 秒时会自动消失，截图验 toast 要把 budget 压到 1500 左右。
- 成员页第 2 页（曹铭轩、吴倩文）的行内按钮和第 1 页走同一段代码，没单独截图，但状态分支（停用中/已停用/Key 已停用）的渲染逻辑在组件示例页验证过配色映射。
- mock.js 里 E-1002/E-1003 没有部门数据（`MOCK.help.entDepts` 对它们返回空数组），平台后台的企业详情如果要展示部门结构，需要负责人定口径。

### 成员与组织

2026-12-23，阶段 3~5（成员与组织六个页面）。

**做了什么**

- A-04 成员详情：`admin/a-04-member-detail.html` 独立页（`?memberId=M-1002` 指定成员，不带取当前企业第一个成员；右上角可切换成员、返回成员列表）与 `admin/a-02-members.html` 的点行抽屉共用同一套内容：基本信息（编号/账号/部门/角色/邮箱/手机/来源/加入时间/最近登录）、虚拟 Key（状态、Key 名、创建/轮换/过期、三种状态提示）、近 30 天用量（调用次数、总令牌、日均、趋势图、分模型明细）、所属项目（负责人/成员/只读）。可执行操作与成员页行内一致：停用、完成停用、启用、轮换 Key、调整部门；抽屉里操作后抽屉内容和成员表同步刷新，另有「在独立页打开」入口。只改了 a-02 的抽屉样式与抽屉函数，未改成员页其他部分。
- A-05 部门：左侧部门树（企业 → 3 个部门，带人数与选中高亮），右侧部门信息（负责人/人数/建立时间/编号）、部门额度（用 `MOCK.quotas` 的 `usedTokens / tokenQuota` 画进度条、剩余、周期，可调整额度；无额度部门可设置额度）、部门成员表（点行跳 A-04 详情）。新建/编辑/删除部门（重名校验；有成员的部门不能删，空部门删除时一并移除额度）。
- A-06 管理员：主管理员一张卡（只读，说明不可停用、更换走平台）；副管理员列表 `Etude.table`，可从状态正常的普通成员里任命、可撤销（二次确认）。任命与撤销按钮都经 `Etude.restrictOwner(el, '只有主管理员能任命')` 包住；另加主管理员/副管理员权限说明卡。
- A-07 登录与同步：账号密码/企业微信/飞书三个开关（至少保留一种登录方式，关最后一种会拦下并提示）；企业微信、飞书的组织架构同步卡片（同步开关、同步范围、频率、最近同步、配置弹窗、「立即同步」模拟：写回 `sync.lastSyncAt` 并向 `MOCK.syncLogs` 头部插一条记录）；同步记录 `Etude.table`（来源/结果筛选、搜索、分页）。
- A-12 企业策略：策略执行规则（本机任务挂起等确认、云端任务直接结束、禁止不执行 + mock 规则原文）；固定项始终需确认（4 条）/ 始终禁止（3 条）只读展示；可配置项 5 条按「禁止 / 需确认 / 允许」三档切换并即时更新统计，只改内存。
- A-21 企业设置：企业横幅卡（标识、名称、状态、编号、主管理员、开通时间）、可编辑企业名称（必填、最多 80 字）与标识（1~4 字，默认名称首字）、实时预览、保存/重置（保存校验+提示、同步更新顶栏企业名）、只读基础信息（8 项）。
- 六页均按 `owner` + `deputy` 守卫（照 a-01 写法），普通成员打开显示无权限；成员数据统一走 `MOCK.help.entMembers(Etude.session().enterpriseId)`，只改内存、不写 localStorage 业务数据；样式与脚本都写在各页文件内，未动公共文件。

**自测**（Chrome 无界面 CLI 截图 + CDP 脚本驱动点击；`--user-data-dir=/tmp/etude-chrome-org`，1280×1800，脚本在 /tmp 未进项目）

- 命令行截图并逐张看过：A-04 独立页（默认沈一舟、`?memberId=M-1002` 顾晓岚、`?identity=member` 无权限）、A-05 主管理员、A-06 主管理员、A-07 主管理员、A-12 主管理员、A-21 主管理员。
- CDP 交互自测（结果逐条符合预期）：A-04 M-1012「停用中」显示完成停用/启用/轮换 Key/调整部门且用量为 0，轮换 Key 确认后 `rotatedAt` 更新，member 身份无权限；A-02 抽屉打开含四段+三操作，抽屉内停用→确认后成员/Key 变「停用中」、抽屉按钮变为完成停用/启用/轮换 Key/调整部门、表格行同步；A-05 部门人数 5+4+3=12、切产品部 4 行、新建「运营部」、重名拦截、有成员部门删除被拦并 toast、空部门删除并清额度、额度调整为 8000 万令牌、member 无权限；A-06 任命林知远→副管理员 3 人、撤销→2 人，deputy 身份下任命/撤销按钮均 `is-disabled` 且点击弹「只有主管理员能任命」且不弹确认框；A-07 关到最后一种被拦并提示、立即同步后 7 条记录且最近同步更新为 2026-12-23 10:05、配置弹窗回显正确、deputy 可用 / member 无权限；A-12 切「允许」后统计 1/2/2 且 toast，固定项 4+3 条，规则含本机挂起、云端直接结束，member 无权限；A-21 空名校验、保存后内存名称/标识更新、顶栏企业名同步为「星云智造科技」、deputy 可用 / member 无权限。
- 六页 1280 宽 `scrollWidth == clientWidth == 1280`，无横向滚动条；加载期间 `Runtime.exceptionThrown` 与 `console.error` 均为空。
- 过程中发现并修掉：`Etude.drawer` 内部点击冒泡到遮罩会把抽屉关掉（页面内 `stopPropagation` 局部规避，已写「待决」）；`Etude.restrictOwner` 对原生 `<button>` 设 disabled 导致点击提示弹不出（A-06 改用 `<a role="button">`，已写「待决」）；A-04 页头「切换成员」被挤压换行（加 nowrap）；A-05 部门成员表最右列被裁切（去掉姓名下的邮箱、收窄列宽并 nowrap）。

**留下的问题**

- 公共组件两处问题（见「待决」）：`Etude.drawer` 内部点击关闭抽屉、`Etude.restrictOwner` 对 `<button>` 不触发提示；目前都只在页面内局部规避，等负责人统一在 `assets/app.js` 修。
- A-04 详情代码在 a-02 抽屉与 a-04 独立页各一份（规则不允许新建公共文件），后续抽公共片段时注意两边同步。
- A-05 部门是平铺结构，无子部门；新建部门无历史用量（已用按 0）；调额度只改 `MOCK.quotas` 内存。
- A-21 企业标识是页面内临时加的 `ent.mark` 内存字段，未落进 mock.js 数据模型；刷新即恢复初始名称/标识。
- A-07 的「立即同步」是模拟（写同步记录、更新时间），没有真实拉取；关闭登录方式与同步开关也只在内存。
- 未验证的：其它身份（platform）直接打开这六页的界面表现，只按 `owner`/`deputy`/`member` 三种相关身份截图与测过；A-04 无 `memberId` 且企业无成员的空状态只写了代码未造数据截图。

### 平台与策略

2026-12-23，阶段 3（平台后台 3 页 + 模型 / 功能开关 / 日志 3 页；platform/ 三页只对 platform 守卫，A-08/A-11/A-20 守卫 owner+deputy；只改内存，未动公共文件）。

**做了什么**

- P-01 企业列表：3 张统计卡（企业总数 / 服务中 / 已停用）+ `Etude.table`（搜索企业名称/主管理员、按状态筛选）；列为企业名称与编号、主管理员与账号、成员数（取 `MOCK.help.entMembers(id).length`）、状态、开通时间；操作「查看」带 `?id=` 跳 P-03，「停用」二次确认后只改内存 `ent.status`、重画统计卡与表格（已停用行不再出现停用按钮）；点行也可查看；右上角「开通企业」跳 P-02。
- P-02 开通企业：两步（1 填写企业信息：企业名称必填≥2 字、备注选填；2 指定主管理员：姓名/账号/邮箱必填，账号规则同成员页、邮箱查格式），步骤条 + 上一步/修改企业信息保留已填内容，均用 `Etude.validateForm`。完成开通在当前页内存新增企业（E-1004、状态「刚开通」）和主管理员成员（role=owner、虚拟 Key 已开通），校验账号全局不重复；成功页列出企业编号/管理员/邮箱，提供「返回企业列表」「去登录」（清平台会话跳 `login.html`）。
- P-03 企业详情：读 `?id=`（不带默认 E-1001，不存在给空状态 + 返回列表）；基本信息（编号/状态/开通时间/成员数/备注）、4 张统计卡（成员数按正常/停用中/已停用分别提示、近 30 天调用/令牌、今日调用较昨日）、主管理员卡片 + 更换主管理员弹窗（账号命中本企业成员则直接升为主管理员并把原主管理员降为副管理员；不存在则新建主管理员成员；账号与当前相同或已被其他企业占用会拦住）、用量趋势图（E-1001 用 `MOCK.usage.byMember` 按企业成员汇总，E-1002/E-1003 无数据时显示「还没有产生模型调用」）、停用企业确认弹窗（只改 `ent.status`，已停用不显示按钮）。
- A-08 模型：模型列表（厂商、模型、上下文长度、单价、可见范围摘要、启用/未启用；搜索名称/编号）；「设置可见范围」弹窗用分段按钮切「全部成员可用 / 仅指定部门或成员」，名单用 `Etude.rosterPicker`（部门/成员，默认带出 whitelist 初始值，whitelist 未选名单不让保存）；部门额度表（`MOCK.quotas`，已用、额度、进度条与百分比，可调额度，不能低于本月已用）；成员限流表（`Etude.table`，按 `MOCK.rateLimits` 显示每分钟请求数与单日令牌上限，可调整，校验正整数），共 12 人分页。
- A-11 功能开关：顶部策略统计条（四种策略各几个 + 默认禁止提示），8 个功能卡片（名称/编号/说明/策略标签/名单摘要：部门用 folder chip、成员用 user chip/更新时间/配置策略）；「配置策略」弹窗内用 `Etude.policyCard` 四选一 + 内嵌 `Etude.rosterPicker`，保存时 whitelist/blacklist 必须至少选一项，保存后写回 `policy / roster / updatedAt` 并重画统计条与卡片（all/none 时 roster 置 null）。
- A-20 日志：类型标签页（全部/登录/配置变更/模型调用/工具调用，带随时间和成员筛选变化的计数）；时间快捷档（全部时间/今天/近 2 天/近 3 天，按 `MOCK.FIXED_TODAY` 计算）、成员下拉（从日志里实际出现的 actorId 生成，含平台名展示）；表格列为时间/类型/成员/动作/对象/结果/操作（搜索动作/对象/详情/IP，分页 10 条）；点行或「查看详情」开日志详情抽屉（全部字段）；「导出」按当前筛选（含搜索）结果给出持久成功提示条 + toast，没有可导出记录时 warning 提示；「重置筛选」清掉类型/时间/成员与搜索。

**自测**

- 截图（Chrome 无界面，1280 宽，`--user-data-dir=/tmp/etude-chrome-platform`，逐张读过）：
  - P-01 platform 列表、P-01 owner 无权限、P-01 停用确认弹窗；
  - P-02 platform 第一步、第二步、成功页、点「去登录」后的登录页；
  - P-03 platform E-1001（含趋势）、E-1002（刚开通无用量）、E-1003（已停用，已重截确认成员提示为「正常 0 · 已停用 1」）、更换主管理员弹窗；
  - A-08 owner 整页（2200 高截全）、member 无权限、可见范围弹窗、调整额度弹窗、调整限流弹窗；
  - A-11 owner、deputy、F-1103 配置策略弹窗；
  - A-20 owner、member 无权限、详情抽屉、筛选（配置变更 + 顾晓岚 + 近 3 天）后导出。
- 交互自测（临时副本放 `/tmp/etude-platform-proto/`、软链公共 assets/data，不落项目文件；Chrome `--dump-dom` 读结果，全过）：
  - P-01 停用 E-1001 → 确认弹窗出现、状态变「已停用」、停用按钮消失、统计卡 3/1/2、toast 正确；
  - P-02 空表提交报「企业名称不能为空」、第二步回显企业名、邮箱格式错误拦住、成功后 `MOCK.enterprises` 3→4（E-1004 刚开通）、新 owner 成员 role=owner/Key 已开通、成功页含名称与账号；点「去登录」页面落到 `login.html` 并显示登录卡片（截图确认）；
  - P-03 更换为已有成员顾晓岚 → M-1002 owner、M-1001 deputy、成员数不变 14、页面主管理员卡片同步；E-1002 新建主管理员赵新 → 原 M-2001 降 deputy、E-1002 成员 2 人、新成员 Key 名 bf-E1002-M3002；同账号/其他企业账号（shenyizhou、weiziqian）均弹提示且弹窗不关；E-1002 停用 → 状态「已停用」、按钮消失；不存在 id → 空状态；
  - A-08 海芯-2 可见范围增加产品部 → `visible` 部门 D-1001/D-1002 + 成员 M-1004、单元格显示「仅名单内（3）」；额度先输 100（万）被拦且额度不变，改 7000 万后 Q-1001=70,000,000、表格显示 7,000 万 / 13%；林知远限流改 30 次/分钟、400 万 → RL 数据与表格同步；member 打开无权限；
  - A-11 F-1103 初始 active=whitelist、已选研发部+林知远；F-1101 切仅名单内不选名单保存被拦（policy 仍「允许所有成员」），选产品部+林知远保存后 policy/roster/updatedAt 正确、卡片出现两个 chip、统计条 1/2/2/3；F-1103 改禁止后 roster=null；member 打开无权限；
  - A-20 默认 50 条，类型计数 12/10/18/10；配置变更 10 条；加成员顾晓岚 6 条且页签计数随之变 8/2/6/0/0；再加近 3 天 4 条（与脚本按 MOCK.logs 预期一致）；导出提示「已导出 4 条日志到 etude-logs-20261223.csv」+ toast；点行/点「查看详情」均打开抽屉含动作与 IP；重置后回 50 条、成员下拉清空。
- 静态自检：6 个文件无 `type="module"` / `import` / `fetch(` / 外链 / 品牌词 / localStorage / sessionStorage；脚本顺序 mock→layout→app；图标名均在 `Etude.icon` 支持列表内；1280 宽下页面自身内容无超宽（app.css `body min-width:1280px` 在出现纵向滚动条时多 8px 的情况已写进「待决」）。

**修过的问题**

- P-03 成员数提示原来把非正常状态都算成「停用中」，E-1003（1 人已停用）显示不对，改为分别统计正常 / 停用中 / 已停用。
- P-03 更换主管理员补了其他企业账号占用拦截，避免在 E-1001 下新建出与 E-1002 重复的账号。

**留下的问题**

- 详见「待决」里 4 条（平台与策略提）：P-03 不展示部门结构（E-1002/E-1003 无部门数据）、流程 1 开通后的跨页衔接、app.css min-width 在 1280 + 纵向滚动条时多 8px、停用企业是否联动成员/Key。
- 自测未覆盖：P-03 更换主管理员后旧主管理员在「成员」等其他页面的表现（跨页不保留，未测也不会有持久影响）；A-08 成员限流第 2 页（曹铭轩、吴倩文）的操作按钮只由同一段代码渲染，未逐一点击；各页弹窗的 ESC/点遮罩关闭、表单回车提交未单独验证（依赖公共 modal 组件）；真实浏览器（非无界面）滚动条下 8px 横向滚动的肉眼表现未实测。

### 项目与任务

2026-12-23，阶段 3（项目与任务六个页面，A-15 两个文件；7 个页面都按 `owner` + `deputy` 守卫，只改内存、未动公共文件）。

**做了什么**

- A-13 项目（`admin/a-13-projects.html`）：`Etude.table` 列表，列为名称（含说明与挂靠部门）、负责人、成员数（总数 + 成员/只读拆分）、文档数、最近任务（最新任务的标题 + 状态 + 时间 + 运行位置）；数据全部用 `MOCK.projects` 与 `MOCK.help.projectDocs / projectTasks / projectMemberIds`。点行或「查看详情」进 A-14。右上角「新建项目」弹窗：项目名称（必填校验）、挂靠部门、一句话说明、负责人下拉、成员与只读两个 `Etude.rosterPicker`（选部门自动展开成当前企业正常成员，保存时排除负责人、成员优先于只读）。新建项目 P-2005 起，只改内存，列表即时更新。
- A-14 项目详情（`admin/a-14-project-detail.html`）：`?projectId=` 指定项目，不带取第一个，找不到也回落第一个；顶部概览卡（负责人、项目成员、文档、任务）+ `Etude.tabs` 三个标签：成员与角色（负责人 / 成员 / 只读三组）、文档（表格：类型、最近编辑、写锁、Agent 写入块，点行或「打开」进 A-15 文档页）、任务（表格：运行位置、状态、模型，点行进 A-17；工具栏「发起云端任务」带 `?projectId=...&new=1` 跳 A-16 并自动打开弹窗）。页头有「文档列表」「发起云端任务」入口。
- A-15 文档列表（`admin/a-15-documents.html`）：在线文档（11 份）与 Office 文件（7 份）分两张卡、各一个 `Etude.table`；在线文档展示所属项目、最近编辑、更新时间、写锁（Agent 写入中 / 成员编辑中 / 未锁定）、Agent 写入块数；Office 文件展示类型、只存不编辑。点行进文档页。
- A-15 文档页（`admin/a-15-document.html`）：`?docId=` 指定，不带默认 DOC-3001（Agent 正在写入）；与列表共用 `data-page="A-15"`，面包屑显示「企业控制台 / 项目 / 文档」，文档名在页头标题。在线文档：左侧编辑区（示意正文，Agent 写入的块高亮并标「Agent 写入」，按 `agentBlocks` 显示 1~3 块示例 + 总块数）、右侧写锁状态 / 正在编辑的人 / Agent 写入的块三张卡；未锁定时「开始编辑」→ 内存里置 `lockedBy='member'`、`updatedBy` 为当前登录成员、`updatedAt` 为 `2026-12-23 10:20`，正文变 `contenteditable` 可改，可「保存（演示）」「结束编辑」释放写锁；Agent 写入中时编辑按钮禁用。Office 文件展示文件占位预览和「只存不编辑」说明，不渲染编辑区、无写锁；「下载（演示）」只弹 toast。
- A-16 任务（`admin/a-16-tasks.html`）：4 张统计卡（全部任务 / 运行中含启动中 / 失败 / 待确认，均按当前数据算）+ `Etude.table`（搜索标题，筛选运行位置本机/云端、状态启动中/运行中/完成/失败/待确认），列为任务标题（含编号与项目）、发起人、运行位置、模型、状态、创建时间与时长；点行或「查看详情」进 A-17。`?projectId=` 时只显示该项目任务并出现提示条与「查看全部任务」；`?new=1` 自动打开弹窗。「发起云端任务」弹窗：标题必填、所属项目、发起人、启用中的模型，运行位置固定云端；保存后生成 T-4011 起的云任务（启动中、1 条 start 事件、空工具/模型调用）并置顶，统计卡与表格即时更新（第 1 页显示 10 行、共 11 条有分页）。
- A-17 任务详情（`admin/a-17-task-detail.html`）：`?taskId=` 指定，不带默认 T-4005（云端、启动中，用于演示流转）；找不到时顶部有说明条并回落 T-4005。内容：概览 kv、四步状态时间线（已发起 / 启动 / 运行中 / 结束，按状态着色）、会话事件流（时间、类型标签、文案，按 start/plan/tool/model/write/end 配色，结束节点跟随任务结果变红/黄/绿）、工具调用表、每次模型调用的用量（4 个汇总盒 + 逐次明细表 + 合计行）；失败态红色提示条写明 `failureReason` 与「由员工重新发起」，待确认态黄色提示条 + 「关联的待确认事项」卡并可跳 A-18。页内演示按钮：启动中 →「演示：进入运行中」（状态置运行中、追加 2 条事件 / 1 次 doc.read 工具调用 / 1 次 6,400+1,200 的模型调用），运行中 →「演示：执行失败」（置失败、写失败原因、结束时间与结束事件、追加结束事件），失败 →「演示：由员工重新发起」（重置为启动中并清空演示追加的调用）；只改页内 `MOCK` 内存，刷新恢复。
- A-18 待确认事项（`admin/a-18-confirmations.html`）：3 张统计卡（全部 / 待确认 / 已确认）+ `Etude.table`（操作 + 编号 + 产生时间、所属云端任务、待确认员工、依据策略、状态、操作），点行进对应任务详情；待确认行有「确认」按钮，点后 `Etude.confirm` 二次确认（标题、`detail`、依据策略与员工），确认后 `status='已确认'`，统计卡和表格即时更新、按钮变为「已确认」；只改内存。
- 页间用 `Etude.go` 串起流程 6 的前半段：A-13 新建/查看 → A-14 打开文档/任务 → A-15 文档页 → A-16 发起云端任务 → A-17 演示启动中→运行中→失败。新建项目/新建任务跨页不保留（按负责人口径），A-17 对不存在的 `taskId` 会说明并回落 T-4005。

**自测**

- 无界面 Chrome 截图（`--user-data-dir=/tmp/etude-chrome-project`，1280×1800）逐张看过：A-13 默认 + `?identity=member`；A-14 默认 + member；A-15 文档列表默认 + member；A-15 文档页默认 DOC-3001 + member + DOC-3003 Office 最终版；A-16 默认 + member；A-17 默认（T-4005 启动中）+ `?taskId=T-4007` 失败态 + member；A-18 默认 + member。均无横向滚动条（`scrollWidth = 1280`）、无错位；数字核对：项目 4 条（文档 4/5/4/5 共 18、成员 4/4/3/4、最近任务与状态）、文档在线 11 + Office 7 = 18、任务 10 条（启动中 1 / 运行中 3 / 完成 2 / 失败 2 / 待确认 2）、T-4007 用量 51,500 / 7,300 / 58,800、T-4008 关联待确认事项正确。
- CDP 脚本驱动真实点击自测（脚本在 /tmp，未进项目）76 项全过：A-13 空名校验拦住、新建项目 P-2005 负责人 M-1005 / 成员展开 D-1001 且排除负责人 / 只读 M-1006、表格变 5 行；A-14 三个标签行数 4 人 / 4 文档 / 3 任务、无参默认 P-2001、点文档行进 DOC-3001；A-15 列表 11 + 7 行、点行进文档页；文档页 DOC-3002 开始编辑→写锁为 member / 正文可编辑 / 保存可用→结束编辑释放写锁，DOC-3003 无编辑区；A-16 筛选云端+失败 = 1 行（T-4007）、空标题被拦、发起后 T-4011 云端启动中置顶且共 11 条、`?projectId=P-2001` 只显 3 条、`?projectId=P-2003&new=1` 自动开弹窗并预选；A-17 T-4005 启动中→运行中（工具 1/模型 1、用量 7,600、时间线第 3 步进行中）→失败（原因 + 由员工重新发起、末端红点、4 条事件、用量仍 7,600）→重新发起回到启动中且清空；T-4004、T-4008、T-4001 的失败/待确认/完成态与合计 41,300 正确；`?taskId=T-4011` 有说明条回落 T-4005；A-18 确认弹窗取消不变、确认后 C-1301 已确认、统计 2/1/1、C-1302 仍可确认。另用脚本扫了 17 个页面/参数组合（含 member、无效 projectId/docId/taskId、deputy）：`Runtime.exceptionThrown` 与 `console.error` 为空，`scrollWidth` 均 1280。
- 额外看过的中间态截图：A-13 新建弹窗（两个名单选择器完整显示）、A-16 发起弹窗、A-14 文档/任务标签、A-15 DOC-3002 编辑中、A-17 运行中 / 演示失败 / 待确认 T-4008、A-18 确认弹窗与确认后、A-16 新建后分页。
- 修过的问题：A-15 文档页写锁状态卡删掉了重复且配色不对的 badge（状态已由页头标签展示）；Office 文件的「正在编辑的人」页脚从不恰当的「可编辑」改为说明 Office 不支持在线编辑；A-13 清掉未用样式和变量。

**留下的问题**

- 已写进「待决」三条（均以「（项目与任务提）」开头）：流程 6 发起任务 → A-19 用量数字联动的跨页机制与口径；A-15 文档页面包屑无法用 `data-crumb` 区分（`layout.js` 命中菜单后不读 `data-crumb`）；`MOCK.tasks` 实际本机 5 / 云端 5 与注释「本机 4 / 云端 6」不一致（页面按实际数据算）。
- 未验证的：正文 `contenteditable` 只验证了属性和编辑/保存/结束按钮逻辑，没有模拟真实键盘输入；`platform` 身份直接打开这 7 页未截图（守卫写法与 member 相同，会走无权限分支）；新建任务在 A-16 点行进 A-17 时新任务不跨页保留，会显示「没有找到任务 T-401n」说明条并回落 T-4005，这符合当前跨页约定。

**追加：H5（手机）适配与上线（2026-12-23 晚，用户要求）**

- 做了什么：为了让用户能在手机上体验，按用户要求改了三处公共文件并上线，详见上面「待决」里 `（项目与任务提）用户 2026-12-23 提出「改造为 H5 在手机体验」` 那条。`assets/app.css` 末尾追加移动端断点；`assets/layout.js` 加汉堡按钮 + 遮罩 + 根目录识别改造；`assets/app.js` 的 `Etude.go` 改用 `window.EtudeLayout.rootPrefix()`；自己这 7 个页面各补了一小段 `@media`（A-13 名单列表高度、A-14 角色组头部换行、A-15 文档页单列、A-16 范围提示换行、A-17 时间线竖排与事件流单列）。
- 自测：① 根路径部署 vs 子路径部署各跑一遍跳转（本地 http.server 模拟），根路径本来就通（我上一轮说“根路径会 404”是错的，实测浏览器会把多出的 `../` 夹在根上），子路径原来会跳错、改造后两种都正确；② 手机 390×844 逐页 10 个页面：`scrollWidth = 390`（无横向溢出）、无 JS 报错、汉堡能开合导航、点遮罩能关、表格在卡片内横向滚动（实测表格宽 680px、容器 364px）；③ 桌面 1280 回归：15 个页面（含其他代理的 A-02/A-05/A-08/A-10/A-19/A-20、me/、platform/）scrollWidth ≤ 1280、无 JS 报错，截图看过 A-13、A-19 与改造前一致；④ 线上地址实测：入口跳登录页、点菜单到成员页、点行进项目详情、手机任务页抽屉正常。
- 留下的问题：见「待决」里那条的三个待定点（移动端断点是否算正式范围、表格在手机上是横滑还是一行一卡、线上地址是否长期保留）。另外手机端表格是「卡片内横向滚动」，行内操作按钮在屏幕外，需要横滑才能点到，评审如果觉得别扭，再决定要不要做卡片式表格。

### 用量与资源

2026-12-23，阶段 4~5（A-19、A-09、A-10、「我的」M-01~M-04，共 7 页）。

**做了什么**

- A-19 用量（`admin/a-19-usage.html`）：概览四张统计卡（近 30 天调用 5,461 次 / 近 30 天令牌 1686.6 万（16,866,408）/ 今日调用 300 次（较昨日 -2%，与首页同口径）/ 部门额度余额 1.08 亿）；全企业 30 天趋势图（`Etude.trendChart`，调用次数 / 令牌数可切换，把 `byMember` 逐日相加，与首页同口径）；「与模型网关的对账」卡（网关回传 / 成员 / 部门 / 模型四个口径令牌并列、差异 0、已对平）；三个维度标签页（`?tab=dept|model` 深链）：按成员 12 人（`Etude.table`，部门筛选、姓名搜索、`Etude.sparkline` 走势、今日用量、每日令牌额度与剩余；点行或「明细」开成员用量抽屉：30 天令牌趋势 + 按模型分布，取 `usage.detail`）、按部门 3 个（用量占比、走势、月度额度 / 已用 / 余额 / 使用率条、可「调整额度」弹窗改 `MOCK.quotas` 内存并即时重算概览卡）、按模型 6 个（占比、走势、单价、注明不单独设额度、计入部门额度）。每个维度上方写明合计并与其余维度对齐。**数字全部直接取 `MOCK.usage.byMember / byDepartment / byModel / today / yesterday / detail`，没有另算第二套口径。**
- A-09 知识库（`admin/a-09-knowledge.html`）：列表（名称、文档数、检索参数两行：切片 / 召回 + 相似度阈值、可见范围 badge + 名单摘要、更新时间）、按名称搜索；新建 / 编辑弹窗（名称必填、切片大小 100~2000、Top K 1~20、阈值 0~1 校验；可见范围用 `Etude.policyCard` 四选一 + 内嵌 `Etude.rosterPicker` 选到部门和成员，名单策略必须至少选一项）；点行开详情抽屉（参数、可见范围 chips、检索参数说明，可直达编辑）；删除二次确认。
- A-10 技能与专家（`admin/a-10-skills.html`）：标签页「技能（6）/ 专家（3）」（`?tab=expert` 深链），每张表列出名称、说明、下发策略（badge + 名单摘要）、更新时间；「配置下发」弹窗用 `Etude.policyCard` + `rosterPicker` 配 `delivery.mode` 与名单（all/whitelist/blacklist/none，名单策略必须至少选一项），弹窗和详情抽屉里写明「黑名单优先」规则；点行开详情抽屉（可直达配置下发）。
- M-01 我的项目（`me/m-01-my-projects.html`）：按会话 userId 过滤（林知远 M-1004 → 2 个项目：官网改版负责人、客户数据看板成员，只读 0）；3 张统计卡 + 表格（我的角色 badge、负责人、挂靠部门、文档 / 任务数、状态、建立时间；按角色筛选 + 搜索）；点行 / 查看开只读抽屉（项目信息、文档列表、任务列表并标「我发起」）。
- M-02 我的任务（`me/m-02-my-tasks.html`）：林知远发起的 2 个任务（T-4008 云端待确认、T-4001 本机完成）；统计卡（我发起的 / 已完成 / 待确认）+ 表格（状态、运行位置筛选 + 搜索）；详情抽屉：待确认提示（取 `MOCK.confirmations` 的动作 / 依据策略 / 说明）、基本信息、会话事件流时间线、工具调用与模型调用明细。
- M-03 我的用量（`me/m-03-my-usage.html`）：林知远（M-1004）近 30 天 742 次 / 2,280,239 令牌（228.0 万），今日 40 次 14.4 万令牌；四张统计卡（含每日令牌剩余 285.6 万）、30 天趋势图（调用 / 令牌切换）、按模型分布表（从 `MOCK.usage.detail['M-1004']` 取，6 个模型逐项与合计 742 / 2,280,239 对得上，与 A-19 成员维度「林知远」行一致）、「我的额度与限流」卡（`MOCK.rateLimits`：每日 3,000,000 令牌、每分钟 10 次、今日使用率 4.8%）。
- M-04 个人中心（`me/m-04-profile.html`）：身份信息（头像、企业 / 部门 / 角色、12 项 kv：姓名、成员编号、登录账号、来源、邮箱、手机号、所属企业、部门、企业角色、成员状态、加入时间、最近登录）+ 登录信息（账号密码 / 企业微信 / 飞书三行，启用状态取 `MOCK.loginMethods`，绑定来源取 `member.source`，未启用的方式按钮置灰）；可操作：改手机号、换绑邮箱（校验后只改 `member` 内存字段并重画）、修改密码（当前 / 新 / 确认校验，新密码至少 8 位、不能与原密码相同、两次一致）、企业微信「重新授权」弹演示提示。
- 权限守卫：A-19 / A-09 / A-10 用 `owner` + `deputy`；`me/` 四页只放行 `member`（无权限卡传了自定义文案，原因见「待决」）。只在 `prototype/` 内写这 7 个文件，公共文件、mock、别人的页面都没动；没写业务数据到 localStorage；样式全部写在各页自己的 `<style>` 里。

**自测**（Chrome 无界面截图 1280 宽，`--user-data-dir=/tmp/etude-chrome-usage`；弹窗 / 抽屉 / 保存用 /tmp 副本注入点击脚本触发，脚本没进项目）

- 截图并逐张看过：A-19 owner 整页（成员维度 12 行 + 「共 12 条」）、`?tab=dept`、`?tab=model`、成员明细抽屉（林知远）、调整额度弹窗、member 打开（无权限）；A-09 owner 列表、编辑弹窗（策略卡片 + 名单选择器回显研发部 / 苏婉青）、详情抽屉、member 无权限；A-10 技能 / 专家两个标签、配置下发弹窗（SK-8005 名单外可用回显吴倩文）、专家详情抽屉、member 无权限；M-01 member 列表 + 项目抽屉、owner 无权限；M-02 member 列表 + 待确认任务抽屉、owner 无权限；M-03 member 整页、owner 无权限；M-04 member 整页 + 修改密码弹窗 + 换绑邮箱弹窗、owner 无权限。
- 保存流程在 /tmp 副本里实际点过并回读结果：A-19 研发部额度 6000 万 → 8000 万，行内余额变 7117.1 万 / 使用率 11.0%，概览卡变 1.28 亿 / 总额 1.45 亿 / 11.6%；A-10 SK-8001 改成「仅名单内可用 + 研发部」，行内摘要与更新时间 2026-12-23 同步；A-09 空名保存被拦（提示「知识库名称不能为空」），填名后新增 KB-7003（0 篇 / 切片 512 / 召回 5 / 阈值 ≥ 0.6 / 允许所有成员）；M-04 手机号填 `abc` 被拦（提示「手机号格式不对」），填 `139-0000-0001` 保存后页面重画显示新号码。
- 数字核对：A-19 成员 12 人合计 5,461 次 / 16,866,408 令牌 = 部门合计（研发部 2,840 / 882.9 万 + 产品部 1,670 / 506.5 万 + 市场部 951 / 297.2 万，5+4+3=12 人）= 模型合计（6 个模型）；部门额度 6000 万 + 4000 万 + 2500 万 = 1.25 亿，已用 16,866,408（13.5%），余额 1.08 亿；今日 300 次 / 98.6 万与首页（`a-01-home.html`）同源同值；部门占比 52.3% / 30.0% / 17.6% 合计 100%；M-03 742 次 / 2,280,239 令牌与 A-19 成员表「林知远」行一致；M-01 的 2 个项目 / M-02 的 2 个任务与 mock 按 M-1004 过滤结果一致。
- 横向溢出：把 `scrollWidth / clientWidth` 写进 title 逐页量过，7 页（含深链标签）`document.scrollWidth` 都是 1280，内容列没有被裁切。长页在无界面模式下 clientWidth 为 1272（8px 竖向滚动条占位），骨架示范页 `a-01-home.html` 在窗口高度变矮时同样如此（`app.css` 全局 `min-width: 1280px` + 无界面经典滚动条），不是页面级问题，未改公共 css。
- 过程中发现并修掉：A-19 统计卡提示折行难看（缩短文案）、部门表「调整额度」按钮折成两行（本页加 nowrap）；A-09「检索参数」列阈值折行（改成两行短文案）；M-04「邮箱」换绑按钮被挤到下一行（邮箱单独一行、按钮在下面）；M-02「运行位置」筛选用 raw 值 local/cloud 配中文 label。

**留下的问题**（均已写进「待决」，前缀「（用量与资源提）」）

- A-19 对账数据 mock 没有字段（网关回传复用同一份用量汇总，卡上注明演示数据）。
- A-19 模型维度没有单独额度（mock 只有部门额度和成员限流），模型表只展示单价并注明计入部门额度。
- M-02 待确认只读展示（普通成员没有 A-18 待确认事项页），确认入口 / 角色待定。
- `Etude.noPermission()` 默认文案不适用于 `me/` 页，页面内传了自定义文案。
- 未覆盖：角色切到 `deputy` 只按与 owner 同一分支的代码路径检查，未单独截图；`platform` 身份直接打开 `admin/` 这三页会走无权限分支，未截图；A-19 成员表搜索 / 部门筛选、A-10 名单为空时的拦截提示只按代码路径检查，没在无界面里逐项点；`Etude.drawer` / `Etude.modal` 点遮罩关闭与 ESC 关闭沿用公共组件行为，未单独复测。

### 负责人

2026-12-23，阶段 1 验收。

**验收做了什么**

- 重新截了 8 张图：登录页、owner 首页、owner 成员页、platform 企业列表占位页、A-11 占位页、member 打开首页（无权限）、member 的「我的项目」、组件示例页。布局无错位、无横向滚动条；首页成员数 12 与成员页「共 12 条」一致；菜单按身份变化正确。
- 核了菜单里的 26 个条目对应的文件全部存在，没有死链。
- 结论：骨架通过，阶段 1 改「完成」，L-01、A-01、A-02、A-03 改「完成」。

**验收后补的口径**（见上面「决定」和「待决」）

- 三个目录的权限守卫各一套写法。
- 跨页状态不保留，跨页联动留到第 6 阶段。
- A-04 抽屉归成员与组织，允许改 `a-02-members.html` 的抽屉部分。
- HANDOFF 只用 edit 定点改。
- 表格行高、跨页联动两件事进「待决」，联调时处理。

**为什么重开一段**

- 上一段会话的模型额度用尽，骨架代理做完后进程停了，阶段 2 到 5 没开工。后台没有存活的子代理，从这里接着派四个并行代理。

2026-12-23，阶段 2 到 5 验收。

**验收做了什么**

- 四个代理全部交回页面后，自己重截了 25 个页面加 4 张权限反例图，逐张读过：平台后台 3 页、企业控制台 18 页、「我的」4 页，以及 member 打开 A-05、owner 打开 M-01 和 P-01 的无权限页。
- 排版：1280 宽下没有错位，页面内容没有超宽；菜单高亮和面包屑都对。
- 数字：成员数 12 在首页、成员页、部门页、企业设置、企业详情六处一致；用量三个维度合计都是 16,866,408；今日调用 300 在首页、用量页、企业详情一致；林知远 742 次 / 2,280,239 令牌在 A-19 成员行和 M-03 一致；项目文档 4+5+4+5=18，在线 11 + Office 7 = 18；日志 50 条四类 12/10/18/10。
- 公共文件没被动过：`app.css` 14:16、`app.js` 14:08、`layout.js` 14:11、`mock.js` 14:05，和派活前记的基线一致。
- 结论：25 页全部通过，状态改「完成」，阶段 2 到 5 改「完成」。

**验收时的一个假警报**

- 企业策略页截图里菜单高亮看着是「A-11 功能开关」。查 DOM 是 A-12 正确高亮，换干净的浏览器配置目录重截也正确。原因是我的截图目录里残留了上一张 A-11 占位页的状态，不是缺陷。截图前要显式带 `?identity=`，别沿用目录里残留的会话。

**留给第 6 阶段的事**

- 公共组件两处要改（都在 `assets/app.js`）：`Etude.drawer` 点遮罩关闭会误关抽屉内部按钮触发的抽屉；`Etude.restrictOwner` 对 `<button>` 设 disabled 导致提示弹不出来。
- 跨页联动（流程 1 开通企业 → 企业列表、流程 6 发起任务 → 用量数字）需要定机制和口径。
- 表格行高、`min-width:1280px` 在有纵向滚动条时多 8px、M-03 令牌格式、M-04 链接换行、A-17 时间线缺时间、任务本机 / 云端口径。
- 其余见「待决」里各代理提的条目。

2026-12-23，联调第一批（不依赖待拍板的两件事）。

**改了什么**

- `assets/app.js`：`Etude.drawer` 只有点在遮罩本身才关闭（原来抽屉内部按钮的点击会冒泡到遮罩，点任何按钮抽屉都关）；`Etude.restrictOwner` 不再对 `<button>` 设 `disabled`，改 `aria-disabled`，非主管理员点了能弹提示。
- `assets/app.css`：`body` 最小宽度 1280px 改 1240px（1280 宽的窗口有纵向滚动条时不再多出 8px 横向滚动）；`table.tbl td` 内边距 11px 改 8px。
- `admin/a-02-members.html`：行内操作列固定 132px 宽、两行排布；姓名列 18% 改 16%，账号列 12% 改 10%。行高从约 95 像素降到 59 到 63 像素，一屏能看 10 行。
- `me/m-03-my-usage.html`：额度与限流三项改用 `Etude.fmtTokens`，和 A-19 口径一致。
- `me/m-04-profile.html`：手机号的「更换」和邮箱的「换绑」都放到值的下一行。

**怎么验的**

- 三个临时脚本放在 `/tmp`，不进项目：`etude-lead-verify.mjs` 用 CDP 驱动无界面 Chrome 点真实控件，`etude-lead-audit.mjs` 遍历 31 个页面查横向溢出和 JS 报错，`etude-lead-eval.mjs` 打开单页执行表达式。
- 交互 7 项全过：副管理员点组件页的 `<button>` 弹「只有主管理员能任命」；成员页点行内「详情」开抽屉、点抽屉里的「停用」抽屉不关、确认弹窗照常弹出、点遮罩能关；A-06 副管理员点任命仍弹提示。无 JS 异常。
- 审计：31 个页面在 1280×800 下都没有横向溢出，没有报错。
- 成员页表格没有被裁切（表格宽 1002 = 容器宽 1002）。

**还没做**

- 跨页联动（流程 1、流程 6）和任务本机 / 云端口径，等拍板。
- A-17 失败任务时间线「运行中」节点缺时间。
- 八条流程的完整走查还没做。

2026-12-23，联调第二批：页面连通性 + 跨页联动。

**改了什么**

- `assets/layout.js`：面包屑每一级可点（平台后台 / 企业控制台 / 分组 / 当前页），不在菜单里的页面（A-04 成员详情）也有正确的面包屑；新增「相关页面」条，每页底部列出邻接页面，按当前身份过滤；`a-15-document.html` 用 `data-crumb-extra` 显示「文档页」。
- `assets/app.js`：新增 `Etude.demo`（sessionStorage 存本次浏览新增的企业、主管理员、项目、任务、模型调用用量），加载时并回 `MOCK`；业务数据本身仍不落盘。
- `assets/app.css`：面包屑链接和「相关页面」条的样式。
- `platform/p-02-new-enterprise.html`：开通的企业和主管理员进演示数据。
- `admin/a-13-projects.html`：新建项目进演示数据。
- `admin/a-16-tasks.html`：发起云端任务时带一次首次模型调用（6200 + 900 令牌），任务和这次调用都进演示数据。
- `login.html`：登录页列出本次刚开通的企业，可以直接用它新建的主管理员账号登录。
- `admin/a-01-home.html`：修了一个真 bug——用刚开通企业的账号进首页会崩（`usage.byMember[members[0].id]` 不存在）。现在首页的项目、文档、任务、用量都只算本企业，没有数据时按 0 画。

**怎么验的**

- `/tmp/etude-lead-flows.mjs`（CDP 驱动真实点击）21 项全过：面包屑层级可点、相关页面能跳走；流程 1 完整走通（开通企业 → 企业列表出现第 4 家 → 登录页出现新账号 → 用新账号登录 → 首页显示新企业）；新企业账号下 7 个页面无报错；流程 6 走通（新建项目 → 发起云端任务 → 用量页今日调用 300 变 301）。
- `/tmp/etude-lead-audit.mjs`：31 个页面在 1280×800 下无横向溢出、无 JS 报错。
- 顺带修了一个测试脚本自己的误报：脚本用 'weiziqian' 当新账号，撞上 mock 里蓝港数科主管理员魏子谦的账号，平台正确拦下了重复账号（不是缺陷）。

2026-12-23，八条流程验收 + 部署。

**八条流程（全部用 CDP 真实点击跑过）**

| 流程 | 结果 |
|---|---|
| 1 开通企业 → 主管理员登录 | 通过：开通后企业列表出现第 4 家，登录页出现新账号，用它登录进的是新企业首页 |
| 2 任命副管理员 | 通过：主管理员任命成功；副管理员点任命弹「只有主管理员能任命」，且不打开弹窗 |
| 3 添加成员 | 通过：新成员进成员表，虚拟 Key「已开通」 |
| 4 功能开关选名单内 | 通过：选 1 个部门 + 2 名成员，保存后策略与名单都对 |
| 5 模型可见范围 + 额度 + 限流 | 通过：可见范围、额度（输入单位是「万」）、限流都改得掉 |
| 6 新建项目 → 文档 → 云端任务 → 用量 | 通过：用量页今日调用 300 变 301 |
| 7 停用成员两步 | 通过：确认后「停用中」+ Key 停用中，「完成停用」后「已停用」+ Key 已停用 |
| 8 日志筛选与导出 | 通过：按类型 50 → 10 条，再按成员 10 → 4 条，导出给出文件名 |

测试脚本：`/tmp/etude-lead-flows.mjs`（流程 1、6、连通性，21 项）、`/tmp/etude-lead-flows2.mjs`（流程 2、3、4、5、7、8，19 项）、`/tmp/etude-lead-audit.mjs`（31 页横向溢出与报错审计）、`/tmp/etude-lead-verify.mjs`（公共组件交互回归）、`/tmp/etude-live-check.mjs`（线上站点检查）。都放在 `/tmp`，不进项目。

**部署**

- 公网地址：`https://0cn1o2xjn5lyj.space.mcode.cn`
- 发布目录：项目下的 `.deploy-site/`（由 `prototype/` 复制而来，排除 `HANDOFF.md`，内部交接文档不公开，线上访问返回 404）。
- 站点节点 ID：`477037521035675`。以后要更新同一份地址，用这个 ID 重新发布，不要新建。
- 源码另存一份到私有云存储（不公开）。
- 线上用真实浏览器验过：登录页、首页、平台后台、「我的」都能开，菜单 19 项、面包屑可点、相关页面条 8 个、首页成员数 12，无 JS 报错。

**注意**

- 部署的是 `prototype/` 的快照。以后改了 `prototype/` 里的文件，线上不会自动更新，要重新复制到 `.deploy-site/` 再发布。
- 线上和本地共用同一份假数据与逻辑，但本地 `file://` 打开和线上子路径都要能算对相对路径，`layout.js` 的 `protoRootPath()` 已经处理。

2026-12-23，加一页「原型总览」+ 登录页身份直达（回应「怎么没多少功能」）。

**问题**

- 线上被人反馈「没有很多功能」。查下来两件事：登录页只给了「企业微信 / 飞书」两个入口，点进去是以**普通成员**进，左侧只剩「我的」4 页，看起来像只有 4 个功能；另外没有任何一页告诉评审者原型一共多少页、覆盖什么、不覆盖什么。

**改了什么**

- 新增 `prototype/overview.html`：一页看完 29 页（按平台后台 / 登录 / 企业控制台 / 我的分组，每页带内容要点，可直接点进去），顶部四个身份直达入口，底部写清「覆盖什么、不覆盖什么、不做什么」。不进产品菜单，只从登录页和「我的项目」页链接过去。
- `prototype/login.html`：加四个身份直达按钮（平台运营 / 主管理员 / 副管理员 / 普通成员），每个按钮写清楚进去能看到什么；加「先看看这个原型一共有哪些页面」的链接。
- `prototype/me/m-01-my-projects.html`：成员落地页加一条提示，说明普通成员只有四页，控制台的 21 页要用顶栏切身份看，一共有 29 页。
- 已重新发布到同一地址 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`，原地更新，没有新建第二个站点）。线上验证 10 项全过。

2026-12-23，模型网关为什么没画（查原因）+ 修 A-17 时间线。

**网关的结论：不是漏画，是按方案拆成了两半，而且真漏了两块**

- 方案 §9：模型网关用 Bifrost，且「Bifrost 自带的管理后台只看不改，所有改动从 IAM 发起」→ 网关**没有**一个可写的管理界面可画，画独立页反而违反设定。IAM 侧的控制面画了，散在 5 页里，没有任何一页叫「模型网关」。
- 网关六项职责的落点：身份（虚拟 Key）→ A-02 / A-04；鉴权（可见范围）→ A-08 / A-11；换 Key → 只有文字说明；限流与额度 → A-08 的部门额度 + 成员限流；计量 → A-19；对账 → A-19 的对账卡。「网关」二字在原型里出现 17 处。
- **漏块一：租户级（Customer）这一层没有界面。** §9 明确 Customer=租户、Team=部门、虚拟 Key=成员，三层任一超额就拒绝。A-08 只有部门额度和成员限流两层；全站 `Customer`/`租户额度`/`配额` 各命中 0 次；平台后台企业详情只有用量。
- **漏块二：网关自身的运行态没有界面。** §9「Bifrost 不可用期间所有模型请求都会失败」、§15.2 的补偿与对账任务、验收 A8/A9/A10，原型里 `Bifrost`/`供应商`/`模型密钥` 命中 0 次，对账卡写死「差异 0、已对平」。没有任何界面能表达「网关坏了」「两边对不上」「有残留待清理」。
- 补法待拍板：不新建独立页的前提下，A-08 补企业级额度、A-19 对账改两态加网关可用性、平台后台企业详情加网关侧状态；租户级额度归谁管（平台运营 / 企业管理员 / 两级）方案里没写。

**修的地方**

- `admin/a-17-task-detail.html`：失败任务的四步时间线里「运行中」节点没有时间（显示「—」）。现在从会话事件里取第一条非 start 事件的时间，T-4007 显示 15:10 发起 → 15:11 启动 → 15:13 运行中 → 15:18 失败。

2026-12-23，补模型网关三块 + 项目额度 + 成员月度额度（按用户拍板 + Bifrost 管理 API 实测）。

**口径**

- 三块都补：租户级额度、网关运行态与供应商/模型密钥、对账差异与补偿；不新建独立「网关」页，仍落在 A-08、A-19、P-03。
- 租户级 = 企业级：总额度上限由平台运营在 P-03 设置；企业主管理员/副管理员在 A-08 分配给部门、项目与成员。用户强调更重要的是「项目与项目内成员上限」：新增项目月度额度 + 项目内成员月度上限，成员表补月度令牌额度；成员 / 项目 / 部门 / 企业各层同时生效，任一超限都会被网关拒绝（对应 Bifrost 的 VK / Team / Customer 同时校验）。
- 任务运行位置口径按方案第 6 节「本机 4 / 云端 6」统一：把 T-4002 的 `runtime` 改为 `'cloud'`（T-4010 保持本机，因为其事件流是扫描本地授权目录）；A-16 统计卡按数组自动变为本机 4 / 云端 6。此前「待决」里的 5/5 口径问题就此关闭。
- `docs/01-总体方案.md` §9 的 Bifrost 管理凭据口径已按实测更新（当前版本支持 Basic / 登录会话 Bearer / 管理 API Key，IAM 使用管理 API Key；新增首次初始化 `setup_token` 规则）。

**mock.js 新增/改动**

- `enterpriseQuotas`：E-1001 月度上限 2 亿令牌（200,000,000），`usedTokens` 由成员 30 天用量算出 = 16,866,408。
- `projectQuotas`：P-2001 200 万 / P-2002 150 万 / P-2003 150 万 / P-2004 100 万（合计 600 万）；每个带 `memberLimits`（项目内成员月度上限，按项目成员名单初始化）；`usedTokens` = 该项目下任务 `modelCalls` 输入+输出令牌之和（5.55 万 / 3.23 万 / 5.98 万 / 8.9 万）。
- `rateLimits` 每人新增 `monthlyTokens`：主管理员 2000 万、副管理员 1500 万、普通成员 1000 万（不占企业分配额度，与部门/项目额度同时生效）。
- `gateway`：Bifrost 开源版运行态（状态运行中、最近心跳 10:04、对账间隔每 10 分钟）；3 家供应商密钥状态（深言智能 / 长空科技 / 海芯 AI 各 2 个模型）；`reconciliation`（网关回传 = 网站合计 = 16,866,408，差异 0）；`runs` 最近 3 次对账记录；`pendingCompensations` 由「停用中且虚拟 Key 未删除」的成员算出 → 吴倩文（bf-E1001-M1012，成员停用中，虚拟 Key 待删除）。
- 数字口径：企业总额度 2 亿；部门额度合计 1.25 亿 + 项目额度合计 600 万 = 已分配 1.31 亿；未分配 6900 万；企业已用 1686.6 万（8.4%）。

**页面改动**

- A-08 模型（owner/deputy）：顶部「企业月度额度」卡（总额度上限 / 本月已用 / 已分配 / 未分配 + 进度条 + 部门合计 + 项目合计 + 成员额度说明，标注上限由平台设定）；新增「项目额度」卡 4 行（项目、本月已用按任务调用计、项目月度额度、项目内成员上限合计、使用进度、操作「调整额度」）；项目弹窗可改项目月度额度 + 每个项目成员的月度上限（填 0 表示不单独限制），校验：项目额度 ≥ 已用、≤ 企业未分配余额、成员上限合计 ≤ 项目额度（否则提示并留在弹窗）；部门额度保存也增加「不超过企业总额度扣除其他部门与项目后的余额」校验；「成员额度与限流」表加「月度令牌额度」列，弹窗改三项（月度额度 / 每分钟请求数 / 单日令牌上限），行内按钮文案改为「调整额度」。
- A-19 用量（owner/deputy）：概览第 4 张卡由「部门额度余额」改为「企业额度余额」（1.83 亿 / 月度总额度 2.00 亿 · 已用 8.4%）；对账卡不再写死，改读 `MOCK.gateway`：显示网关名 + 最近对账时间 + 对账间隔、网关回传 / 成员 / 部门 / 模型四栏、差异按 `gatewayTokens − 成员合计` 等三项计算、待补偿条数与名单、最近 3 次对账记录小表；新增第 3 个标签「按项目（4）」（支持 `?tab=project` 深链），列为项目 / 本月已用 / 项目月度额度 / 额度余额 / 成员上限合计 / 使用率，点行开「项目额度明细」抽屉（列出每位项目成员的月度上限，0 显示「不单独限制」）。说明文案改为四个维度。
- P-03 企业详情（platform）：新增「企业额度」卡（月度总额度上限 / 本月已用 / 已分配（部门+项目）/ 未分配 + 进度条 + 周期），「调整额度上限」弹窗（万令牌；校验不低于本月已用、不低于已分配额度，否则提示并留在弹窗；未设置额度上限的企业可「设置企业额度上限」）；新增「模型网关」卡：网关 Bifrost 开源版、运行状态、最近心跳、管理接口已连接（服务端凭据）；供应商与模型密钥表（3 家厂商：模型数、密钥状态、最近同步）；本企业映射（Customer / Team / 虚拟 Key 已开通 10 · 停用中 1 · 已停用 1，按企业成员动态统计）；对账与补偿任务（最近对账、状态、差异、待补偿条数与名单）+「立即对账」按钮（刷新最近心跳/对账时间，追加一条对账记录，toast 提示差异 0 与待补偿条数）。企业页面顶部说明保持并补充额度/网关说明由卡片承担。

**自测**

- `/tmp/etude-gw-check.mjs`：CDP 真实点击 + 回读，28 项全 PASS。覆盖：A-08 企业额度数字、4 行项目额度、项目额度与成员上限合法保存（P-2001 → 300 万 / 成员上限合计 210 万）、成员上限合计超项目额度被拦、项目额度过大被企业总额度拦住、部门额度受企业总额度约束、林知远三项额度/限流保存（1200 万 / 12 次/分钟 / 350 万）；A-19 企业额度余额 1.83 亿、对账卡网关名/记录/待补偿 1 条、按项目标签 4 行、项目行抽屉含成员上限、`?tab=project` 深链；P-03 企业额度卡与模型网关卡数字、虚 Key 10/1/1、待补偿吴倩文、上限低于已分配被拦、上限改 1.80 亿并刷新、立即对账刷新时间与 toast；三页 1280 宽无横向溢出。
- 截图看过 A-08（3200 高整页）、A-19（3600 高）、P-03（3200 高）：排版正常、无折行错位。
- A-16 任务页统计卡按数组实时计算，改 T-4002 后自动显示「本机 4 · 云端 6」（未改任何页面代码）。
- 已同步并原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`，未新建站点）；线上核对 A-08 / A-19 / P-03 / mock.js / overview.html 均含新内容，HANDOFF 仍返回 404。`overview.html` 三行页面要点同步补了企业/项目额度与网关状态。

## 2026-12-23，补《04-数据交互图》并把图发布到公网

**新增文件**

- `docs/04-数据交互图.md`（正文 + 图 + 17 条交互表 + 21 个组件表 + 5 条读图要点）、`docs/04-数据交互图.svg`、`docs/04-数据交互图.png`、`docs/04-数据交互图.html`（图 + 三张表，单文件自包含，SVG 内联）。
- 生成脚本在 `/tmp/etude-impl/build-diagram.js`（SVG / MD / HTML 同一份数据源，改坐标或文案重跑即可）。

**图的画法**

- 横向五层：左侧外部身份源与执行端 → 中间「网站」外框（9 个组件）→ 右侧「模型网关 Bifrost」外框（3 个组件）→ 供应商 → 下方 PostgreSQL / sa-token / 网关自有存储。
- 17 条交互用圈号标注，编号与图下方交互清单一一对应；⑨ 从桌面客户端与云端进程各出一支，汇到网关推理面（唯一绕过网站的路径）。
- 走线全部避开组件框，无交叉线；框色分五类：蓝=网站、绿=网关、橙=执行端、粉=外部系统与供应商、灰=存储。

**发布口径（重要）**

- 用户拍板：公网只发这张图的 HTML，《01-总体方案》《02-控制台原型计划》《03-实施文档》**不公开**。
- 发布方式：新增仓库根目录 `deploy.sh`（rsync `prototype/` → `.deploy-site/`，排除 `HANDOFF.md`，再把 `docs/04-数据交互图.html` 复制为 `.deploy-site/data-flow.html`）；线上地址 `https://0cn1o2xjn5lyj.space.mcode.cn/data-flow.html`。
- 文件名用 ASCII（`data-flow.html`）而不是中文名，避免 URL 编码后链接显示成百分号。
- 部署源码包仍用 `prototype/` 作 `source_path`：`docs/reference/workbuddy-enterprise` 有 588MB，用仓库根目录会被源码包上限（200MB）拒掉。
- **⑪ 拆成两条**（2026-12-23 晚）：原来的「会话事件、用量、文档块、写锁」把两件事塞在一行，读者误以为整条都是 online doc。拆为 ⑪ = 会话事件 + 模型用量（任务轨迹与额度，`/api/client/tasks/{taskId}/events` 与 `/usage`）；新增 ⑱ = 写锁 + 文档块（写在线文档，客户端自己领放锁，云端由网站按任务代持）。编号 ①–⑰ 未动（01/03 文档从未引用这些编号），交互清单从 17 条变 18 条。
- 图的左列到网站之间的间距从 100px 拉到 160px，箭头标签改放到徽标右侧上方，避免标签与徽标、标签与标签互相压。

## 2026-12-23，文档口径统一：文档一律在线，可多人编辑（用户更正）

**更正前**：项目里的文档分两种——`kind=online`（在线文档，可协作编辑）与 `kind=office`（Office 文件，只存不编辑，没有写锁、不接受 Agent 写入）。**更正后**：项目里的文档**全部是在线文档**，一律可多人协作编辑；具体文档类型（表格、演示等）能不能在浏览器里编辑，由 Tiptap + Hocuspocus 的支持范围决定。

**改了什么**

- 方案 `docs/01-总体方案.md`：§4 规则表删掉「Office 文件只存不编辑」，改为「文档一律在线，类型不决定能不能编辑」；§18 不做清单把「Office 文件的在线编辑」换成「文档类型超出编辑器支持范围时的扩展处理」。注意 §4 开头本来就说「需要多人共同编辑的内容，全部是在线文档，不是文件」——原来的 office 规则与本节自相矛盾，这次是把它删干净。
- 实施文档 `docs/03-实施文档/README.md`（源分片 `/tmp/etude-impl/sec-*.md` 同步改了）：`document.kind` 字段删除；`officeType` 改名 `docType`，取值 `docx` / `xlsx` / `pptx` / `rich`，**只用于展示**；A-15 列表从「在线文档 + Office 文件两张表」合并为一张「文档（N 份）」表（新增「类型」列），列表接口去掉 `kind` 查询参数，`counts` 只剩 `total`；项目统计卡去掉 `onlineDocCount` / `officeDocCount`，只留 `docCount`；写锁相关的「Office 文件不受理」「Office 文件没有 Agent 写入块」「42201 Office 文件不接受 Agent 写入」全部删除；**FEAT-A-15-8（Office 文件：只存不编辑）整块删除**，A-15 功能点数 8 → 7（§12 总表同步改）。客户端与云端写块的 40001 说明里 `kind` 指的是**块类型**（h2 / p / ul），保留不动。
- 原型：`data/mock.js` 文档数据去 `kind`、`officeType` → `docType`；`assets/app.js` 新增公共助手 `Etude.DOC_TYPE_LABEL` 与 `Etude.docTypeBadge(doc)`；`admin/a-15-documents.html` 两张表合一 + 新增「类型」列（列宽合计必须 = 100%，否则「打开」按钮会折行）；`admin/a-15-document.html` 删掉 office 分支（文件预览卡、下载按钮、只存不编辑文案、对应 CSS），所有文档都走在线编辑区；`admin/a-14-project-detail.html` 文档计数改「全部为在线文档」、类型列改徽标；`me/m-01-my-projects.html` 文档副标题改类型文案；`overview.html` 的 A-15 说明同步。

**留了一个洞，已记进 §14.2 的 Q11**：功能开关「导出文档」（F-1107，描述就是「把在线文档导出为 Office 文件」，默认对所有成员禁用）现在没有页面规格也没有后端接口——要么补一个受该开关控制的导出入口，要么把这个开关从清单里去掉。

**自测**

- `/tmp/etude-lead-audit.mjs` 全页面审计：横向溢出与 JS 报错 **0 个问题页**（28 页全过）。
- `/tmp/etude-gw-check.mjs`：**PASS 28 / FAIL 0**（网关额度与对账那套没被这次改动碰到）。
- CDP 回读 A-15 列表页：18 行、一张表、表头「文档标题 / 类型 / 所属项目 / 最近编辑 / 更新时间 / 写锁 / Agent 写入块 / 操作」、类型徽标显示「在线文档 / XLSX / DOCX」、页面文案「文档一律是在线文档」、全文无「Office」字样；`scrollWidth == clientWidth`（1272 = 1272，无横向溢出）。
- CDP 回读文档详情页 DOC-3001 / DOC-3003 / DOC-3017：三种类型都渲染「编辑区」四张卡（编辑区 / 写锁状态 / 正在编辑的人 / Agent 写入的块），无「只存不编辑」、无「下载文件」。
- 截图看过 A-15 列表页（1280 宽）与 A-15 文档页（DOC-3003）：排版正常，「打开」按钮不再折行。

**发布**：已原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`）；线上核对 a-15-documents / a-15-document / mock.js / overview / a-14 / m-01 / app.js 均含新口径，a-15-documents 全文已无「Office 文件」字样。

## 2026-12-23 晚：知识库整体下线，协作通道鉴权补规格（用户判断）

**为什么改（用户原话）**：知识库从来就没想过跟在线文档结合，第一版也没考虑 Agent 要读这些文件；知识库本质是 RAG，应该由**系统以外的 MCP 接入**，不必做进系统里。另外用户指出：文档库这种**聚合视图本身就是风险源**——凭什么能看到别的企业、别的项目的文档状况？文档的存在与标题就是企业秘密。所以「企业级文档库」这种形态直接否掉，不是改名，是下线。

**改了什么**

- **方案 `docs/01-总体方案.md`**：§2 组件表去「知识库」；§8 功能表删掉「知识库」那一行，并补一句「知识库与资料检索第一版不做，检索（RAG）改由外部 MCP 接入；第一版 Agent 也不读取项目里的在线文档」；§10 工具清单去「检索知识库」；§16 验收 A4 从「云端任务能读写在线文档、检索知识库」改成「云端任务能读写在线文档」；§17 路线图步骤 7 从「知识库、技能与专家、日志」改成「技能与专家、日志」；§18 后续版本新增两条（知识库与 RAG 检索改由外部 MCP；第一版 Agent 不读在线文档，只写不读）。
- **实施文档 `docs/03-实施文档/README.md`**：整节删掉 **FEAT-A-09 知识库**（6 个功能点，含 `POST .../knowledge-bases/{id}/search`）；**FEAT-CLOUD-5 检索知识库**整块删除（`POST /api/cloud/tasks/{taskId}/knowledge-search`），FEAT-CLOUD 编号顺移 6/7/8 → 5/6/7；FEAT-CLOUD-1 任务上下文不再下发 `knowledgeBases`；工具名清单去掉 `kb.search`；§11.1 实体表、§12 总表、§13 验收 A4 同步；§14.1 新增 **D19（知识库能力整体下线）**、**D20（在线文档的权限由谁判）**，D4 可见范围改成只管模型；§14.2 的 Q3 失效删除，Q4–Q11 顺移成 Q3–Q10（正文里的交叉引用一并改）。**功能点合计从 150 改成 143**（原来的 150 与各章 FEAT 块数对不上，这次逐一核对过：表与块数现在都是 143）。
- **实施文档新增 FEAT-A-15-8 协作通道的鉴权与权限判定**：权限判定放在在线文档服务侧（Hocuspocus 的 `onAuthenticate` 钩子），判定所需的身份与项目角色由文档服务**回调网站的 IAM** 实时取得——网站不内置用户目录，两边不做数据同步，成员停用和角色调整立刻生效。新增内部接口 `POST /api/internal/doc-permissions`（服务间凭据 + 员工令牌 + documentId → `canRead` / `canWrite` / `role`），只读项目成员被置为只读连接；判定结果按「员工 + 文档」缓存 30 秒但**每次连接强制刷新**；网站不可达按拒绝连接处理。§1.2 令牌表、§3 资源表、§4 服务边界与依赖方向图同步补了这一条。
- **原型**：`admin/a-09-knowledge.html` 整页删除；`assets/layout.js` 去掉导航项与相关页面链接；`overview.html` 去掉 A-09 行、覆盖说明与页数（29 → 28 页，企业控制台 21 → 20 页）；`data/mock.js` 删掉 `knowledgeBases` 数组与导出、两条 `kb.search` 工具调用（换成真实的 `doc.read`），任务 T-4006 标题从「检索知识库并整理检索质量报告」改成「检索项目文档并整理检索质量报告」；`_components.html` 的名单选择器说明去「知识库可见范围」。**项目名「知识库梳理」（P-2004）、文档名「知识库目录结构」（DOC-3014）属于业务文案，保留不动。**
- **数据交互图**（`docs/04-数据交互图.*`，脚本 `/tmp/etude-impl/build-diagram.js`）：「知识库 · 技能 · 专家」拆成「技能 · 专家」；⑬ 描述去「知识检索」；交互清单新增 **⑲ 在线文档服务 → 网站 · IAM 模块：权限判定回调**（`POST /api/internal/doc-permissions`）；组件清单同步；读图要点新增一条讲 ⑲ 的分工。为给 ⑲ 腾出画箭头的空间，网站列第 2–6 行整体下移 25px，说明框同步下移。交互从 18 条变 19 条。

**自测**

- `/tmp/etude-lead-audit.mjs`：31 页全过，**有问题的页面 0**。
- `/tmp/etude-gw-check.mjs`：**PASS 28 / FAIL 0**。
- `grep -rn "知识库\|knowledge\|KB-70\|kb.search" prototype/ --exclude=HANDOFF.md`：只剩业务文案（P-2004 项目名、DOC-3014 文档名、T-4006 / T-4007 任务标题、日志条目）。

## 2026-12-23 晚：云端执行整体下线，第一版只做本机任务（用户拍板）

**为什么改**：用户拍板「我们先不做云端任务」。第一版的执行端只剩桌面客户端（DSH）一个，云端执行进程这条线整条推到第二版。

**连带定下的三条口径**

1. **本机任务照旧上报网站**（会话事件、模型用量都照报）。原因：Bifrost 记的是所有经过它的模型请求，本机请求也走网关；网站这边没有本机用量，就没法对账、没法算额度。A-16 / A-17 / A-19 这一整套都靠它。
2. **待确认事项页（A-18）整页不做**：待确认事项唯一的数据来源是云端任务；本机任务命中「需确认」策略时是在**客户端本地挂起**确认（FEAT-CLIENT-3 已写好），网站侧不产生事项。
3. **任务的 `runtime` 字段保留在接口里（第一版恒为 `local`），但页面不再展示「运行位置」**：一个取值的信息量是零，列表的列、筛选器、统计卡里的运行位置拆分全部撤掉。

**方案 `docs/01-总体方案.md`**

- §2 组件表删「云端执行进程」行；§3.1「可选运行位置」改成「运行位置：第一版只有本机」；§5 运行位置表删掉「线上项目 → 云端」那一行，线上项目的任务改在本机跑（只能碰员工授权的目录）。
- §6 云端执行**整章保留**，标题改成「云端执行（第二版设计稿，第一版不实现）」，章首加一句说明——这一章是第二版的设计稿不是第一版的施工图；§6.3「第一版的限制」改标题为「这条路线的限制」。
- §9 网关：虚拟 Key 只下发给客户端；§10 工具：客户端带登录令牌调网站；§12 企业策略删「云端任务的审批」那一行；§13 技术选型删「云端任务的启动与回收」；§14「网站用 Java 驱动 DSH」改成「桌面端自带 DSH」。
- §15.3 云端任务整块删除；§16 验收删 A4、A5 两行并加说明「原 A4、A5 是云端执行的验收项，第一版不适用，**编号不重排**，第二版接着用」；§17 实施顺序删「云端执行」那一步（7 步 → 6 步）；§18 后续版本新增「云端执行」「云端任务的审批」两条。

**实施文档 `docs/03-实施文档/README.md`**

- **§7 云端执行进程接口整章删除**（`FEAT-CLOUD-1`~`FEAT-CLOUD-7` 与第 7 节接口总表），原位置留一节「§7. 云端执行进程接口（第二版，第一版不实现）」的指针，指回《总体方案》§6 与 §18。
- 删 **FEAT-A-14-5 从项目详情发起云端任务**、**FEAT-A-16-3 发起云端任务**、**FEAT-A-17-6 关联的待确认事项**、**A-18 待确认事项整页（2 个功能点）**。
- 任务状态机去掉「待确认」，只留 `启动中 → 运行中 → 完成 / 失败`；实体表删「待确认 confirmation」行；`runtime` 字段保留但第一版恒为 `local`。
- 权限矩阵删掉 `cloud` 一列；资源表、令牌表、服务边界与依赖方向图里的云端进程全删；`50401`（等待外部进程超时）这个错误码删除。
- 策略页（A-12）只留本机任务的规则，`rules.cloud` 字段删除。
- **补上一个原本没有的兜底（新增裁定 D21）**：本机任务的状态靠客户端上报，客户端崩溃、关机或断网时任务会永远卡在「运行中」。对账与补偿任务按「超过 2 小时没有新事件」把它记为 `失败`，`failureReason` 写「客户端失联，任务中断，由员工重新发起」——这补上原 A5（云端进程被终止）在第一版的空缺。写进 §10 对账补偿任务与 §11.2 状态机。
- **新增裁定 D22**（云端执行整体下线）。D9 改写为「写锁由谁持有」：第一版写锁只由客户端自己领自己放，网站不代持。
- **功能点合计从 143 变 131**（删了 12 个：7 个 CLOUD + A-14-5 + A-16-3 + A-17-6 + A-18 的 2 个），表与 FEAT 块数重新逐一核对过，两边都是 131。

**原型**

- `admin/a-18-confirmations.html` 整页删除；导航、相关页面链接、面包屑同步清理。
- `admin/a-16-tasks.html`：删「发起云端任务」按钮与整段弹窗代码；统计卡、筛选器、表格列里的运行位置全撤；页面说明改成本机口径。
- `admin/a-17-task-detail.html`：删「关联的待确认事项」卡与待确认横幅；概览卡不再显示「运行位置」；时间线与失败原因文案改本机口径。
- `admin/a-14-project-detail.html`：删两处「发起云端任务」按钮。
- `admin/a-12-policies.html`：策略规则卡只留本机规则；`admin/a-15-document.html` 的「云端任务正在写入」文案改掉；`admin/a-13-projects.html`、`me/m-01`、`me/m-02` 的运行位置文案与筛选同步。
- `data/mock.js`：所有任务 `runtime` 改 `local`；sessionEvents 里「云端进程启动」改本机口径；`confirmations` 数组与导出整个删掉；原本状态是「待确认」的任务（云端专属）改成合理状态。
- `overview.html`：删 A-18 行、改 A-16 说明、页数 28 → 27。

**数据交互图**（`docs/04-数据交互图.*`，脚本 `/tmp/etude-impl/build-diagram.js`）

- 删「云端执行进程」方框与它连出的两条交互（原 ⑫ 任务下发、⑬ 云端事件回传）；左列的「员工浏览器」「平台运营浏览器」上移补位。
- **交互重新连续编号 ①–⑰**（原 ⑭→⑫、⑮→⑬、⑯→⑭、⑰→⑮、⑱→⑯、⑲→⑰）；⑬ = 网站写 PostgreSQL、⑭ = sa-token 会话、⑯ = 写锁与文档块、⑰ = 权限判定回调 IAM。读图要点里的编号引用同步改。
- ⑰ 权限判定回调 IAM 那条保留（上一轮刚加的）。

**收尾补记（同轮）**

- 删掉两处走不到的死功能：`assets/app.js` 里的 `Etude.demo.addTask` / `Etude.demo.addUsage`（唯一调用点是已删的「发起云端任务」弹窗）；`admin/a-16-tasks.html` 的 `?projectId=` 项目范围筛选与顶部提示条（唯一入口是 A-14 的「发起云端任务」按钮，现已删）。实施文档 FEAT-A-16-1 的页面描述与请求字段同步去掉 `projectId`。
- `app/assets/app.js` 的 `STATUS_TONE` 里仍保留 `'待确认': 'warning'`——第一版没有这个任务状态了，但第二版云端执行会用到，映射表留着无害；`_components.html` 的状态标签示例里已删掉「待确认」。
- T-4008 / T-4009 原本都是「待确认」状态（各挂一条 confirmation），改成「完成」，事件流保留「任务在客户端挂起 → 员工确认 → 继续执行」的语义并补了对应的 `fs.delete` / `mail.send` 工具调用。

**发布与验收**

- 原型全页面审计 `/tmp/etude-lead-audit.mjs`：**29 页全过，有问题的页面 0**（A-18 删除后页面数从 30 降到 29；`/tmp/etude-gw-check.mjs` 只测 A-08 / A-19 / P-03，28 项断言与页面数无关，**PASS 28 / FAIL 0** 不用改期望值）。
- CDP 回读：A-16 列头「任务标题 / 发起人 / 模型 / 状态 / 创建时间 / 操作」、10 行、无「运行位置」与项目范围提示条；A-17 无云端/运行位置/待确认字样；A-14 / M-02 / A-12 / overview 同样干净；overview 显示 27 页。
- 已原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`）。线上核对：`admin/a-18-confirmations.html` 与 `admin/a-09-knowledge.html` 均 404；app.js / layout.js / mock.js / overview / a-16 / a-17 / m-02 / a-12 全站「云端」字样为 0；overview 27 页；`data-flow.html` 含「权限判定回调 IAM」「技能 · 专家」且无「云端执行进程」。

---

## 第 6 轮（2026-12-23）：网关计量口径查证 + 部署改「不用容器」 + 项目额度下线

**这一轮先做了一轮实测取证，结论推翻了三处文档里的旧写法。**

**A. 网关实测（Bifrost 官方镜像 + 官方原生安装各测一遍）**

- 结论：**Bifrost 自己就能按虚拟 Key 做 token 计量，并且超限自己拒**。虚拟 Key 的 `rate_limit.token_max_limit` 是令牌窗口，两次请求后 `token_current_usage` 自动从 0 到 3602（客户端一个字没报）；把上限压到 3000，下一次请求网关自己返回 429 `token limit exceeded (3602/3000)`。企业（Customer）、部门（Team）、成员（虚拟 Key）三层都验过，三层并发计数、任一层超限都拒。
- **开源版没有「项目」这一层**：`/api/governance/projects` 路由不存在（GET 404 / POST 405），请求头 `x-bf-project-id` 被忽略，日志行 `project_id` 恒为 null，`?project_ids=` 过滤命中 0 行。对照组 `POST /api/governance/teams` 成功。那份 OpenAPI 是**企业版**规格。
- **开源版也建不了管理 API Key**：`POST /api/api-keys` → 405；没有用户目录（`/api/users`、`/api/governance/users` 都 404）。管理接口的凭据只有 `X-Bifrost-Setup-Token` 头（`BIFROST_SETUP_TOKEN` 环境变量）。
- 官方原生安装路径：`npx -y @maximhq/bifrost` 会把对应版本的**原生二进制**下到本机缓存再拉起进程，数据落 app-dir 的 SQLite（`config.db` / `logs.db`），不要容器、不要 Postgres。已在端口 28081 起实例复测上述全部行为，与镜像版**逐条一致**。

**B. LiteLLM 对照实测（官方文档 + 容器版 + pip 原生版各测一遍）**

- 开源版 `tags` → 403 Enterprise；`Project` → 403「Project management is an enterprise feature」；`Organization` → 403 Enterprise。**换网关解决不了项目额度。**
- 额度单位是**美元**（`max_budget` 的 OpenAPI 描述原文 "in USD"），令牌只有 `tpm_limit` / `rpm_limit`（每分钟速率），没有「月度令牌额度」。
- 原生 pip 装法比镜像多一层：要 `litellm[extra_proxy]` + `prisma generate`，且**没有数据库就建不出虚拟 Key**（`POST /key/generate` → 500）。
- 结论：**网关不换**，Bifrost 保留（令牌原生、零外部依赖、可原生安装、项目层不存在的代价更小）。

**C. 部署口径：不用容器，直接跑**（方案 01 §9 / §13，实施文档 03）

- 方案 §13「部署」从 Docker 改成「直接运行，不用容器」；「模型网关」改成「Bifrost（开源版，官方原生二进制）」。
- 方案 §9 新增「部署方式」行；「管理接口的凭据」改写为 setup token 头；「首次初始化」改为不建管理员、全程用 setup token；「不给 Bifrost 写插件」改成「官方发布的原生版本」。
- 实施文档 03 文档头的「网关接口依据」补上「镜像测一轮 + 原生安装复测同一组行为，结论一致」。

**D. 项目级额度下线**（用户拍板）

- 理由：项目额度要落网关的 Project 层，而开源版 Bifrost 没有这个资源（见 A）；项目在产品里保留为**协作容器**（文档、任务、成员名单），但不再有模型额度语义；需要项目级预算时**用部门（小组）承载**。
- 实施文档 03：删 FEAT-A08-06 / A08-07（项目额度列表、调整项目额度）、FEAT-A19-09 / A19-10（按项目维度、项目额度明细抽屉）共 **4 个功能点（131 → 127）**；§5.5.0.2 标题改「三层额度」并删 Project 行；§5.5.0.3 删两行落点与两条 Project 语义；§5.5.0.5 第 2 条改写；D3 改写并新增裁定 **D23**（第一版只做企业/部门/成员三层，全部落网关硬拦）；§14.2 的 Q2、Q4 删除；错误码 `42202` 改写、`42204` 整行删除（编号不重排）；实体表删「项目额度 project_quota」；`quota.allocated.projectTokens`、`projectQuotaTotal` 字段删除；A-08 页由五块变四块、功能点 9 → 7，A-19 由四个维度变三个维度、功能点 12 → 10。
- 原型：`data/mock.js` 删 `projectQuotas` 数组与导出；`admin/a-08-models.html` 删整块「项目额度」卡片与相关弹窗/函数/CSS；`admin/a-19-usage.html` 删「按项目」标签页与项目额度明细抽屉；`platform/p-03-enterprise-detail.html` 已分配只算部门额度、toast 文案改口径；`overview.html` 描述改口径（页数仍 27，项目额度没有独立页面）。
- 方案 01 §18 后续版本加一条「项目级额度」留到第二版。02 文档无需改（本就只写「按部门、成员的额度和限流」）。

**E. 顺手修的旧瑕疵**

- 数据交互图：交互清单标题写「18 条」实为 17 行 → 改 17；组件清单里「回调网站 IAM（⑲）」的 ⑲ 在上一轮重编号后已不存在 → 改 ⑰；计量与对账那行「四维度汇总 / 按人·项目·部门·企业」→ 改「三维度汇总 / 按人·部门·企业」。四件套（md/svg/png/html）由 `/tmp/etude-impl/build-diagram.js` 重新生成一致。
- 实施文档 §13 的 A8 行「四维度差异为 0」→ 「三维度差异为 0（成员、部门、企业）」。
- `/tmp/etude-gw-check.mjs` 已过期：删掉 12 项项目额度断言，「已分配 1.31 亿 / 未分配 6900 万」改「1.25 亿 / 7500 万」，`?tab=project` 深链改普通页溢出检查。**PASS 16 / FAIL 0**。

**发布与验收**

- 原型全页面审计 `/tmp/etude-lead-audit.mjs`：**有问题的页面 0**；`/tmp/etude-gw-check.mjs`：**PASS 16 / FAIL 0**。
- 实施文档 03 功能点核对：FEAT 块 **127** 个（唯一编号 127），与 §12 表内「合计功能点 127 个」一致。
- 已原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`）。线上核对：a-08 / a-19 / p-03 / mock.js / app.js 的「项目额度 / 项目内成员 / projectQuota」字样为 0；A-08 显示「已分配（部门）」；overview 27 页；`data-flow.html` 含「三维度汇总」「⑰」；`a-18-confirmations.html` 与 `a-09-knowledge.html` 仍 404。

**仍未拍板**

- ~~**客户端上报 token 要不要删**~~（已于第 7 轮拍板删除，见下）。

## 第 7 轮（2026-12-23）：删掉客户端上报 token，计量以网关为唯一事实来源

**用户拍板**

- 「删掉客户端上报」——删掉 FEAT-CLIENT-5 `POST /api/client/tasks/{taskId}/usage`（客户端上报每次对话的 token 量）。至此项目级额度、客户端上报两条「自造第二份数字」的支线全部清掉。

**裁定 D24：计量以网关为唯一事实来源**

- 企业（Customer）/ 部门（Team）/ 成员（虚拟 Key）三层的已用令牌与额度执行**全在网关侧**（`rate_limit.token_max_limit` + `token_current_usage`，超限由网关直接 429）；网站侧只读数展示，不自算。
- 客户端**不再上报 token**；任务级令牌明细改为随 model 事件上报（`POST /api/client/tasks/{taskId}/events` 的 `payload` 带 `tokensIn`/`tokensOut`），由事件流算出 `usage` 投影，符合方案 §7「投影可从原始事件重算」。这些数字**只作展示，不参与额度计算**。
- 验收 A8 改写（编号不变）：「额度与账单以网关为准：三层已用令牌取网关的令牌窗口用量，超限由网关拒绝；客户端事件里的令牌数只作任务级展示，不参与额度计算」。原写法「网关用量与事件用量一致」是自造的伪命题——网关按请求计、事件按对话计，数学上不可能相等。

**实施文档 03 的改动**

- 删 FEAT-CLIENT-5「本机任务上报模型用量」整节；FEAT-CLIENT-4 的 `payload` 说明补令牌字段与其「只作展示」的定位。
- §12 接口总表删 `POST /api/client/tasks/{taskId}/usage` 行；§12 页面对照 CLIENT 行 8 → 7；§13 A1 行接口列表去 usage；§13 A8 行按上面改写。
- §11.1 实体表 usage 来源改为「从会话事件流算出（model 事件里的 tokensIn/tokensOut）；只作任务级展示，不参与额度计算」；§5.5.0.3 改「不再用于对账」；§5.5.0.5 追加第 4 条（客户端不上报）；§6 通用约定「会话事件与模型用量上报网站」→「会话事件上报（model 事件里带令牌数）」。
- 功能点 **127 → 126**（FEAT 块、§12 表内求和、文中声明三处一致）。

**方案 01 的改动**

- §7 规则加一条「会话事件里的令牌数只用于任务级展示；额度与账单以网关为准，usage 投影可从原始事件重算」；§9「用量对账」→「用量与对账」（三维度汇总、以网关为准、不拿客户端数去对）；§16 A8 改写（编号不变）。

**数据交互图（四件套重生成）**

- 交互 ⑪ 去掉 `POST /api/client/tasks/{taskId}/usage`，描述改「会话事件（…；model 事件带本次调用的令牌数）」，SVG 箭头标签改「会话事件（含令牌数）」，读图要点 ⑪/⑯ 改写。编号与条数（①–⑰ / 17 条）不变。
- 四件套（md/svg/png/html）由 `/tmp/etude-impl/build-diagram.js` 重新生成一致。

**原型的改动**

- `admin/a-17-task-detail.html` 的模型调用明细卡副标题加「· 额度以模型网关为准，这里是任务内的调用记录」。
- docs 01–03 不随公网站点发布（只发图）。

**发布与验收**

- 原型全页面审计 `/tmp/etude-lead-audit.mjs`：**有问题的页面 0**；`/tmp/etude-gw-check.mjs`：**PASS 16 / FAIL 0**。
- 功能点核对：FEAT 块 **126**（唯一 126）= §12 表内求和 126 = 文中声明 126；逐页声明与实际块数一致。
- 已原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`）。线上核对：a-17 含「额度以模型网关为准」；`data-flow.html` 的「tasks/{taskId}/usage」为 0、含「会话事件（含令牌数）」；a-08 / a-19 / p-03 / overview 的「项目额度」为 0。

**仍未拍板**

- 实施文档 §14.2 待拍板清单剩余条目（编号不重排，Q2、Q4 已删）：Q1 单日令牌上限落点、Q3 原型待补入口清单（A-13 项目改/删、A-14 成员与角色编辑、A-16 发起任务缺指令输入框、A-19 导出走后端按钮、P-03 改企业名称与备注）、Q5 额度周期、Q6 虚拟 Key 宽限期、Q7 日志导出格式、Q8 平台运维身份、Q9 验收编号体系、Q10 F-1107 导出开关无规格。

## 第 8 轮（2026-12-24 凌晨）：实测「部门月窗口 + 成员日窗口」能共存 → Q1 有新解

**背景**：第 7 轮立了 D24（计量以网关为唯一事实来源），但 §8.5 仍写「单日令牌上限由网站侧执行、客户端自查」——这两条互相打架。本轮把 §8.5 的前提重新实测了一遍。

**实测（原生 Bifrost + 假上游，数据落 /tmp/etude-impl/bifrost-npx）**

1. **`token_reset_duration` 支持 `1d`**：建虚拟 Key 时给 `rate_limit={"token_max_limit":100,"token_reset_duration":"1d"}`，网关直接接受不报错；第 2 次请求 429，消息 `token limit exceeded (1801/100, resets every 1d)`。`1M` 早前也实测过（`resets every 1M`）。
2. **三层各自独立、各有各的窗口与计数器**。建「企业 1M/1000000 + 部门 1M/100 + 成员 1d/100000」三层，一次 1801 令牌的请求后，`GET /api/governance/rate-limits` 里三条记录分别是 1801 / 1801 / 1801，**窗口长度互不影响**。
3. **先检查后计数**：第 1 次请求时部门计数器还是 0 → 放行（并把 1801 计进去）；第 2 次请求时部门计数器 1801 > 100 → 429 `rate limit violated for team probe-team-monthly: [token limit exceeded (1801/100, resets every 1M)]`。把部门上限提到 100000 后请求恢复 200，说明部门 1M 与成员 1d 是两条独立记录、各自计数、互不消耗。
4. `calendar_aligned` 字段在企业/部门/虚拟 Key 三处都有，语义是「把重置对齐到日历边界」；字段能被接受并保存，但**重置点不对外暴露**，本轮没观察到实际重置时刻，只能确认开关生效入口存在。
5. OpenAPI（`/tmp/etude-impl/bifrost-openapi.json`，企业版规格）里美元预算的 `reset_duration` 枚举是 `["1h","1d","1w","1M","1Q","1Y"]`；令牌窗口侧的 `token_reset_duration` 是自由字符串（`CreateRateLimitRequest` 里无 enum），实测 `1d`、`1M` 均生效。

**结论：§8.5 的前提「网关每实体只有一个令牌窗口，无法同时挂月和日」只对*同一实体*成立，而我们有三层**

- 成员层用 `1d` → **单日令牌上限落网关硬拦**，不用网站侧记账、不用客户端自查。
- 部门层、企业层用 `1M` → 月度额度照旧落网关硬拦。
- 代价：**成员没有「个人月度上限」**（但成员月度用量仍能从网关日志 `GET /api/logs/stats?virtual_key_ids=` 查到，只是设不了上限）。而原型 mock 现状本来就是「部门月度额度 + 成员每日令牌上限」，本来就没有成员月度额度 → 不新增缺口。

**用户拍板：只留三层月度，不做单日上限**

- 选项：「只留三层月度，不做单日上限」——第一版额度只有企业/部门/成员三层的**月度**令牌额度，**单日令牌上限这个功能整个砍掉**，不引入「网站侧另记一本日账」的第二份数字（与 D24 冲突）。

**落地（新裁定 D25）**

- 实施文档 03：
  - §2.4 字段表删 `dailyTokens`；§5.5.0.2 实体表 `rateLimits` 只留 `rpm`、`monthlyTokens`；§5.5.0.3 落点表删「成员 dailyTokens」行，并写明「三层窗口长度统一为月」「第一版不做单日令牌上限」。
  - §5.5.0.5 第 1 条改写（单日上限已裁定不做）；§8.5 重写为「令牌窗口的分工」，补实测结论（`1d` 可用、三层独立、先检查后计数）。
  - FEAT-A08-03/04：入参出参删 `dailyTokens`，弹窗只剩「月度令牌额度、每分钟请求数」；FEAT-A19-05/06：`dailyTokensLimit` → `monthlyTokensLimit`，`remainTodayTokens` → `remainMonthTokens`，抽屉「今日剩余」→「本月剩余」；FEAT-M-03 的 `limits` 段删 `dailyTokens`，`todayRemainTokens` → `monthRemainTokens`。
  - §11 实体表、§12 映射表（两处）、§14.1 新增 **D25**、D2 改写（推翻原「网站侧执行」方案）、§14.2 删 Q1、§14.3 提要补 D25。
  - 功能点数不变（126）——单日上限本来就不是独立功能点，是几个功能点里的一个字段。
- 方案 01 §18 后续版本加一条「单日令牌上限」（第二版再考虑）。
- 原型：
  - `data/mock.js` 的 `rateLimits` 删 `dailyTokens`（成员本来就有 `monthlyTokens`：owner 2000 万 / deputy 1500 万 / member 1000 万）。
  - `admin/a-08-models.html` 删「单日令牌上限」表格列与弹窗输入项，卡片副标题与弹窗提示、toast 文案同步改；表格列宽重排（成员 24% / 部门 11% / 月度 22% / rpm 17% / 操作自适应）。
  - `admin/a-19-usage.html`「每日令牌额度」→「月度令牌额度」，剩余改按「月度上限 − 30 天令牌」算，抽屉同步。
  - `me/m-03-my-usage.html`「每日令牌剩余/额度」→「本月令牌剩余/额度」，进度条改按本月用量率。
  - 全站 `dailyTokens` / 「单日」 / 「每日令牌」字样为 0（只余注释里「每日系列」这种无关说法）。
- 验收：`/tmp/etude-lead-audit.mjs` **有问题的页面 0**；`/tmp/etude-gw-check.mjs` **PASS 16 / FAIL 0**（脚本同步更新：删掉「单日 350 万」断言，改成断言该行**不含**「单日」）；mock 数值核对 12 名成员月度剩余全部为正。
- 已原地更新公网站点 `https://0cn1o2xjn5lyj.space.mcode.cn`（节点 ID `477037521035675`）。

**探针环境**

- 原生 Bifrost 实例已停（本轮自己起的 28081）；假上游 python 仍在 :18123。
- 复现命令：
  ```bash
  BIFROST_SETUP_TOKEN=probe-token-123 ~/Library/Caches/bifrost/v2.9.2/bin/bifrost-http-0 -port 28081 -app-dir /tmp/etude-impl/bifrost-npx &
  curl -s --noproxy '*' -X POST http://127.0.0.1:28081/api/session/setup -H 'X-Bifrost-Setup-Token: probe-token-123' -c /tmp/etude-impl/bf-npx.cookies
  ```
- 坑：虚拟 Key 要 `allow_all_providers: true`（或 provider_configs 里 `allow_all_keys: true`），否则报 `no keys found for provider`；provider key 的 `weight` 要 ≥1。

## 第 9 轮（2026-12-24）：HANDOFF 整体刷新，把当前真实状态写清楚

这轮没改原型和文档，只改这一个交接文件——前面几轮改了不少口径，但 HANDOFF 的头部还停留在 12-23 上午的样子，接手的人会按旧口径干活。

**改了什么**

- **头部信息表**：补实施文档（126 功能点、裁定 D1–D25）、数据交互图四件套、线上站点与节点 ID、线上页面数（27 页 + 图）、最近更新日期。
- **新增「当前口径基线」一节**（放在最前面）：网关用 Bifrost 不用 LiteLLM、部署不用容器、管理凭据用 setup token 头、额度只三层且全月度、单日上限不做、项目额度不做、计量以网关为唯一事实来源、客户端不上报 token、归属第一版不做。**写页面或文档前先对这一节，不要按旧记忆写。**
- **新增「怎么发布与验收」一节**：把散在历轮工作记录里的命令收拢到一处——`./deploy.sh` → 两个验收脚本 → 功能点计数核对 → `website_deploy` 的参数（`source_path` 必须用 `prototype/`、必须带 `node_id`）→ 数据交互图四件套重生成 + PNG 渲染 → 线上核对要带 `--noproxy '*'` 与 cache-buster。
- **阶段进度**：补第 7、8 两个阶段（规格收口、额度口径三连），阶段 6 标注「页面口径已收口，流程走查还没做」。
- **页面状态**：A-18 待确认事项改成「取消」（裁定 D22，线上 404 是对的，别去补页）；新增「已取消的编号」小节，列 A-09 知识库、A-18 待确认、A-03 添加成员（是弹窗不是页面）、FEAT-CLOUD-*。
- **约定**：原来写「`docs/` 下的三个文档不改」已过期——改成「做页面的代理不碰 `docs/`，`docs/` 由负责人按用户拍板改，改前先在对话里给判断和改法、用户点头再动」。
- **决定**：补 5 条最近拍板（网关不换、部署不用容器、项目额度不做、客户端不上报 token、单日上限不做），每条都带依据；跨页状态那条改成实际口径（业务数据不落盘，演示数据在 `sessionStorage` 的 `Etude.demo`）。
- **待决**：顶部加「当前待拍板」表（实施文档 §14.2 剩 Q3/Q5/Q6/Q7/Q8/Q9/Q10，每条附建议）；下面把已经过期的遗留条目逐条标注——「我的四页是占位页」「跨页联动机制待加」「本机/云端 5:5 口径」「M-02 待确认入口」「A-19 成员维度额度口径」等。

**没动的东西**：原型 27 页、`docs/01`–`docs/04`、线上站点都没动，也没重新发布（HANDOFF 不进发布目录）。

## 第 10 轮（2026-12-24）：用户一句「A-16 发起任务为什么还存在」查出三处规格问题

**问题**：用户问 A-16「发起任务」为什么还在。查证结论——**A-16 本身该留**（它现在是只读页：管理员看全公司员工的本机任务列表与统计卡，任务由员工在 PC 客户端发起，网站侧只做查看与统计），但顺着这一问查出三处规格问题。

**查证过程（实测，不靠记忆）**

- 原型 `admin/a-16-tasks.html`：页面副标题写着「第一版只支持本机任务：任务跑在员工自己的电脑上，由员工在客户端发起，网站侧只做查看与统计」；全站 grep「发起任务 / 新建任务 / 创建任务」**0 个按钮**（只有 A-14 项目详情里两句角色权限文案提到「可发起任务」）。实施文档 A-16 只剩 2 个功能点：FEAT-A-16-1 列表与筛选、FEAT-A-16-2 统计卡。
- 任务数据来源：实施文档 §5.7「任务表由客户端上报驱动」——员工在客户端发起 → 客户端上报会话事件 → 网站侧才有 task 行 → 管理员在 A-16 看得见。

**查出并已修的三处**

1. **Q3 里「A-16 发起任务缺指令输入框」是错的**（我写的）：原型根本没有发起任务入口，网站侧不需要这个表单。Q3 从 5 个入口改成 **4 个**（A-13 项目改/删、A-14 成员与角色编辑、A-19 导出走后端按钮、P-03 改企业名称与备注）。
2. **`POST /api/tenants/{tenantId}/tasks`（网站侧创建任务）是云端时代残留**：§12 接口总表与 §13 映射表的 A-14、A-16 四行都挂着它，但这两页的 7 个功能点一个都不用；而且它是 owner/deputy 权限，与「员工在客户端发起」身份对不上。**四行全部删除。**
3. **顺出一个真空白**：客户端只有 `GET /api/client/tasks/{taskId}` 与 `POST /api/client/tasks/{taskId}/events`，**没有「登记任务」这一步**，可这两个接口的错误码里都有「40401 任务不存在」——说明网站侧应该已有这行，却没有任何接口负责创建它。新增待拍板 **Q11**。

**Q11 的三个选项**（用户拍板）

- **A（推荐）** 新增 `POST /api/client/tasks`：客户端发起任务时登记（带标题、项目、指令），网站返回 taskId。
- **B** 不加接口，由首个上报事件（`type=start`）带任务元信息、网站据此 upsert 任务行。
- **C** 任务完全不上网站，A-16 整页取消（管理员只能看用量和日志）。

**同时改的**

- 实施文档 §5.7.4 标题下补一句「这一页是只读的：控制台不提供『发起任务』入口；任务行由客户端上报驱动（见 Q11）」。
- 实施文档 §14.2：Q3 行修正、新增 Q11 行（编号不重排，排在 Q10 之后）；`待拍板.md` 同步（Q3 改 4 个 + 新增 Q11 + 条数 7 → 8）。
- 本轮**没动原型与线上**（`docs/` 不随站点发布，HANDOFF 也不进发布目录），所以没有重新发布；功能点仍是 126。

## 第 11 轮（2026-12-24）：日志导出第一版不做（裁定 D26）

**用户拍板**：「不要做这个」——指 Q7 日志导出，第一版整个砍掉。

**改了什么**

- **实施文档 03**：删 FEAT-A20-04「导出日志（CSV）」整节（含接口 `POST /api/tenants/{tenantId}/logs/export`、请求/响应字段表）；A-20 页头声明「功能点 4 个」→「3 个」；§12 接口总表与 §13 映射表的 A-20 行删掉导出接口；§14.2 删 Q7；**新增裁定 D26**（日志导出第一版不做，理由：v1 审计归档需求弱、「模型调用」那类与用量导出重复）；D7 与 §5.5.0.5 第 3 条里「与日志导出一致」的措辞改掉（不再引用已不存在的日志导出）；Q10 的建议改为「只保留『导出用量』一类导出」；**功能点 126 → 125**。
- **方案 01**：§8 模块表「日志 | …可筛选可导出」→「可筛选（第一版不提供导出）」；§18 后续版本加一条「日志导出」。
- **原型**：`admin/a-20-logs.html` 删工具栏「导出」按钮、删 `onExport` / `hideExportNote` 函数、删导出提示条容器与 `.export-note` 样式、页头描述去掉「支持导出 CSV」。**A-19 的「导出用量」保留**（D7 已拍板走 `POST /api/tenants/{tenantId}/usage/export`）。
- **待拍板清单**：删 Q7，剩 7 条（Q3 / Q5 / Q6 / Q8 / Q9 / Q10 / Q11）。

**上一轮（第 10 轮）顺手修的**：`FEAT-A19-12 导出用量` 的校验行写着「第一版不新增后端导出接口…前端生成 CSV」，与 D7「服务端生成 `POST /api/tenants/{tenantId}/usage/export`」直接冲突——已改写成 D7 口径（服务端生成、UTF-8 BOM、≤10 万条）。

**验收**：原型审计「有问题的页面 0」；`/tmp/etude-gw-check.mjs` **PASS 16 / FAIL 0**；功能点 **125**（FEAT 块 = 唯一 = 声明）。已原地更新公网站点（节点 `477037521035675`），线上核对：a-20 的「导出」0 处、a-19 的「导出用量」1 处、a-20 HTTP 200。

## 第 12 轮（2026-12-24）：Q11 全部一起下线——第一版服务端不管任务（裁定 D28）

**用户拍板**：Q11 答「没有，因为暂时只有本地的任务，所以服务端不管这些」；追问范围后选「**全部一起下线**」。

**改了什么**

- **实施文档 03**（功能点 126 → **114**，删 12 个 FEAT 块）：
  - 整段删除 `### 5.7.4 A-16 任务`、`### 5.7.5 A-17 任务详情`、`### M-02 我的任务`、`FEAT-A-14-4 标签「任务」`、`FEAT-CLIENT-3 本机任务详情与状态`、`FEAT-CLIENT-4 本机任务上报会话事件`；A-14 页头 5 → 4 个功能点；§5.9 改为「三页：M-01、M-03、M-04。共 9 个功能点」。
  - 权限矩阵 / §2.4 / §3 接口总表 / §4 数据来源 / §6 通用约定与接口总表 / §11 实体表与状态机 / §12 总表 / §13 验收：删任务与会话事件相关行；§6 接口总表删 `GET /api/client/tasks/{taskId}`、`POST /api/client/tasks/{taskId}/events`（CLIENT 7 → 5）；A-01 首页删「运行中的任务」与 `runningTaskCount`；A-13 删「有未结束任务的项目不允许删除」；A-14 删 `taskCount` / `runningTaskCount` / 任务标签；M-01 抽屉删任务段与 `initiatedByMe`；A1/A8 验收行改写。
  - **新增 D28**；D24 改「不存任何任务级令牌明细」；D21 标注「已被 D28 取代」；D22 改「任务状态机随任务一并下线」；D23 项目协作容器改为「文档、成员」；§10 删「本机任务兜底」行；§13 开头删 D21 引用；§14.2 删 Q11。
- **方案 01**：§7「对话数据」整章改写为「第一版对话数据只在员工电脑本地」（表格四条：网站不存任务行 / 没有任务接口 / 任务级用量不存 / 对话数据在客户端本地；第二版云端执行时才回到三层存储）；§8 删「任务」；§10 工具改「读写在线文档、领放文档写锁」；§14 DSH 约束改「不经网站上送」；§15.1 写入范围删「任务」；§16 A8 改「客户端不上报令牌数」；§17 第 1 步删 Java SDK 驱动；§18 新增「网站侧的任务视图与任务接口」后续版本条目。
- **数据交互图**（17 条交互 → **16 条**，编号 ⑫–⑰ 顺移为 ⑪–⑯）：删 ⑪「会话事件」交互、网站内「任务服务」组件、`session_event` 存储块与「session_event 是唯一事实来源」读图要点；读图要点换成「任务与对话数据只在客户端本地」；③ bootstrap 清单删「任务」并改 `GET /api/client/bootstrap`；⑫ PostgreSQL 说明改「不存任务行与 session_event」。已重跑 `/tmp/etude-impl/build-diagram.js` 并重渲 PNG 四件套。
- **原型**（27 页 → **24 页**：删 `admin/a-16-tasks.html`、`admin/a-17-task-detail.html`、`me/m-02-my-tasks.html`）：
  - `assets/layout.js`：删「任务」菜单组、`M-02` 菜单项及 `RELATED` 里的任务相关条目（A-01/A-13/A-14/A-15/M-01/M-03/M-04 等）；`A-15` 相关页面改「项目 / 文档」。
  - `assets/app.js`：删 `Etude.demo` 并回 `MOCK.tasks` 的段落；注释改「新建项目 → 项目列表」。
  - `data/mock.js`：删 `tasks` 数组、`events/tools/calls` 辅助、`MOCK.tasks` 导出、`help.projectTasks`、`help.task` 及头部字段注释。
  - `admin/a-01-home.html`：删「运行中的任务」kv 与 `tasksRunning` 计算、指引文案删「发起任务」；`admin/a-13-projects.html`：删「最近任务」列与 `latestTask`、文案删「发起任务」、列宽重排；`admin/a-14-project-detail.html`：删任务标签、任务 kv 与 `renderTasks`/`openTask`、角色说明删「发起任务」；`me/m-01-my-projects.html`：删任务列、抽屉任务段、文案改「三页 / 17 页 / 24 页」；`overview.html`：页数 27 → 24、清单删 A-16/A-17/M-02、组计数 19 → 17 / 4 → 3；`login.html` 注释四页 → 三页；成员停用提示（a-02 / a-04 / `_components`）改「无法再调用模型」。
- **待拍板清单**：删 Q11，剩 5 条（Q3 / Q5 / Q6 / Q8 / Q9）。

**验收**：`/tmp/etude-lead-audit.mjs`「有问题的页面 0」（页表同步删三页）；`/tmp/etude-gw-check.mjs` **PASS 16 / FAIL 0**；功能点 **114**（FEAT 块 = 唯一 = 声明）。已原地更新公网站点（节点 `477037521035675`），线上核对：a-16 / a-17 / m-02 均 **404**；overview「24 页」1 处、a-16 0 处；layout 无 tasks 菜单；a-01/a-13/a-14/m-01 无任务残留；`data-flow.html` 无 `tasks/{taskId}/events`。

## 第 13 轮（2026-12-24）：待拍板 5 条按用户答案落实（D29–D33）

**用户拍板**（写在 `待拍板.md` 的「你的答案」里）：Q3 = A 四个入口全补；Q5 = A 只做自然月；Q6 = B 旧虚拟 Key 立即失效；Q8 = A 平台身份独立表 + 固定三项权限；Q9 = A 验收编号统一到 A1–A11。

**改了什么**

- **Q3 → D29（原型补四个入口）**：
  - `admin/a-13-projects.html`：行内加「编辑」「删除」→ 编辑弹窗（名称、挂靠部门、说明、状态，重名校验）与删除确认（说明项目下文档保留为孤儿、第一版不删在线文档实体）。
  - `admin/a-14-project-detail.html`：「成员与角色」标签加「编辑成员与角色」→ 弹窗（负责人下拉 + 成员/只读 `rosterPicker`，保存后归一化：负责人从成员/只读剔除，只读剔除成员，按三档重算）。
  - `admin/a-19-usage.html`：「导出用量」按钮从「只弹提示」改为按近 30 天演示数据生成 CSV（UTF-8 BOM）下载，与 `POST .../usage/export` 同口径。
  - `platform/p-03-enterprise-detail.html`：基本信息卡加「编辑企业信息」→ 弹窗（企业名称 ≥ 2 字、全平台不重名；备注 ≤ 200），只改本地内存。
  - 实施文档：FEAT-A-13-3/4、FEAT-A-14-6 的「页面待补入口」改成已补；**新增 FEAT-P-03-08 编辑企业名称与备注**（`PATCH /api/platform/enterprises/{tenantId}`），P-03 页头 7→8 个、§12 P-03 行 7→8 并加 `PATCH` 接口、**合计 114 → 115**；D7 / D18 文案更新。
- **Q5 → D30（只做自然月）**：§2.4 周期行加 `resetDuration`；P-03-02、A-08-01、A-08-04、A-08-05、A-08-09 响应 JSON 与字段表加 `resetDuration`（恒 `1M`）；§8.5 加执行要点；§11.1/§11.2 额度实体与周期状态机补齐；方案 §18 加「额度周期可选」后续版本条目。
- **Q6 → D31（旧 Key 立即失效）**：停用流程改为 `① 本地「停用中」+吊销令牌 → ② PUT virtual-keys {is_active:false}（立即失效）→ ③ DELETE → ④ 本地「已停用」`；同步改方案 §15.2 停用行与 A10、03 §8.1/§8.6/§9/§10/§13 A10 与 FEAT-A-02-02；**原生 Bifrost v2.9.2 实测**：置 `is_active=false` 后同一 Key 推理返回 403 `virtual key is inactive`，改回 `true` 恢复 200。
- **Q8 → D32（平台身份独立表）**：方案 §3.2 加规则行；03 §1.1 身份表、§1.2 令牌表加平台登录行、§1.3 权限矩阵后补说明、§11.1 加 `platform_admin` 实体、FEAT-L-01-01 落地页/错误/校验/`user.role`/`user.enterpriseId` 补平台分支；§5.2 登录说明补落地页。
- **Q9 → D33（验收编号统一）**：03 所有「验收」列的 R1–R6 改写成补充说明（不再出现 R 编号）；删 §13.2「原型侧验收编号（R 编号）」整节；§14.2 清空并写明「没有待拍板项」；§14.3 补记 Q5/Q6/Q8/Q9 的收口去向。
- **待拍板清单**：5 条全答完，全部落成 D29–D33；临时文件 `待拍板.md` 按它自己的说明「回答完就删」已移入废纸篓（2026-12-24 00:49）。

**验收**：`/tmp/etude-lead-audit.mjs`「有问题的页面 0」；`/tmp/etude-q3-check.mjs`（新写的入口交互脚本）**PASS 15 / FAIL 0**（A-13 编辑/删除、A-14 编辑成员、A-19 导出提示、P-03 编辑信息，均无 JS 报错）；功能点 **115**（FEAT 块 = 唯一 = 声明）；§12 P-03 = 8。

## 第 14 轮（2026-12-24）：客户端 Agent 写文档退到第二版（裁定 D34）

**用户拍板**：A-14 文档表的「Agent 写入中」徽标「可以接受」，但第一版 `agent` 只是数据模型里的枚举值、还没有对应逻辑；追问 FEAT-CLIENT-6 / 7 / 8 的去向后，用户选「**退到第二版**」。

**改了什么**

- **实施文档 03**（功能点 115 → **112**）：
  - §6 客户端接口：删 FEAT-CLIENT-6（Agent 领写锁）、FEAT-CLIENT-7（释放写锁）、FEAT-CLIENT-8（按块追加）三块与接口总表三行；§6 通用约定加「写文档」一行；第一版客户端只剩 FEAT-CLIENT-1、FEAT-CLIENT-2 与两个接口（`GET /api/client/bootstrap`、`GET /api/client/projects`）。
  - §7 改成「第二版接口（第一版不实现）」，下设 7.1 云端执行进程、7.2 客户端 Agent 写在线文档；三块规格原文移入 7.2，标题写成「第二版 FEAT-CLIENT-6 / 7 / 8」（不计入功能点合计）。
  - §5.7 硬规则 3、FEAT-A-15-2 校验、FEAT-A-15-5 请求与失败提示、FEAT-A-15-6 失败与补偿、§11.1 `lockedBy`、§11.2 写锁状态机、§13 A3：改成「第一版写锁只由网页端成员领放（FEAT-A-15-5 / 6），`agent` 只是第二版预留枚举」；§12 CLIENT 行 5 → 2，合计 115 → 112。
  - §14.1：D8 / D9 / D22 改写，**新增 D34**；§14.3 补记。
- **方案 01**：§4 两条规则（Agent 按块修改 / 同一文档同一时间只有一个写者）标第二版；§10 工具段改成「第一版 Agent 不读写线上项目里的在线文档，也不领放文档写锁」；§18 写块条目改成「读取不做、写块也退到第二版」。
- **数据交互图**（16 条 → **15 条**，原 ⑮ 删除、原 ⑯ 顺移 ⑮）：去掉「桌面客户端 → 在线文档服务：写锁 + 文档块」交互与箭头；组件清单 / 读图要点里 `⑯`、`⑰` 旧编号一并改成 ⑮；已重跑 `/tmp/etude-impl/build-diagram.js` 并重渲 PNG 四件套（备份 `build-diagram.js.bak-d34`）。
- **原型不动**：A-14 / A-15 的「Agent 写入中」徽标按用户「可以接受」保留（`mock.js` 的 `lockedBy: 'agent'` 就是枚举占位）。
- **HANDOFF**：头部 115 → 112、D1–D33 → D1–D34；口径基线加「客户端 Agent 写文档」一行。

**验收**：FEAT 块 = 唯一 = 声明 = §12 表内合计 = **112**；`#### FEAT-CLIENT-*` 只剩 1、2；§12 CLIENT = 2 个接口；数据交互图 15 行、无 `/api/client/documents`、无 ⑯/⑰ 残留；`/tmp/etude-lead-audit.mjs`「有问题的页面 0」、`/tmp/etude-gw-check.mjs` PASS 16 / FAIL 0。已 `./deploy.sh` 并原地更新公网站点（节点 `477037521035675`），线上 `data-flow.html` 核对：15 行、无 `/api/client/documents`、无 ⑯/⑰、有 D34。

## 第 15 轮（2026-12-24）：按方案栈开始搭——竖切一「最小 IAM + 在线文档」代码落地

**用户拍板**：先问「是不是可以先把 IAM 和在线文档搭建起来看看」，随后选「**按方案栈开始搭**」。范围确认：只做最小 IAM + 在线文档；不做控制台 24 页 CRUD、不做 Agent 写文档 / 写块（D34 已退二版）、不做 Redis / 多实例 / SSO / 知识库 / MCP。

**新增代码目录**（此前仓库只有 `docs/`、`prototype/`、`deploy.sh`；本轮不改原型、不改 01–04 文档、未发布公网）：

- `db/init.sql`：7 张最小表（`tenant` / `member` / `project` / `project_member` / `document` / `doc_lock` / `doc_content`）+ 种子（E-1001 星云智造、E-1002 云帆科技；M-1001 陈立 owner、M-1002 沈静 deputy、M-1004 林知远、M-1005 苏婉青、M-1006 韩思成、M-1007 吴倩文已停用、M-2001 周明远；P-2001 官网改版 / P-2002 移动端改版 / P-2003 品牌升级；DOC-3001–3005；密码统一 `etude1234`）。
- `server/`（Spring Boot 3.5.16 + sa-token 1.46.0，端口 8090，PostgreSQL 55432）：登录 / 退出、我的项目、项目文档、写锁（同人幂等 201、他人持锁 40901、只读 40302）、`POST /api/internal/doc-permissions`（服务间凭据 `X-Service-Credential`）、健康检查；错误体 `{error:{code,message,details}}`。
- `doc-service/`（Node + Hocuspocus 4.11 + `@hocuspocus/extension-database` + pg，WS 1235 / health 1236）：`onAuthenticate` 回调网站 `doc-permissions`，只读角色 `connectionConfig.readOnly=true`；正文存 `doc_content`；`scripts/seed-docs.mjs` 给 5 份种子文档写初始 Yjs 正文。
- `web/`（Vue 3 + vue-router + Vite 8 + Tiptap 3 + `@hocuspocus/provider` + yjs，端口 5174，`/api` 代理 8090）：登录（演示账号点击填入）、我的项目、项目文档、文档协作页（写锁按钮、3 秒轮询锁状态、只读提示、双标签页说明）；会话存 `sessionStorage` 以便同浏览器双标签页登录不同账号。
- 根 `README.md`：启动命令、端口约定、演示账号、双标签页协作五步、已验证项、已知简化。

**实测结论**：
- 接口曲线（curl）全过：未登录 401、登录、我的项目统计（2/1/1/0）、项目详情、文档详情、领锁 / 幂等 / 冲突 / 放锁、`doc-permissions` 三种角色。
- 协作核心脚本 `/tmp/etude-collab-test/test.mjs`（yjs + @hocuspocus/provider）：**PASS 9 / FAIL 0**——并发插入合并一致、只读成员写入被挡、断线重连正文仍在、无 token 被拒、跨企业成员被拒（注意该脚本会往 DOC-3001 写 `probe` 文本，跑完需清理并重跑种子）。
- 浏览器端到端 `/tmp/etude-e2e.mjs`（headless Chrome 四标签页）：**PASS 28 / FAIL 0**——登录 / 项目 / 文档页、写锁互斥、实时同步、只读拦截、写锁交接、刷新持久化、只读成员、错误密码、退出登录、无控制台报错。
- 前端 `npm run typecheck` 与 `npm run build` 通过。

**踩坑记录**：
- Hocuspocus v4 不能自定义 `onRequest` 直接写 response（会与内置 requestHandler 重复 `writeHead` 抛 `ERR_HTTP_HEADERS_SENT` 杀进程）→ health 用独立端口 1236。
- Yjs 未集成的类型不能写入（`Invalid access: Add Yjs type to a document before reading data`）→ 先 push 进文档再 `text.insert`。
- 测试预期两处修正（非实现缺陷）：我的项目默认按创建时间倒序；`/api/me/projects` 对 owner 开放在 D6 口径下只返回他参加的项目（陈立只有 P-2002）。

**已知简化（竖切一内，已在 README 记录）**：写锁只约束网页端按钮，文档服务按项目角色判只读、不逐条拦写锁；`updated_at` / `updated_by` 不随协作编辑更新；`/api/auth/refresh` 未做；sa-token 会话在进程内存，重启网站需重新登录。

## 第 16 轮（2026-12-24）：入库 git + 体验修补 + Markdown 源码协同（富文本 ⇄ Markdown 切换）

**用户要求**：① 先 commit；② Markdown 用「纯 Markdown 源码协同」方案（整篇源码放一个 `Y.Text`，CodeMirror / Monaco 绑定，marked / markdown-it 实时预览）；③ 保留富文本编辑器；④ 支持用户切换富文本或 Markdown。

**入库 git**（此前仓库不是 git 仓库）：`git init -b main`，新增 `.gitignore`（`node_modules/`、`server/target/`、`web/dist/`、`.deploy-site/`、`docs/reference/` 约 588MB 外部参考资料、`.DS_Store` 等）。基线提交 `32da0f5`「竖切一：最小 IAM + 在线文档」。本轮的 Markdown 功能另起一个提交。

**体验修补（用户反馈）**：
- 用户直接打开 `http://127.0.0.1:8090/` 得到 `{"error":{"code":"50000","message":"服务内部错误"}}`：网站是纯接口服务没有页面，`NoResourceFoundException` 落进了兜底 `Exception` 分支返回 500。修：`GlobalExceptionHandler` 单独处理 `NoResourceFoundException` → `404` + `40401 接口不存在`；新增 `HomeController` 把 `/` 302 到 `etude.frontend-url`（默认 `http://127.0.0.1:5174`），`application.yml` 加 `etude.frontend-url`。已重新打包、重启、验证（`/` 302、`/favicon.ico` 404 `40401`、`/api/health` 200、登录冒烟正常）。
- 登录页预填默认账号：`LoginView.vue` 的 `account` / `password` 默认 `lin.zhiyuan` / `etude1234`，打开直接点「登 录」即可；演示账号列表仍可点选切换。

**Markdown 源码协同 + 模式切换**：
- 依赖（`web/package.json`，精确版本）：`codemirror`、`@codemirror/state`、`@codemirror/view`、`@codemirror/commands`、`@codemirror/language`、`@codemirror/lang-markdown`、`@codemirror/autocomplete`、`@codemirror/search`、`y-codemirror.next 0.3.6`、`markdown-it 15.2.1`、`turndown 7.2.5`、`@tiptap/y-tiptap 3.3.3`；dev 加 `@types/markdown-it`、`@types/turndown`。
- **同一个 `Y.Doc` 三个字段**：`default`（`Y.XmlFragment`，Tiptap 富文本，原样保留）、`markdown`（`Y.Text`，Markdown 源码）、`meta`（`Y.Map`，`mode: 'rich' | 'markdown'`，文档级、所有在线的人同步）。都存进同一份 `doc_content.ydoc`，不改表结构。
- 新增 `web/src/markdown.ts`：`renderMarkdown`（markdown-it，`html: false` + `linkify`）、`htmlToMarkdown`（turndown，自定义规则：删除线 `~~`、下划线转纯文本、列表项压成紧凑写法 `- 一` / `1. 一`）。
- `web/src/views/DocView.vue`：状态栏（`.editor-bar`）右侧加「富文本 / Markdown 源码」分段切换（只有持锁人可用，非持锁人禁用）；Markdown 模式用 CodeMirror 6 + `yCollab(mdText, provider.awareness, { undoManager })` 绑定 `Y.Text('markdown')`，左侧源码、右侧 `markdown-it` 实时预览（监听 `Y.Text` 变化）；可编辑性用 Compartment（`EditorView.editable` / `EditorState.readOnly`）随写锁切换；隐藏的 Tiptap 编辑器用 `v-show` 保留（提供 schema 与同步）；侧栏加「编辑模式」一行；提示与验证步骤补 Markdown 说明。样式在 `web/src/style.css`（`.mode-switch`、`.md-editor`、`.md-pane`、`.md-preview` 等）。
- **切换转换**：富文本 → Markdown：`editor.getHTML()` → turndown → 覆盖 `Y.Text('markdown')`；Markdown → 富文本：`markdown-it` 渲染 HTML → 造一个 `div` 塞进去 → `PMDOMParser.fromSchema(editor.schema).parse(div)` → `prosemirrorToYXmlFragment(pmDoc, ydoc.getXmlFragment('default'))` 写回。模式切换写入用独立 origin `CONVERT_ORIGIN`，避免被 Markdown 编辑器撤销栈回退。
- **踩坑（真问题）**：一开始把「替换 `Y.XmlFragment`」和「`meta.set('mode','rich')`」放在同一个 `ydoc.transact` 里，结果刚写进去的新正文马上又变回旧的。原因：事务清理阶段先跑 meta 观察者，观察者同步调 `editor.setEditable(...)` 触发富文本绑定回写，此时富文本绑定还没把 Yjs 变化画到 ProseMirror，于是拿**旧的编辑器内容** `updateYFragment` 把新正文盖回去了。修法两处：① 替换 `Y.XmlFragment` 与改 `meta.mode` 拆成两个事务；② `meta.observe` 回调里用 `queueMicrotask` 延后到本次 Yjs 所有观察者（含富文本绑定）跑完再切视图。
- **验收**：`npm run typecheck`、`npm run build` 通过；Markdown 端到端 `/tmp/etude-md-e2e.mjs`（headless Chrome 双标签页）**PASS 20 / FAIL 0**（富文本→源码、预览、第二标签页自动跟随且只读、源码实时同步、只读拦截、原始 HTML 转义不执行 onerror、写锁交接后 B 改源码、切回富文本含新标题/列表且 A 自动跟随、刷新持久化、无控制台报错）；原富文本端到端 `/tmp/etude-e2e.mjs` 回归 **PASS 28 / FAIL 0**；Markdown 并发测试 `/tmp/etude-collab-test/md-test.mjs`（两可写客户端并发写同一 `Y.Text`）**PASS 5 / FAIL 0**（收敛一致、两段都在、只读成员重连读到完整源码）。
- 收尾：DOC-3001 清回种子正文并重启文档服务；README 补「富文本 ⇄ Markdown 源码」小节、验收与边界说明（双模式两字段互相覆盖、仅支持 StarterKit 用到的格式、模式由持锁人切换）。

## 第 17 轮（2026-12-24）：富文本编辑器加工具栏

**用户反馈**：富文本编辑器应该有很多功能，请显示出来（此前 Tiptap 只配了 StarterKit，没有任何工具栏 UI，只能靠快捷键）。

**改了什么**：
- `web/src/views/DocView.vue`：富文本模式（`v-show="mode === 'rich'"` 的容器内）加 `.rich-toolbar` 工具栏，18 个按钮分六组：撤销 / 重做；正文 / H1 / H2 / H3；加粗 / 斜体 / 下划线 / 删除线 / 行内代码；引用 / 无序列表 / 有序列表 / 代码块 / 分隔线；链接 / 清除格式。按钮 `:disabled="!canEdit"`（未领写锁整排禁用）；激活态用 `editor.isActive(...)`（@tiptap/vue-3 的 Editor 把 state 做成响应式，事务后自动刷新）；不配额外扩展，全部用 StarterKit 自带的 Bold / Italic / Underline / Strike / Code / Heading / Blockquote / List / CodeBlock / HorizontalRule / Link；撤销 / 重做走 Collaboration 的 `editor.commands.undo()/redo()`（Yjs 撤销栈）。
- 链接用 `window.prompt` 取地址，只接受 `http://`、`https://`、`mailto:`，否则在 `actionError` 横幅提示、不建链接；留空取消链接。
- `web/src/style.css`：`.rich-toolbar`、`.tb-group`、`.tb-sep`、`.tb-btn`（含 `.active` / `:disabled` / `.tb-glyph`）样式。

**验收**：`npm run typecheck`、`npm run build` 通过；富文本工具栏端到端 `/tmp/etude-toolbar-e2e.mjs`（headless Chrome）**PASS 21 / FAIL 0**：工具栏显示（18 个按钮）、未领锁禁用 / 领锁可用、加粗产生 `<strong>` 且按钮高亮、再点取消加粗、H2 生成二级标题、无序列表回车造两项并空项退回、斜体/下划线/删除线、非法 `javascript:` 链接被拦 + 合法 https 链接生成 `<a>`、代码块、清除格式 + 引用、分隔线、撤销/重做、切 Markdown 工具隐藏、切回富文本工具栏回来且格式正常、无 JS 异常。另用 headless 截图目视确认排版正常（工具栏在文档卡片顶部，窄宽度自动换行）。
- 收尾：DOC-3001 清回种子正文并重启文档服务；README 补工具栏与验收说明。

## 第 18 轮（2026-12-24）：文档图片——内嵌存储（不另起文件服务）

**用户问**：「现在不支持图片？」→ 我给了两条路（外链贴图 / 上传图片）→ 用户：「能否开启一个很小的开源的文件服务支持这种图片存储」→ 再补「或者内嵌一个」。

**选型结论**：不另起独立文件服务进程，也不引 Spring Content 这类内嵌库，图片存储直接内嵌进现有 Spring Boot 网站 + PostgreSQL（`file_object` 表存 `bytea`）：
- 少一个进程 / 端口 / 启动顺序 / 健康检查（独立开源小服务如 dufs / minio 都要多守一个东西，部署也不用容器）；
- Spring Content 3.0.17 虽然是现成的「内嵌开源库」（`spring-content-jpa-boot-starter` / `spring-content-fs-boot-starter`），但要额外引 JPA / Spring Data，且它自带的 REST 端点不经过现有 sa-token 登录校验，还得再包一层，反而更重；
- 自写两个接口（上传 + 读图）与现有 JdbcTemplate 风格一致，零新依赖。

**后端改动**：
- `db/init.sql`：新增 `file_object(id, tenant_id, document_id, name, mime, size_bytes, content bytea, created_by, created_at)` + `idx_file_object_document`，加入 DROP 列表（表数 7 → 8）；已在运行中的开发库用 `CREATE TABLE IF NOT EXISTS` 单独补建（没有整脚本 DROP 重建，DOC-3004 用户正文未动）。
- `Store.java`：加 `FileObject` 记录 + `insertFile` / `findFile`。
- `DocumentController.java`：`POST /api/tenants/{tenantId}/documents/{documentId}/images`（multipart 字段 `file`）——登录 + 同文档 `access()` 判可写（只读 `40302`）；空 `40004`（400）、超 5MB `40002`（413）、非 PNG/JPEG/GIF/WebP `40003`（415）；**类型按文件头魔数判定**（不信客户端 Content-Type，不接受 SVG）；文件 ID 为 `F-` + 32 位随机十六进制；返回 `{ id, url: "/api/files/F-…", name, mime, size }`；文件名去掉路径/控制字符、截到 120 字符。
- 新增 `FileController.java`：`GET /api/files/{fileId}`——**不校验登录**（`<img src>` 带不了 `Authorization` 头，前端令牌在 `sessionStorage`），靠随机 ID 不可枚举；响应 `Content-Type` 用库里存的 mime、带 `X-Content-Type-Options: nosniff`、`Cache-Control: public, max-age=31536000, immutable`；不存在 `40401`。
- `WebConfig.java`：`SaInterceptor` 的 `excludePathPatterns` 加 `/api/files/**`（第一版上线后读图仍 401 的原因就是这条，补上后 200）。
- `application.yml`：`spring.servlet.multipart.max-file-size: 6MB` / `max-request-size: 8MB`（控制器自己判 5MB）；`GlobalExceptionHandler` 加 `MaxUploadSizeExceededException` → 413 `40002`。

**前端改动**：
- 依赖 `@tiptap/extension-image@3.35.3`（与其它 Tiptap 同版本，精确版本）。
- `web/src/api.ts`：新增 `uploadDocumentImage(tenantId, documentId, file)`（multipart，不能走 `api()`，它会强制 JSON Content-Type）与 `ImageUploadResult`。
- `web/src/views/DocView.vue`：编辑器 extensions 加 `Image.configure({ allowBase64: false })`；工具栏最后一组加「图片」按钮（`!canEdit || uploadingImage` 禁用；隐藏 `<input type="file" accept="image/png,image/jpeg,image/gif,image/webp">`）；选文件后先在前端拦类型与 5MB，再上传 → `editor.chain().focus().setImage({ src, alt: name })` 插入；失败写 `actionError` 横幅。切 Markdown 时 turndown 默认规则输出 `![alt](src)`；切回富文本时 markdown-it 渲染的 `<img>` 由 ProseMirror 解析回 image 节点。
- `web/src/style.css`：`.image-file-input{display:none}`、正文 `.tiptap img` 与 `.md-preview img` `max-width:100%`、选中图片描边。

**验收**：
- `npm run typecheck`、`npm run build` 通过；后端 `mvn package` 通过。
- curl：201 上传 + 公开 GET 200 `image/png` 70 字节 `nosniff` + 字节一致；只读 403 `40302`；跨企业 404 `40402`；SVG 415 `40003`；5.5MB 413 `40002`；缺文件 400 `40004`；未知 ID 404 `40401`；未登录上传 401 `40101`。
- 浏览器端到端 `/tmp/etude-image-e2e.mjs`（headless Chrome 三标签页）：**PASS 21 / FAIL 0**——「图片」按钮未领锁禁用 / 领锁可用；真实鼠标点击弹出文件选择（`Page.fileChooserOpened` 拦截 + `DOM.setFileInputFiles`）；上传后正文出现 `/api/files/F-…` 图片节点并加载、alt 是原文件名、无错误横幅；读图 200/`image/png`/`nosniff`；第二标签页（苏婉青）不刷新看到图片且按钮禁用；切 Markdown 源码含 `![etude-test.png](/api/files/F-…)`、预览加载、B 自动跟随；切回富文本图片节点还在、B 跟随；刷新后仍在且写锁还在；SVG 与 5.5MB 被前端拦下；只读成员（韩思成）能看到图、按钮禁用、绕过界面调上传接口得 403 `40302`；三标签页无 JS 异常。
- 回归：`/tmp/etude-toolbar-e2e.mjs` 21/0、`/tmp/etude-md-e2e.mjs` 20/0、`/tmp/etude-e2e.mjs` 28/0。
- 截图 `/tmp/etude-image.png` 目视：工具栏多出「图片」按钮、图片节点在正文里。
- 收尾：DOC-3001 清回种子（1467 字节，Yjs 编码随 clientID 略有差异）、删掉测试上传的 `file_object` 行、`doc_lock` 只剩用户自己在 DOC-3004 的锁；文档服务已重启。README 补「图片（内嵌存储）」小节、接口、错误码、验收与边界。

**踩坑**：
- 读图接口第一次实测 401：`WebConfig` 的 `SaInterceptor` 拦了整个 `/api/**`，而 `FileController` 里没有 `StpUtil.checkLogin()` 之外的放行；在 `excludePathPatterns` 加 `/api/files/**` 后 200。
- headless 里用 `Runtime.evaluate` 调 `button.click()` 打不开文件选择（没有用户激活）→ 端到端脚本改用 `Input.dispatchMouseEvent` 真实点按钮坐标，配合 `Page.setInterceptFileChooserDialog` 才能拿到 `Page.fileChooserOpened` 的 `backendNodeId`，再 `DOM.setFileInputFiles`。
- 刷新后写锁仍在（存在库里），端到端脚本一开始把「结束编辑」按钮误当成「开始编辑」点掉，导致后面的图片按钮变禁用；改成只在按钮文字是「开始编辑」时才领锁。

**已知边界**（同步写进 README）：只支持工具栏上传 PNG/JPEG/GIF/WebP ≤ 5MB，不支持粘贴/拖拽上传与外链图片节点；删除正文图片不删 `file_object` 行（无孤儿清理、无管理界面）；上传判「对文档可写」、不强制写锁（与正文一致）；读图不校验登录（随机 ID 不可枚举）。

## 第 19 轮（2026-12-24）：写锁互斥 → 多人同时编辑

**用户反馈**：发来 DOC-3004 的截图——林知远 14:20 领的写锁一直没放（写锁不随关页释放），另一个账号（陈立，P-2002 负责人）打开只读到「文档正被『林知远』编辑，写锁释放后才能开始编辑」，问「奇怪了 不是可以一起编辑吗」。我解释：竖切一把写锁做成成员之间也互斥（前端 `canEdit = isMine`、`DocView.vue:96`），WS 层（`doc-service/src/server.ts:113`）本来就只按角色判只读。用户拍板：**改成多人同时编辑**。

**改动（只改前端 `web/src/views/DocView.vue` + `style.css`；后端、doc-service 没动）**：
- 编辑权改成按角色：`canEdit = computed(() => !!doc.value?.canWrite)`（企业 owner/deputy 或项目负责人/成员）；只读角色仍然只读。删掉 `isMine` / `lock` / `lockText` / `lockClass` / `startEdit` / `stopEdit` / `actionBusy` 及页头「开始编辑 / 结束编辑」按钮（`.doc-actions`）。
- 页头徽标改成「可编辑 / 只读」（`permissionText` / `permissionClass`）；横幅：只读角色照旧提示，可写角色提示「可以直接编辑；可写成员可以多人同时编辑同一份文档，修改实时合并」。
- 模式切换（富文本 ⇄ Markdown）不再要求持锁：可写成员都能切（`switchMode` 与两个分段按钮的禁用条件从 `!isMine` 改成 `!canEdit`；只读禁用）；切换后依旧经 `meta.mode` 让所有在线成员自动跟随。
- 侧栏「写锁状态」卡改成「协作状态」：编辑模式 / 协作通道 / 我的角色 / 我的权限（可编辑（多人同时）/ 只读）+ **在线协作者**（Yjs awareness：`provider.awareness.on('change', refreshOnlineUsers)`，按 名称|颜色 去重，显示 `在线 N 人：● 林知远 ● 苏婉青`）；「怎么验证多人编辑」步骤改写为同时编辑的流程。`style.css` 加 `.online-user` / `.online-dot`。
- 后端不动：`POST/DELETE .../locks` 与 `doc_lock` 表保留（第二版 Agent 写入 / 旧调用），详情接口照旧返回 `lock`，网页端不再用；DOC-3004 上旧的锁行没动（不再影响编辑）。`canWrite` 本来就在详情接口里，doc-service 的 `doc-permissions` 判 `canWrite` 也早已按角色，前端与 WS 层现在一致。
- 未改 `docs/01–03` 方案 / 实施文档（里面仍写着「同一份文档同一时间只有一个写者」/ FEAT-A-15-5/6 写锁流程）——本轮只落代码与 README / HANDOFF，要不要回写方案等用户定。

**验收**：`npm run typecheck`、`npm run build` 通过；新端到端脚本 `/tmp/etude-multi-e2e.mjs`（headless Chrome 三标签页：林知远=可写负责人、苏婉青=可写成员、韩思成=只读）：**PASS 24 / FAIL 0**——
- 两个可写账号打开 DOC-3001 即可编辑（contenteditable=true），页面无「开始编辑 / 结束编辑」按钮、徽标「可编辑」、工具栏 19/19 可用、模式切换可用；侧栏在线协作者从 1 人变 2 人（林知远、苏婉青）。
- 两人同时打字（各自在正文段落里 `Input.insertText`）→ 两边都出现两段文字（Yjs 合并）；B 用工具栏加粗 → A 实时看到 `<strong>B粗体</strong>`。
- A 点「图片」上传测试 PNG（真实鼠标点击 + `Page.fileChooserOpened`）→ A 插入 `/api/files/F-…` 且加载、B 实时看到。
- A 切「Markdown 源码」→ B 自动跟随且 `contenteditable=true`（以前只读）；源码含并发文字与 `![etude-test.png](/api/files/F-…)`；B 在源码里打字 A 实时看到；**B 切回「富文本」** → A 自动跟随、B 写的源码进富文本、图片节点还在。
- 再切 Markdown，两人同时改源码 → 两边收敛（两段都在）；A 切回富文本 → B 跟随且两段都在。
- 只读成员韩思成：徽标「只读」、不可编辑、工具栏与模式切换全禁用、能看到别人修改；绕过界面直接调上传接口 403 `40302`。
- B 刷新后仍可编辑，两人文字与图片都在；三个标签页无 JS 异常 / console.error。

**踩坑（都是测试脚本的，不是产品缺陷）**：
- 旧写锁流程的端到端脚本（`/tmp/etude-e2e.mjs` / `md` / `toolbar` / `image`）按「点开始编辑领写锁」写的，现在没有那个按钮，已不适用（保留作历史）。
- 测试里点正文 y+30 会落进 H1 标题里，导致并发文字插进标题、还把 B 的「【B同时写】」岔开成不连续串；改成点正文第一段 `<p>` 中间。
- 加粗测试一开始「点工具栏加粗 → 又点编辑器定位 → 打字」，点击编辑器会清掉 toggle 状态 → 改成先定位光标、再点加粗、直接 `Input.insertText`。
- 正文里有图片后，ProseMirror 会多渲染一个 `<img class="ProseMirror-separator" alt="">`（空段落占位），测试选择器 `querySelector('.tiptap img')` 会选中它（naturalWidth=0）；改成 `img[src^="/api/files/"]`。
- 收尾：DOC-3001 清回种子、删除测试上传的 `file_object` 行、文档服务重启；DOC-3004 的用户写锁与正文未动。

## 第 20 轮（2026-12-24）：图片支持直接粘贴（富文本 + Markdown 源码）

**用户问**：「不能直接粘贴图片吗」——此前只有工具栏「图片」选文件，⌘/Ctrl+V 粘贴截图不会上传。

**改动（只改 `web/src/views/DocView.vue`，README 同步）**：
- 图片上传逻辑抽成 `uploadAndInsertImage(file)`（工具栏选文件与粘贴共用）；新增 `imageFileError`、`clipboardImageFiles(event)`（从 `clipboardData.items` 里取 `kind=file` 且 `type` 以 `image/` 开头的文件）。
- **富文本**：`useEditor` 加 `editorProps.handlePaste: (_view, event) => handleRichPaste(event)`；剪贴板有图片 → `preventDefault()` 拦下默认粘贴，依次上传并 `setImage({ src, alt: 文件名 })` 插到光标处（多张依次插）；没有图片返回 `false`，普通文字 / HTML 粘贴照旧走 ProseMirror。
- **Markdown 源码**：`mountMarkdown` 时在 `cmView.dom` 上用**捕获阶段**监听 `paste`（`handleMarkdownPaste`），剪贴板有图片 → `preventDefault()` + `stopImmediatePropagation()` 拦下 CodeMirror 自己的粘贴，上传后在光标处 `dispatch` 插入 `![文件名](/api/files/F-…)` 并把光标移到后面；`unmountMarkdown` 时移除监听。
- 只读角色：`canEdit=false` 直接放行（不会上传/插入）；前端类型/5MB 校验与工具栏选文件一致；失败仍写 `actionError` 横幅。
- 编辑提示文案补一句「也可以直接粘贴截图 / 图片（自动上传并插入）」。

**验收**：`npm run typecheck`、`npm run build` 通过；新脚本 `/tmp/etude-paste-e2e.mjs`（headless Chrome 三标签页）：**PASS 13 / FAIL 0**——
- 富文本里在段落中合成 `ClipboardEvent('paste', { clipboardData: DataTransfer+File png })`：事件被 `preventDefault` 接住；上传后正文出现 `/api/files/F-…` 图片节点且 naturalWidth>0，alt 是原文件名；`GET` 该地址 200 `image/png` 70 字节；第二标签页（苏婉青）实时看到。
- 粘贴普通文字（`text/plain`）：文字照常粘进正文（我们的 handler 返回 false，由 ProseMirror 处理）。
- 切 Markdown 源码 → 在 `.cm-content` 合成粘贴图片 → 源码出现 `![md-shot.png](/api/files/F-…)`、右侧预览两张图都加载、B 的源码同步；切回富文本两个图片节点都在（alt：md-shot.png / paste-shot.png）。
- 只读成员（韩思成）粘贴图片：不上传、不插入（图片数量不变、事件未被 preventDefault）。
- 工具栏「图片」按钮仍可用；无 JS 异常 / console.error。

**测试说明**：headless 没法真正往系统剪贴板塞图，用 `new DataTransfer()` + `File` 构造 `ClipboardEvent('paste', { clipboardData })` 合成事件派发到 `.tiptap` / `.cm-content`，走的是与真实粘贴完全相同的监听路径（`handlePaste` / 捕获阶段 paste 监听）。第一次断言把「粘贴普通文字时 `defaultPrevented=true`」误判为失败——那是 ProseMirror 自己处理文字粘贴时调的 `preventDefault`，并非图片逻辑拦截，断言改为「文字确实粘进正文」。

**未做（边界）**：拖拽上传（把图片文件拖进编辑区）仍不支持；粘贴网页上复制的 `<img>`（剪贴板是 HTML 不是图片文件）不走上传、由编辑器默认解析。

## 第 21 轮（2026-12-24）：文档页布局放大 + Markdown 源码/预览分隔线可拖动

**用户要求**：「编辑器的面板要放大；预览与编辑之间的分割线要能左右移动」（附了 1900 宽屏截图：主容器 1120px 居中，两侧大片空白，Markdown 左右两栏等宽且分隔线不可拖）。

**改动（前端 `web/src/views/DocView.vue` + `web/src/style.css`）**：
- 文档页 `<main class="container container-wide">`；`style.css` 新增 `.container-wide { max-width: min(1760px, 96vw); }`（其它页面 `.container` 仍 1120px）。侧栏仍 280px，编辑卡片在 1920 视口下 1418px。
- 高度放大：`.doc-editor .tiptap` 从 `min-height: 440px` → `max(480px, 62vh)`；`.md-cm-host` / `.md-preview` 从 `height: 520px` → `clamp(520px, 66vh, 920px)`。
- Markdown 分栏从等宽 grid 改成 `grid-template-columns: minmax(0, var(--md-split, 50%)) 10px minmax(0, 1fr)`：中间插入 `.md-splitter`（`role=separator`，`cursor: col-resize`，`touch-action: none`，带中缝小竖条 + hover 高亮）；删掉 `.md-pane + .md-pane` 的左边框（改由 separator 两侧边框）。
- 拖动逻辑（`DocView.vue`）：`mdSplit` ref 初始从 `localStorage['etude_md_split']` 读（20–80 之间有效，否则 50）；`startMdSplit(event)` 在 `pointerdown` 记录 `.md-editor` 的 rect，`window` 上监听 `pointermove` 算百分比（`Math.min(80, Math.max(20, Math.round(pct)))`）、`pointerup` / `pointercancel` 结束时写回 localStorage；拖动中给 `.md-editor` 加 `md-resizing`（`user-select: none; cursor: col-resize`）避免选中文字；每次移动调 `cmView?.requestMeasure()` 让 CodeMirror 重排。双击分隔线 `resetMdSplit` 回到 50%。拖动比例是本地偏好（localStorage），不写进 Yjs 文档。

**验收**：`npm run typecheck`、`npm run build` 通过；新脚本 `/tmp/etude-layout-e2e.mjs`（headless Chrome 1920×1080）：**PASS 17 / FAIL 0**——
- 主容器 1760px（class 含 `container-wide`）、编辑卡片 1418px、侧栏 280px、富文本编辑区高 616px（原 440）。
- Markdown 初始等宽 ratio 0.5（左 708 / 右 698）、`.md-cm-host` 与 `.md-preview` 高 655px、分隔线宽 10px。
- CDP 真实鼠标拖动：右拖 240px 左栏 708→949（ratio 0.67）、拖动中无选区、localStorage 写入 67；拖过头夹在 0.80、往左拖过头夹在 0.20；双击恢复 0.50（stored=50）；拖到 0.65 后刷新页面仍是 0.65（Markdown 模式也还在）。
- 拖动后在 Markdown 源码里输入文字成功、预览仍正常渲染（高 ≥ 600）、切回富文本正常、无 JS 异常 / console.error。
- 宽屏截图 `/tmp/etude-layout.png` 目视确认：两栏明显变大、中间分隔线可见。
- 收尾：DOC-3001 清回种子正文、文档服务重启（截图脚本连过一次，Yjs 重编码，内容仍是种子）。README「富文本 ⇄ Markdown」补布局说明、验收补布局条目；HANDOFF 记本轮。

## 第 22 轮（2026-12-24）：文档与原型按当前代码同步（已完成部分以代码为准）

**用户要求**：「把现在的修改同步到文档；对于已经完成的部分，让文档、原型，以当前代码为准保持一致」。

**改了什么**

- **`docs/01-总体方案.md`**：§4 规则表把「同一份文档同一时间只有一个写者」拆成三行——「编辑权按角色判定，成员之间不互斥」（owner / deputy 或项目负责人 / 成员可写，只读只看，网页端不领放写锁）、「写锁只留给第二版 Agent」（`doc_lock` + 接口保留给第二版 Agent 按块写入 / 旧调用，D34）、「图片内嵌在网站里」（`file_object` 表 `bytea`，PNG / JPEG / GIF / WebP ≤ 5MB，按文件头判定、不收 SVG，上传要登录且可写，读图不校验登录靠不可枚举随机 ID）；§13 技术选型加「文档图片存储：内嵌在网站自己的 PostgreSQL（`file_object` 表 `bytea`），不另起文件服务、不引额外依赖」。
- **`docs/02-控制台原型计划.md`**：A-15 行改为「文档列表（一张表，文档一律在线）；文档页示意：协作编辑区（富文本工具栏 / Markdown 源码 + 预览，分隔线可拖动）、协作状态与在线协作者、图片上传与粘贴」。
- **`docs/03-实施文档/README.md`**：
  - §2.3 错误码新增 `40002`（413 图片超 5MB）、`40003`（415 类型不支持）、`40004`（400 空文件）；§1.3 权限矩阵「项目、文档」行改为成员按角色（负责人 / 成员可编辑、只读只读），成员看不到控制台管理页，在线文档（A-15）按项目角色访问参加的项目；§3 资源总表加 `GET /api/files`（不校验登录）；§4 服务边界把在线文档（元信息、写锁、图片）归网站，正文存储 / 协作合并 / 连接鉴权归文档服务。
  - §5.7 硬规则三条 → 四条（第 3 条「编辑权与写锁」、第 4 条「图片」）；FEAT-A-15-1 响应示例 `lockedBy:null` / `agentBlocks:0`；FEAT-A-15-2 改名「打开文档页（文档元信息与可编辑徽标）」（`myRole` / `canWrite`、`lock` 照旧返回但不据此禁编辑）；FEAT-A-15-3 改名「右栏『协作状态』与在线协作者」（awareness，不再显示写锁持有者）；FEAT-A-15-4 编辑区按 `canWrite`、三字段 `default`/`markdown`/`meta.mode`、只读连接置只读；FEAT-A-15-5 / 6 标「保留接口，网页端不再使用」；FEAT-A-15-7 标「第二版，第一版不实现」；FEAT-A-15-8 补 `X-Service-Credential` 头、`role` 与非成员 40301、每次连接实时判定不缓存；**新增 FEAT-A-15-10 富文本工具栏与 Markdown 源码协同（工具栏 19 个按钮）、FEAT-A-15-11 上传文档图片、FEAT-A-15-12 读取文档图片**。
  - A-15 由 9 → **12** 个功能点、总数 112 → **115**；§11.1 实体表补 `doc_lock` / `doc_content` / `file_object` 三行；§11.2 写锁状态机补「网页端不再领放写锁」；§13 A3 用例改为并发合并 + 只读只读；§7.2 第二版说明与 §14.1 的 D8 / D9 / D34 改口径、**新增 D35「网页端编辑权与写锁」**、§14.3 补记。
- **`docs/04-数据交互图`（经 `/tmp/etude-impl/build-diagram.js` 重生成 `.svg/.md/.html`，Chrome 重渲 `.png`，四件套一致）**：PostgreSQL 说明改「图片 · 写锁 · 额度 · 日志」；④ 接口补 `POST .../images` 与 `GET /api/files/{fileId}`；⑪ 数据改「协同编辑（可写成员不互斥；在线协作者 awareness）」；⑫ 业务表加正文、图片对象；⑮ 接口说明改「实时判定，不缓存」；组件清单同步；交互仍 15 条、组件 18 个。
- **原型**：
  - `admin/a-15-document.html` **整页重写为已实现版**：权限为企业 owner / deputy（管理员）或项目成员（负责人 / 成员可写、只读只读、非成员无权限、平台身份不进）；页头返回项目 / 全部文档、标题 + 类型徽标 + 可编辑 / 只读徽标、编号 · 所属项目 · 我的角色 · 最近编辑；协作通道状态栏 + 「富文本 / Markdown 源码」分段切换；富文本 **19 个按钮**工具栏 + 隐藏 file input + `contenteditable` 编辑区；Markdown 模式左源码 `<textarea>` + 中间可拖分隔线（20%–80%，双击恢复 50%）+ 右实时预览；工具栏「图片」与富文本 / Markdown 源码粘贴读本机图片（PNG / JPEG / GIF / WebP ≤ 5MB，data URL 即时预览、不上传）；右栏「协作状态」（编辑模式 / 协作通道 / 我的角色 / 我的权限 / 在线 N 人 + 名字圆点 / 可编辑 N 人 · 只读 N 人）+「怎么验证多人编辑」5 步。**去掉**写锁按钮、写锁状态卡、「正在编辑的人」卡、Agent 写入块卡、「保存（演示）」与导出按钮。
  - `admin/a-15-documents.html`、`admin/a-14-project-detail.html`：页头 / 卡片副标题文案改为「可写成员可多人同时协作编辑，不领放写锁（写锁接口保留给第二版 Agent 写入和旧调用）」；列表列仍保留（对应代码 `ProjectDocsView` 与接口的 `lockedBy` / `agentBlocks`）。
  - `overview.html`：A-15 描述改「文档一律在线；文档页支持多人同时协作编辑、富文本工具栏、Markdown 源码与预览、图片上传/粘贴」。
  - `data/mock.js`：注释口径改为 `lockedBy` 第一版恒 `null`、`agentBlocks` 恒 `0`（第二版预留）；18 份文档数据全部 `lockedBy:null` / `agentBlocks:0`，`updatedBy:'agent'` 三处改回对应项目成员（DOC-3006 → M-1004、DOC-3012 → M-1009、DOC-3018 → M-1010）。
- **`README.md`**：方案与原型一行「112 个功能点」→「115 个功能点」（其余代码 / 验收 / 边界说明在上一阶段已与代码一致）。

**验收**

- 功能点计数：FEAT 块 **115** = 唯一 **115** = 文中声明 **115** = §12 表内求和 **115**。
- `/tmp/etude-lead-audit.mjs`：**有问题的页面 0**（含 `a-15-document.html`，1280 宽无横向溢出、无 JS 报错）。
- `/tmp/etude-gw-check.mjs`：**PASS 16 / FAIL 0**。
- 新脚本 `/tmp/etude-a15-doc-check.mjs`（headless Chrome，CDP 真实点击 / 拖动 / 合成粘贴事件）：**PASS 31 / FAIL 0**——页头徽标可编辑、工具栏 19 按钮、无开始 / 结束编辑与保存按钮、无写锁 / 正在编辑的人 / Agent 块卡片、可写横幅、在线协作者 2 人、1280 无溢出；工具栏加粗产生 `<b>`；切 Markdown 工具栏隐藏、源码含 `## 一、背景与目标`、预览 2 个 h2、无溢出；拖分隔线比例变大且夹在 80%、双击恢复 50%；Markdown 源码粘贴 PNG 插入 `![md-shot.png](data:image/png…)` 且预览加载、切回富文本图片节点仍在；富文本粘贴 PNG 插入节点；只读成员（韩思成 M-1006）徽标只读、`contenteditable=false`、19 按钮全禁用、模式切换禁用、横幅 / 权限只读、无溢出；平台身份无权限；全程无 JS 异常 / console.error。
- 截图目视（`/tmp/etude-a15-doc.png`、`/tmp/etude-a15-doc-md.png`、`/tmp/etude-a15-doc-ro.png`、`/tmp/etude-a15-docs.png`、`/tmp/etude-a14-docs.png`）：富文本 / Markdown 分栏 / 只读三态、列表与 A-14 文档标签排版正常。

**未做 / 遗留**

- 本轮只改文档与原型，**未提交 git、未重新发布公网站点**。
- 未实现的设计仍保留在 `docs/03` 中并标注：FEAT-A-15-9 导出（受 F-1107 控制）、FEAT-A-15-7 块级读取与 Agent 写入块（第二版）、§7.2 客户端 Agent 写文档（第二版）。原型列表 / 项目详情仍保留「写锁」「Agent / Agent 写入」列以对应接口字段与后续功能开关；导出按钮仍只在原型列表 / 项目详情出现（已实现文档页无导出）。

## 第 23 轮（2026-12-24）：模型密钥改为「每家企业自配、控制台能读能改」（裁定 D36，原型 + 文档先行）

**用户要求**：「应该是每家企业自己配置自己的（密钥）；你顺便看看原型对不对」→「错了啊，控制台可以不保存，但一定要能读能改；我不会去打开 bifrost 的控制台的」→「改吧」。本轮只改原型与 `01/02/03/README/HANDOFF` 口径，**未写后端/前端业务代码**（等原型确认后再实现）。

**改了什么**
- **原型**：
  - `admin/a-08-models.html`：新增「供应商与密钥」卡（企业月度额度卡下方、模型列表上方）：列出本企业密钥（供应商、名称、掩码、接口地址、可用模型、启停状态、编辑/启停/删除），「+ 添加密钥」弹窗（内置 provider 下拉、名称、API Key 密码框仅本次提交、接口地址可选并提示供应商级共享、可用模型白名单、启用勾选）；编辑时供应商锁定、Key 留空不换；启停/删除/增改实时联动下方「模型列表」（只列本企业启用密钥覆盖的模型，参考价与上下文长度标注网关目录）；可见范围保存提示下发到受影响成员虚拟 Key。
  - `platform/p-03-enterprise-detail.html`：删掉「供应商与模型密钥由平台统一运维」，改为「模型密钥由各企业在控制台 A-08 自行配置（真 Key 只存网关），平台在此只读查看本企业的密钥与映射」；密钥表按 `ent.id` 过滤只读本企业（含已停用 Key 的状态标签），不再显示别家企业密钥。
  - `data/mock.js`：`vendors` 改真实 Bifrost provider（`deepseek`/`openai`/`anthropic`/`gemini`），`models` 改真实模型 ID 共 8 个（`deepseek-chat` 等，保留上下文/参考单价与 `visible`），权重表与调用日志模型名同步（总权重仍 1.0，配置日志仍 10 条、总日志仍 50 条）；新增 `providerKeys`（带 `version`），E-1001 有 deepseek/openai 启用 + anthropic 停用共 3 把，E-1002 有另一把 `deepseek` Key（掩码 `sk-...77b2`），验证跨企业隔离；新增的配置审计示例替换原「更新企业名称」一条保持 10 条不变。
  - `overview.html`：A-08 简介同步含密钥配置。
- **文档**：
  - `docs/03-实施文档/README.md`：新增 FEAT-A08-10～14（列表+可配供应商目录、新增、编辑、启停/状态、删除），A-08 7 → **12** 个功能点，全文 115 → **120**（FEAT 块 120 = 唯一 120 = 声明 120 = §12 表求和 120）。FEAT-A08-02 改为按本企业启用密钥覆盖过滤真实模型；FEAT-A08-03 改为本地 `model_visibility` 规则（含 `version`）展开成员后只写 VK `provider_configs`（Bifrost v2.9.2 Team 无 `provider_configs`），修正与 §5.5.0.4「可见范围只写网关」的旧矛盾；§1.2/§5.5.0.1/§8.2 网关管理凭据统一为 `X-Bifrost-Setup-Token` + 受保护 `base_url` 用 `/api/session/login` 换 Bearer 会话（`POST /api/session/setup` 脚本初始化），删掉已被实测证伪的「`/api/api-keys` 建管理 API Key」；§8 明确 VK 必须显式下发 `allow_all_providers:false` + 非空 `key_ids`（本企业 Key），严禁 `["*"]`（默认不传 `provider_configs` 在 Bifrost 是拒绝一切）；`base_url` 为供应商级 `network_config.base_url`，冲突 `42201`；§9/§10/§11/§12/§13/§14 同步，新增裁定 **D36**；示例里的 `MD-5001`/`深言智能` 全部换真实模型与厂商；客户端 `FEAT-CLIENT-1` bootstrap 补 `gatewayUrl` 且 `models` 明确为「本企业密钥覆盖 ∩ 成员可见」。
  - `docs/01-总体方案.md`：§9 规则表加「供应商密钥归属与配置」「跨企业密钥隔离」「模型可见范围落点」，更新管理接口、受保护字段凭据（setup token + `/api/session/login` 管理员会话）；§15.2 补密钥与可见范围的事务顺序与补偿，拆出「额度、限流只写 Bifrost」。
  - `docs/02-控制台原型计划.md`：A-08 行描述更新；`README.md` 功能点数 115 → 120。
  - `docs/04-数据交互图` 未改：其「供应商密钥只存在网关里、推理时网关拿真 Key 转发」口径在 D36 下依然成立。

**验证**
- 功能点计数：FEAT 块 **120** = 唯一 **120** = 声明 **120** = §12 表求和 **120**；A-08 块数 **12**。
- `/tmp/etude-lead-audit.mjs`：**有问题的页面 0**（首轮曾抓到 A-08 尾部多一个 `)` 的 SyntaxError，已修复合并事件委托后复跑通过）。
- 新脚本 `/tmp/etude-a08-keys-check.mjs`（headless Chrome CDP）：**PASS 29 / FAIL 0**——本企业 3 把掩码展示、E-1002 密钥不出现；空表单校验拦截；新增 Gemini 受限模型后模型列表只多出白名单内那个、关闭弹窗后内存与整个 DOM 无 `value` 明文属性与明文串；编辑不换 Key 保留掩码、换 Key 更新掩码且无明文残留；停用/启用联动模型列表增减；可见范围空名单拦截与选 D-1001 生效；删除二次确认与模型恢复；切 localStorage 会话到 E-1002 只看到自己的 Key 与 `deepseek-chat`；member 无权限；P-03 按企业过滤无溢出；全程无 JS 异常/console.error。
- `/tmp/etude-gw-check.mjs`：**PASS 15 / FAIL 1**。唯一 FAIL 为脚本第 108 行写死了旧假厂商名 `深言智能 && 长空科技 && 海芯 AI`（原型已按真实厂商改名，属旧脚本预期过期）；其余 15 项（含 A-08 额度/限流原交互、A-19「1.83 亿」概览、P-03 映射/对账/无溢出）全部 PASS。
- 截图目视：`/tmp/etude-a08-keys.png`（A-08 密钥卡与模型卡）、`/tmp/etude-a08-key-modal.png`（添加密钥弹窗），排版与对齐正常。
- 已跑 `./deploy.sh` 同步本地 `.deploy-site/`（不入 git）。**未提交 git、未发布公网站点**；后端 `server/` 与前端 `web/` 未改动。

**下一步（待用户确认原型后）**
- 后端：迁移脚本建 `tenant_provider_key`（不含明文列）、`model_visibility`；`GatewayService` 扩展 Provider Keys CRUD（打码值回传保留原 Key）、VK `provider_configs`（`key_ids` + `allowed_models`）合并下发、管理员会话登录缓存；补齐成员创建/启用/换部门时下发 `key_ids`（现 `GatewayServiceImpl.createVirtualKey` 未传 `provider_configs`，按 Bifrost 默认会拒一切模型）；`provider-keys` 与 A-08 模型/可见范围接口。
- 在独立私有 Bifrost 实例（不碰 8080 共享实例）实测：真 Key 录入 → VK `key_ids` 绑定 → 推理放行/跨企业拒绝/停用 Key 拒绝/白名单拒绝、自定义 `base_url` 管理员会话流程。
