# Pocket Kit 开发索引

随身工具箱（`@local/pocket-kit`）：一个安装包，按业务分模块。按任务读取以下文档；详细约束与验证记录不堆在本索引。

**默认仍在 `@local/pocket-kit` 内迭代**：业务放入 `features/<feature>/` 并接入根包统一构建、安装和文档；功能需要不同 UI 入口或内置兼容桥，不构成拆包理由。

**但跨设备复用、生命周期独立、或与工具箱业务无关的插件，可以做成 `plugins/<name>/` 下的独立安装包**（当前：`plugins/accent` 实例配色、`plugins/aside-note` 旁边记、`plugins/file-preview` 原生右侧栏文件预览、`plugins/photo-lab` 修图工作台、`plugins/done-notify` 任务完成提醒、`plugins/shotdrop` 手机截图贴入附件）。判据是"它需不需要跟工具箱一起装"：只在一台机器上用的工具留在箱子里；要在多台设备各自启用/停用、或不想连带装箱子全部 Host 的，独立成包。独立包各自有 `package.json`、`cordis.patch.yml`、README 与构建脚本（无内联需求的纯源码包可直接把 `client.js` 作为 `./client` 导出，不强制 `dist/`），`dsh-plugin/` 根包不再导出它们，也不把它们打进工具箱产物。

**宿主启动安全：默认不直接修改 DSH npm/npx 安装目录里的内置插件产物。** 若确需宿主兼容补丁，先说明具体改动、启动风险及可验证回滚方案，并取得针对宿主改动的明确同意。语法检查、单元测试、安装返回 applied 都不等于浏览器启动成功；缺乏真实激活验证时不得宣称宿主补丁已验收。1.5.0 专用终端适配曾导致 Web boot 失败，已撤回，禁止重新应用 `dedicated-bridge.mjs`。

## 前端语言

- **只考虑中文。** 工具箱前端的标题、按钮、提示与新增功能默认统一中文，不为本项目新增多语言适配。文件名、目录名及用户数据不擅自翻译。
- **切换 DSH 账号：** 远程 HTTPS 域名登录会报 `account: protocol`（DSH 只接受本机 HTTP 回调）。按 [DSH 账号登录手册](docs/dsh-account-login.md) 用 SSH 隧道访问 `http://localhost:18888` 登录，完成后撤回临时 SSH 转发；不要改 DSH 监听或 Lucky。
- 除非用户主动说明，否则不要用浏览器进行测试。

## 执行效率：小改动、小验证、小范围部署

- **先限定范围，采用最小可行改动。** 按钮、文案、尺寸、入口调整不扩展成架构重构或新功能，不为了可选优化反复推演方案。
- **发现与读取按需进行。** 只查询本次改动真正需要的接口、文件与上下文；已确认且无变化的契约不要重复查。独立读取可以并行，相关检查尽量合并，避免零碎工具往返。
- **验证与风险相称。** 小改动先做相关语法、构建和针对性回归；涉及共享构建、注册或业务行为时补必要的完整验证。不要对未变代码反复运行同一套检查，也不能以追求速度省略鉴权、隐私、破坏性操作或启动安全验证。
- **仅改客户端时优先只更新客户端。** 按当前已确认的加载机制构建、重新加载载体并刷新原GUI；没有必要时，不卸载整个工具箱、不重启无关业务Host、不触发全profile依赖重装。不要把未确认的热更新当成部署成功。
- **最小化部署故障面。** 不因普通UI调整修改DSH内置产物；不得为了恢复一个入口，未经明确同意就扩大到会话机制、其他插件或安装环境。跨边界方案先说明风险；失败后优先恢复已知可用状态，停止叠加实验补丁。
- **文档简洁且准确。** 保留必要的重要决策、数据/API变化和实际验证结果，不为小改动重复铺陈历史、扩写无关文档，避免文档工作远超实现本身。
- **遇到阻塞及时说明。** 报告具体原因、已完成内容和最小下一步；需要改变其他插件或环境时先征得同意，不默默扩大工作量。若耗时明显超过任务规模，应主动交代主要时间花在哪里。
- **如实区分耗时与完成状态。** 区分实际实现、构建测试、依赖安装、等待用户验证和空闲时间；不得把工具只运行几秒描述为十几分钟的主要耗时，也不声称在没有任务运行时持续后台工作。安装成功、注册成功和实页交互验收分别报告。

## 按需阅读索引

