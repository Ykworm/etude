# tako-j DSH 插件

给 DSH 用的 tako-j 插件，第一版先放在本 worktree 里，后面再拆成独立仓库。

- 设计/讨论：`docs/09-DSH客户端登录/讨论.md`、`docs/09-DSH客户端登录/方案.md`
- 当前状态：最小验证版本 —— 侧边栏多一个 `tako-j` 图标，点开主面板里有一个「点我」按钮，点了弹 alert。
- 文件：
  - `package.json`：`dsh.bundle.patch` + `dsh.client` 声明；`engines.dsh` 对齐本机 DSH `^0.3.0-rc.5`
  - `cordis.patch.yml`：把 `tako-j-plugin` 插进 profile
  - `index.js`：Host 半（空壳，让 Loader 挂上这个包）
  - `client.js`：Client 半（`window.__ModuleLoader__.load`，注册 `sidebar.panellist` 图标和 `main` 面板）
- 安装（DSH Desktop 要先完全退出）：
  ```sh
  D="/Applications/DeepSeek Harness.app/Contents/Resources/runtime/cli/bin/dsh"
  "$D" plugin --profile desktop add link:$PWD
  ```
- 卸载：`"$D" plugin --profile desktop remove tako-j-plugin`
- 开发检查：测试 profile `tako-test`（`"$D" tako-test`，http://127.0.0.1:3080）验证过加载和 alert。
