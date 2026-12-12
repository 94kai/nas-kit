# Android Agent

装在 Android 手机上的 DSH（DeepSeek Harness）客户端，一个安装包、四个桌面入口：

| 入口 | 名称 | 进入 |
| --- | --- | --- |
| Agent | **Agent** | 保存的多个网址之一，悬浮球里新增、修改、拖动排序、一键切换 |
| 聊天 | **聊天** | 传话工作台：记录发往预配置的 DSH 工作区，收结果、答追问、切换话题复用 |
| 工具箱 | **工具箱** | 另一套链接列表，只按 HTTP(S) 直连加载，默认追加 `?toolbox=1` |
| Jot | **Jot** | 另一套链接列表，独立保存、不预置地址，按原样加载 |

三个网页入口共用 WebView 宿主、悬浮球、下载管理和登录 Cookie；聊天是独立原生界面。卸载任一入口等于卸载整个应用。App 只访问用户配置的服务，不修改 NAS 上的 DSH、Lucky 等服务。

## 能力

- WebView 内保留站点 Cookie，首次登录、2FA 由用户在该页面完成；不保存密码、不做原生 JS 桥、不跳过 TLS 校验（信任系统 CA 与用户自己安装的根证书）。
- 悬浮球（34dp 视觉 / 44dp 触控，可拖动、记住位置）展开「切换导航 / 刷新当前页面 / 下载管理」。
- 切换链接保留页面：同一入口里每个链接一个常驻 WebView（最多保留最近 3 个），切回去直接显示，不从零加载。
- 离开 Jot 入口或切走已加载的小记时，通知当前页面 `jot:background`；回来时通知 `jot:foreground`，方便网页每次返回只检查一次同步，无需重新加载。
- 页面保持：折叠屏展开/合拢等配置变化不重建 WebView；Activity 被系统回收重建时优先回到被回收前的页面地址（进程被彻底结束仍会重新加载整页）。渲染进程崩掉时就地换新实例回到原地址，不会连带把整个 App 杀掉。
- 返回键和 Android 13+ 返回手势：先收起菜单 → 网页后退 → 第一页确认退出。
- 下载：直接保存到公共「下载/DSH」，不弹系统「另存为」；下完弹提示，APK 可一键进入系统安装。网页 blob/data 导出、原生下载管理（最近 100 条、进度、取消、打开、分享、多选批量删除文件）；单文件 256 MiB。
- 前后台上报：`onResume` / `onPause` / 切导航时向当前 DSH 报一次 `POST /api/done-notify/presence`，供「任务完成提醒」判断；未装插件返回 404 时忽略。
- 深链：`dshagent://open?session=<会话 ID>` 打开 Agent 入口并定位到该会话，供推送或外部链接使用；需要 DSH 侧安装 `@local/dsh-deep-link`。Jot 提醒也可用 `scopen` 的 `jot=1&jotItem=<条目 ID>` 打开已保存的 Jot 入口并定位条目。
- 聊天入口直连飞书公网 OpenAPI，不需要中转服务或内网。顶部切换工作区（每个工作区对应一个 DSH 机器人），底部「新会话」新建话题、「续上次」继续当前话题、旁边箭头切换该工作区里 App 创建过的话题；多工作区、多话题可以同时运行。图片可拍照或从相册选取，发送后点缩略图可全屏查看；飞书话题里收到的图片和文件也会同步到 App，图片可全屏，文件可交给系统应用打开。图片和文件「保存」直接写入公共「下载/DSH」，可在系统文件管理器查看和分享；保存记录进入聊天顶部「下载」管理，并与 Agent 入口的下载共用，APK 保存后可直接安装。同一轮可以提交文字答案或选择选项，重新进入后可补收。发送后到这一轮结束前有一条低优先级等待通知；离开 App 后仍会按话题在后台轮询，有结果或追问时按工作区+话题用系统通知提醒（不依赖 DSH 可达）。返回键只退到后台，轮询继续。
- 截图提示（0.13.0+）：Agent 入口里 20 秒内的系统截图在顶部弹卡片，点「添加到附件」直接进入当前 DSH 会话输入框的附件区（需 DSH 侧独立插件 `@local/shotdrop`）。
- 从桌面打开已配置的聊天入口时，输入框自动聚焦并弹出键盘；键盘弹出后，聊天列表滚到最新消息。
- DSH 回复用原生 Markdown 渲染，表格可横向滑动；自己发送的文字保持原样。飞书卡片把代码围栏粘在正文行尾或漏掉收尾时，渲染器会先拆行再配对，不会把后面内容吞成代码块。
- 最近任务：四个入口各自是独立的文档任务（`documentLaunchMode="intoExisting"` + 独立 `taskAffinity`，并去掉与它冲突的 `singleTask`），卡片带自己的标题和图标；点桌面图标回到原来那个不用重载的页面。

## 构建与安装

本机一键出包（脚本在仓库内，机器无关、不含密钥）：

```bash
cd android && ./scripts/build-android.sh
```

脚本自动定位 JDK 17 与 Android SDK（也可用 `JAVA_HOME` / `ANDROID_HOME` 指定），复用 `.local/` 下的 Gradle 缓存与调试签名 key，产出 `:app:assembleDebug` + `:app:lintDebug`，APK 复制为 `.local/agent-<版本>-<时间>-debug.apk`。

`.local/` 被 Git 忽略，每台机器只需备好：

- `.local/debug.keystore` —— 与历史包一致的调试签名 key（密码/别名是 Android 调试 key 公开默认值：store 密码 `android`、alias `androiddebugkey`、key 密码 `android`；证书 SHA-256 以 `78:2A:FA` 开头）。它是 `.local/` 里人工传递的文件，新机器从任何已有它的工作副本复制；**不要**用本机 `~/.android/debug.keystore`——每台机器自己生成的那把都不同，打出的包无法覆盖安装。

需要 JDK 17、Android SDK Platform 35 与 Build Tools（AGP 8.9.0）；Gradle Wrapper 8.11.1 随仓库提供。默认 `applicationId` 为 `top.fnaio.direct`，与历史版本一致，可覆盖安装、保留 Cookie。

源码检查与策略测试：

```bash
cd android && npm test
```

包含 Node 静态/VM 测试和 Java 访问策略断言；没有 JDK 时 Java 部分自动跳过。编译通过不等于真机验收。

## 文档

飞书配置、使用说明、隐私边界与手机验收清单见 [Android 使用说明](docs/android.md#聊天入口)。