- [架构与兼容边界](docs/architecture.md)：目录、客户端载体、Host 条目、稳定 API / 面板 ID。
- [独立入口 /toolbox](docs/standalone.md)：同源迷你壳，复用 `dist/client.js`；不替代 DSH 内入口。
- [开发与新增功能](docs/development.md)：实现流程、文档更新、构建验证及迁移待办。
- [安全与隐私](docs/security-privacy.md)：私人文件、凭据、打包、存储与日志；接触数据前必读。
- [移动端规范](docs/mobile.md)：手机主用的布局、触控、键盘与验收要求；修改 UI 前必读。
- 功能：[工具箱导航](docs/features/home.md) · [快捷访问](docs/features/shortcuts.md) · [连接测速](docs/features/network-speed.md) · [出门清单](docs/features/outing-checklist.md) · [音乐](docs/features/music.md) · [小爱音箱](docs/features/xiaoai.md)。
- 迁入功能：[进京证](docs/features/beijing-pass.md) · [健康](docs/features/health.md) · [终端](docs/features/terminal.md) · [记账单](docs/features/bill-manager.md) · [定时任务](docs/features/cron.md)。
- [Server酱 Max 通知指南](docs/notifications.md)：给用户发手机推送、在 `~/.scmax-key` 配置 SendKey、检查投递结果；官方发送格式见 <https://doc.max.ft07.com/guide/send-markdown.md>。
- [Server酱 Max 通知模板](docs/notifications-scmax.md)：SCMax 的 title/short/desp/tags 规范、任务完成/提问/授权/失败/定时五套 Markdown 模板，以及 `scopen` 跳回 DSH 会话的按钮写法。
- [会话深链（独立插件）](plugins/deep-link/README.md)：让 DSH 页面识别 `?session=…`，供 Android 客户端从 `dshagent://` 或 `scopen://` 跳到指定会话。
- [文件（独立插件）](plugins/files/README.md)：左侧栏主目录文件管理器，独立的所有者文件接口，不向 Agent 暴露主目录操作工具。
- [文件预览（独立插件）](plugins/file-preview/README.md)：原生右侧栏音频与视频播放、CSV 表格预览，视频经 Host 路由按 Range 分块读取；后续扩展其他文件类型。不随工具箱安装。
- [任务完成提醒（独立插件）](plugins/done-notify/README.md)：App 不在前台时，通过 Server酱 Max 推送任务完成、提问或授权提醒；标签为设备名加「任务完成」或「任务询问」，可带 `scopen` 跳回会话按钮。前后台由 Android Agent（`android/`）0.11.11+ 上报，无心跳、无客户端脚本、无中继。
- [旁边记（独立插件）](plugins/aside-note/README.md)：工作区/会话便笺、服务端持久化、原浏览器数据一次性合并与卸载前核对；2.0.0 起从工具箱抽出。
- [手机截图贴入附件（独立插件）](plugins/shotdrop/README.md)：`@local/shotdrop`，接收 Android Agent（`android/` 0.13.0+）发来的系统截图，由打开的页面放进当前会话输入框的附件区，不自动发送；内存单槽、不落盘。
- [右侧终端辅助按键](docs/features/terminal-touch-keys.md)：同包功能与本机内置终端扩展桥，DSH升级兼容限制。
- [实例配色（独立插件）](plugins/accent/README.md)：`@local/dsh-accent`，按实例在 index 注入 CSS 替换六个主题 token，并在输入卡左上角挂一枚设备名小标签；配置写在各自的 profile 补丁里。
- [临时问答（独立插件）](plugins/quick-chat/README.md)：侧栏顶部新建与原生新建快捷键均指向可配置的固定工作区；工作区行的「＋」不变。
- [会话工作区标签（独立插件）](plugins/session-workspace-label/README.md)：DSH Web 左侧栏「单列表」的会话行尾显示工作区名称，不改变排序或分组视图。
- [DSH 账号登录与切换](docs/dsh-account-login.md)：远程域名登录报 `account: protocol` 的原因、SSH 隧道登录步骤、错误对照与 SSH 转发回滚。
- [飞牛备份·百度网盘自动重新授权](docs/fnos-baidu-reauth.md)：授权入口在编辑器「备份目的地位置」而非卡片、前端触发链、本机到不了百度（必须在 NAS DSH 跑）、周一 12:20 定时任务设计。
- [飞牛 DSH 网关清理记录](docs/features/fnos-gateway.md)：专用源码与构建产物已撤回；飞牛应用待管理员卸载，实际 DSH、工具箱和 Lucky 保留。
- [五模块迁移记录](docs/utilities-migration.md)：数据核验、安装状态和功能差异。
- [音乐与小爱迁移记录](docs/music-xiaoai-migration.md)：数据保留、兼容路径、设备默认暂停及验证边界。迁移归档；日常操作以接下来的交接手册为准。
- [小爱音箱交接手册](docs/features/xiaoai-runbook.md)：涉及音箱客户端、离线点歌、监听、部署或排查时先读；包括声道布局、回声消除、静音门控的发声与播放阈值及部署回退。唤醒词校验须同步更新页面和 worker；识别文本仅留在各 worker 内存，不加入普通设备状态；唤醒运行统计只保存状态时长，时间条缩放复用当天分钟数据。
- [功能文档模板](docs/features/_template.md)：新增功能时复制，记录 API、数据、重要决策、生命周期及验证限制。

每次新增或修改功能，必须同步更新对应功能文档中的重要决策、数据/API、验证结果和限制；新增功能还要补本页索引。手机是主要使用场景，隐私文件不得进入 Git、发布包或客户端。

## 宿主修改：DSH 升级后需要重新适配

涉及 **DSH 宿主文件修改**的功能，不是仅更新工具箱插件即可恢复。**升级后的适配只在用户主动明确提出时进行**。不因发现 DSH 升级、补丁缺失或功能失效就主动适配，也不自动重打补丁；此前对旧版本的授权不延续为升级后的适配授权。用户接受升级后相关功能暂时不可用，应优先保持宿主正常运行。

收到适配请求后，先确认新版实际运行路径，再按对应文档检查兼容性、备份、适配和验证。禁止盲套旧补丁或用旧版整文件覆盖新版；涉及超出请求范围的宿主改动须另行取得明确授权。

- [终端按键桥升级适配与回滚手册](docs/terminal-bridge-upgrade.md)：原生终端辅助按键桥，含 Tab / Vim `:q` 固定编码、只检查/应用、SHA256备份与回滚；禁止恢复已撤回的 dedicated 故障适配。
- [会话搜索中文检索补丁手册](docs/session-search-upgrade.md)：FTS5 `unicode61` 下中文子串搜不到，按字切分 + profile 打开全文检索；含只检查/应用、SHA256备份与回滚、删索引重建顺序。

2026-11-26 按用户要求移除独立页面 token 登录宿主补丁、手册与非浏览器回归脚本，不再维护。

[安装迁移与验证记录](docs/migration.md)记录本次合包和回滚方式。架构规范不等于验收通过；以源码、根包脚本及实际执行记录为准。
