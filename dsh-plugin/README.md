# etude DSH 插件

给 DSH 用的 etude 插件，第一版先放在本 worktree 里，后面再拆成独立仓库。

- 设计/讨论：`docs/09-DSH客户端登录/讨论.md`、`docs/09-DSH客户端登录/方案.md`
- 当前状态：登录后会拉 bootstrap，把虚拟 Key 写入 DSH 凭据 `ETUDE_VIRTUAL_KEY`，并热注册 `etude` 模型路由。默认模型不自动切换，需在面板里点「用 etude 模型作为默认」。
- 登录流程（Host 半 `index.js`）：
  1. 从钥匙串（service `etude-login`，account `device`）取设备 ID，没有就生成 UUID 存进去
  2. 生成 PKCE（S256）的 `code_verifier` / `code_challenge` 和随机 `state`
  3. 在本机 `127.0.0.1` 随机端口起回环 HTTP 服务等 `/callback`
  4. 拉起系统浏览器打开 `${webUrl}/login?deviceId=…&redirectUri=…&state=…&codeChallenge=…&codeChallengeMethod=S256`
  5. 用户登录并在网页确认授权后，浏览器跳回 `127.0.0.1:<port>/callback?code=ac_…&state=…`
  6. Host 半校验 `state` 后调 `POST /api/client/auth/token`（授权码 + deviceId + code_verifier）
  7. 拿到 `accessToken` / `refreshToken` 后整条 JSON 存进钥匙串（account `session`），不写明文文件
  8. 用访问令牌拉 `GET /api/client/bootstrap`。虚拟 Key 明文只在登录后首次与轮换后下发；插件把拿到的值写入 `ETUDE_VIRTUAL_KEY`，后续 `value` 为 `null` 时沿用已存凭据，并注册 `etude` provider
  9. 退出登录调 `POST /api/client/auth/logout`，删除钥匙串里的 session（device 保留），并注销 provider、清掉 `ETUDE_VIRTUAL_KEY`
- 存储：macOS 登录钥匙串（通过 `/usr/bin/security` 存取，读写不弹框）；其他平台暂未实现
- 配置：默认 `serverUrl=http://127.0.0.1:8090`、`webUrl=http://127.0.0.1:5174`，可用环境变量 `ETUDE_SERVER_URL` / `ETUDE_WEB_URL` 或 cordis 配置覆盖
- 给其他插件的服务：Host 半 `ctx.provide('etudeAuth', { status, login, logout, refresh, getAccessToken, syncWorkspace, setDefaultModel })`；Client 半走 RPC 通道 `/etude-auth`（方法 `status` / `login` / `logout` / `refresh` / `accessToken` / `bootstrap` / `setDefaultModel`）
- 文件：
  - `package.json`：`dsh.bundle.patch` + `dsh.client` 声明；`engines.dsh` 对齐本机 DSH `^0.3.0-rc.5`
  - `cordis.patch.yml`：把 `etude-plugin` 插进 profile
  - `index.js`：Host 半（回环登录、PKCE、钥匙串、RPC、`etudeAuth` 服务）
  - `client.js`：Client 半（`window.__ModuleLoader__.load`，注册 `sidebar.panellist` 图标和 `main` 登录面板）
- 安装（DSH Desktop 要先完全退出）：
  ```sh
  D="/Applications/DeepSeek Harness.app/Contents/Resources/runtime/cli/bin/dsh"
  "$D" plugin --profile desktop add link:$PWD
  ```
- 卸载：`"$D" plugin --profile desktop remove etude-plugin`
- 开发检查：测试 profile `etude-test`（`"$D" etude-test`，http://127.0.0.1:3080）验证插件加载与登录面板。
