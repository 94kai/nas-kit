# Android Agent 0.16.1

装在手机上的 DSH 客户端：Android 8.0+（`minSdk 26`，`targetSdk 35`），包名 `top.fnaio.direct`，推荐更新 Android System WebView。它不是 DSH 插件，不修改 NAS 上的 DSH、Lucky 或其他服务，只按用户保存的 HTTP(S) 网址直连访问。

## 四个桌面入口

| 入口 | 名称 | 图标 | 进入 |
| --- | --- | --- | --- |
| Agent | **Agent** | 深紫蓝 AI 星芒 | 保存的多个网址之一 |
| 聊天 | **聊天** | 青绿渐变对话气泡 | 原生飞书传话工作台 |
| 工具箱 | **工具箱** | 陶土色工具箱 | 另一套链接列表，默认追加 `?toolbox=1` |
| Jot | **Jot** | 墨绿底米白 J | 另一套链接列表，不追加任何参数 |

同一个安装包、同一份应用数据、同一套 WebView Cookie；卸载任一入口会卸载整个应用。四个图标都提供自适应（API 26+）与 Android 13+ 主题单色版本，系统圆形遮罩由自适应图标处理。

## 悬浮球与链接列表

页面没有顶部菜单。悬浮球是 34dp 半透明渐变圆面，触控区域 44dp；空闲不透明度 86%，按住或展开时变清晰。可拖动、位置保存本机，在屏幕边缘、展开、旋转和键盘变化时重新约束位置；它不申请「显示在其他应用上层」权限。

点击悬浮球向下展开：

1. **切换导航**（Agent）或 **切换链接**（工具箱 / Jot）：打开本入口自己保存的链接列表。
2. **刷新当前页面**：WebView reload，保留当前网页地址。
3. **下载管理**：原生下载记录面板。

列表操作：点按切换、左侧手柄拖动排序、右侧铅笔按钮或长按修改、修改页删除、底部「新增」。三套列表分别保存在私有偏好 `web_entry`、`toolbox_entry` 与 `jot_entry`（`items` JSON 数组、`active` 当前下标），互不覆盖；当前选中项会记住。球内点数表示本入口当前链接索引（1 起，10 个以上直接显示数字）。

- Agent 保存任意 HTTP(S) 网址，按原样加载；需要固定进入 DSH 会话页时可把 `?toolbox=0` 写进该条网址。网址不能含账号密码或 `#` 片段。
- 要给 DSH 输入 token，可先把带 `?token=…` 的地址保存并加载一次，登录后再改成无 token 地址；WebView 会保留登录 Cookie。token 只随该条记录保存在本机，编辑掉后不再保留，日志不记录 URL。
- 工具箱入口在网址没有 `toolbox=` 参数时追加 `?toolbox=1`，让 DSH 直接进工具箱页面（参数由随身工具箱 1.8.0+ 识别）；写了 `?toolbox=0` 或自带参数则原样加载。DSH 的 token 登录会重定向并丢掉参数，登录后重新打开一次入口即可。
- Jot 入口与工具箱同一套机制，但独立保存链接、不追加任何参数，也不预置地址；首次进入请点「新增」填写 Jot 的访问地址（例如 `https://…/app`，需 HTTPS 并信任其证书）。

## 页面保持

- 同一入口里的每个链接各有一个常驻 WebView：切换链接时已加载的页面只暂停、不销毁，切回同一链接直接显示原页面；最多保留最近使用的 3 个，超出的后台页面会销毁并在切回时重新加载。
- Jot 入口进入后台或切走一个 WebView 时，在暂停该页前向它发送 `window` 事件 `jot:background`；回到前台或切回保留的 WebView 时，恢复该页并发送 `jot:foreground`。只向带有 `data-jot-server` 标识的当前文档派发，供网页把同一次返回的焦点、可见性和原生通知合并成一次同步。事件不带内容，不注入原生桥。冷启动尚未加载的文档仍走网页自己的启动逻辑。
- 折叠屏展开/合拢、深色模式等配置变化由 Activity 自己消化（`configChanges` 覆盖 orientation、screenSize、smallestScreenSize、screenLayout、density、uiMode、keyboardHidden），不重建 WebView，页面保持在原位置。
- Activity 仍被系统回收重建时（低内存、后台被杀），先用 `WebView.saveState` 的历史恢复被回收前的页面地址，只有恢复不了才加载入口 URL；进程被彻底结束或任务从最近任务划掉后，整页仍会重新加载——Android 无法跨进程保留 DOM 和输入状态。

## 聊天入口

用于体重、心情、待办等随手记录。手机直连飞书公网 OpenAPI，以原来的飞书传话机器人身份发送；DSH 按专用群已有的工作区配置处理。手机不需要连内网、部署中转、访问 DSH，也不需要安装或登录飞书。

- **打开即输入**：从桌面进入已配置的聊天时，输入框自动聚焦并弹出键盘；键盘弹出后，聊天列表滚到最新消息。尚未连上飞书也可以先写草稿，连接后才可发送。从相册、相机或图片预览返回时不强制弹出键盘。
- **发送**：输入框左下角有「新会话 / 续上次」两项。已有可用话题时默认「续上次」，保留 DSH 会话上下文；没有话题时自动新开。选「新会话」只对下一条发送生效，此后恢复默认。回答追问时不显示这两项，答案总是回到原话题。
- **图片**：点输入区右侧「拍照」调用系统相机，或点「图片」从系统选择器选图；两种方式可混用，每条最多 4 张。发送前可预览、移除，也可以不写文字直接发。App 压缩为最长边不超过 2048 px、单张不超过 6 MiB 的 JPEG；点「发送」才上传，图片与文字合在同一条飞书消息中。草稿仅在本次打开期间保留；已经发送的压缩图片显示在消息气泡里，点缩略图全屏查看。旧版本仅记录图片数量，不能补出缩略图。回答追问只支持文字或选项。
- **收结果、答追问**：App 在前台轮询，DSH 的返回结果用原生 Markdown 渲染，支持标题、列表、任务勾选框、引用、代码、链接和可横向滑动的表格；用户自己的消息显示原文。DSH 追问时，直接点选项或在输入框提交文字答案；答案只提交给当前卡片，继续原任务，不受话题按钮影响。退出后 DSH 可继续运行；重新连接会恢复这一轮，也可以手动「补收」。没有后台推送。
- **发送异常**：只允许一轮待处理，不自动重发。看到发送未确认请先在飞书核对；「结束跟踪」只清除手机本地跟踪状态，不会取消 DSH。请不要在同一个话题里同时用 CLI 和 App 发起任务。
- **历史和凭据**：最近 40 个显示条目、话题和待收状态保存在 App 私有存储，按传话 App ID、群 ID、目标 App ID 隔离，不与 CLI 同步。App Secret 由 Android Keystore 加密保存；临时访问 token 仅在内存。安装包不含任何机器或账户的密钥，不导入或记录原始飞书卡片。

### 首次配置飞书直连

首次打开手机「聊天」时，点页面里的「配置飞书直连」；保存后可从右上角「设置」修改配置，旁边的「补收」只用于查询结果。按已经跑通的 `feishu-dsh-client` 配置填写：

| 手机字段 | 原配置字段 |
| --- | --- |
| 传话机器人 App ID、App Secret | 原凭据文件的 `app_id`、`app_secret` |
| 专用群 Chat ID | `chat_id` |
| DSH 机器人 App ID、Open ID、名称 | `target_app_id`、`target_open_id`、`target_name` |
| 工作区显示名称 | 可选，仅显示，**不参与 DSH 路由** |

目标 Open ID 要使用**传话机器人视角**的 `ou_…`，别填此前以用户身份查到的另一个值。专用群仍需在 DSH 侧绑定目标工作区，发送机器人和 DSH 机器人都在群中，并已开通原有的发送、读群消息与接收机器人 @ 权限。不使用个人用户 OAuth。点「保存并连接」只验证访问，不会发消息。

传话机器人需要 `im:resource` 才能上传图片，接收方 DSH 机器人需要有权限读取群消息中的图片；未开通上传权限不影响文字发送。不支持其他文件附件；可通过「Agent」网页入口发送。

## 外部网页与返回

- 当前网址同一 Origin（协议 + 主机 + 端口）内的页面在 App 内导航；其他 HTTP(S) 链接交给系统浏览器，自动跨站跳转先询问。
- 用户触发的 `target=_blank` / `window.open`：同源在当前 WebView 打开，外部交给浏览器；无用户触发的新窗口阻止；新窗口表单 POST 明确提示改用当前页面。
- `javascript:`、`file:`、`intent:` 等不通过原生链接路由启动；不会把 Cookie 或 Authorization 附加到外部 Intent。
- 返回键与 Android 13+ 返回手势：先收起菜单 → 网页有历史则后退 → 第一页确认退出。

## 深链打开会话

推送或外部链接可以用 `dshagent://open?session=<会话 ID>[&base=<URL 编码的 DSH 地址>]` 打开 Agent 入口并定位会话：

- 不带 `base` 时使用当前选中的 Agent 链接，`session` 参数会追加到该地址的查询串（保留已有 `token` 等参数）；
- 带 `base` 时使用它作为本次打开的 DSH 地址，不修改已保存的链接列表；
- 目标 DSH 的页面已经加载过时，直接调用页面里的插件切换会话，不整页刷新；页面里没有该插件时才回退到加载 URL；
- 会话由 DSH 侧独立插件 `@local/dsh-deep-link` 从页面的 `?session=` 参数读出后调用 `uiWorkspace.openSession` 打开；没装插件时只会打开 DSH 首页。
- 只接受 `session-` 开头、8–80 位字母数字与连字符的会话 ID；地址必须是原有规则允许的 HTTP(S) 无凭据地址。
- 也支持 Server酱 的 `scopen://top.fnaio.direct?session=…&base=…`：参数作为 Intent extras 传入，配合 Server酱 的「应用拉起白名单」可在推送到达时零点击直接打开。

## 深链打开 Jot 条目

Server酱 的 Jot 提醒按钮可以带 `jot=1&jotItem=<条目 ID>`，并指定 `sc.component=top.fnaio.direct/top.fnaio.direct.JotActivity`：

- App 读取 `jotItem`（1–16 位数字），保留 Jot 入口当前链接的路径和查询参数，去掉旧 `item` 后追加 `?item=<条目 ID>` 再加载；
- 页面已经加载过时，在同一个 Jot WebView 里导航，不新建页面；
- 还没配置 Jot 链接时打开链接列表并提示；
- Jot 页面从 `?item=` 读取条目编号并打开详情；没有该参数时按原来的默认页面打开。

## 下载与文件

- 普通 HTTPS 文件：接管 DownloadListener，弹出系统「另存为」，从当前 URL 的 WebView Cookie 获取鉴权；仅限当前服务的挂载路径，最多跟随 5 次同服务重定向。
- 网页 blob/data 导出：只在当前服务页面注入捕获脚本，每次 64 KiB 读取写入私有暂存文件；blob 来源必须是当前 Origin。
- 单文件上限 256 MiB，内联 data URL 8 MiB；HTTPS 下载总时限五分钟、单次读取超时十五秒。没有后台下载服务或断点续传，下载中暂不允许切换链接。
- 下载管理保留最近 100 条：时间、大小、实际阶段进度、状态，支持取消、打开、分享、移除记录（只清记录，不删实际文件）与清空已结束。
- 完成的 `.apk` 显示「安装」，只在用户点击后调起系统安装界面（`REQUEST_INSTALL_PACKAGES`，不静默安装、不自动安装），另提供系统文件浏览器定位。

## 前后台上报

Agent / 工具箱入口在 `onResume`、`onPause` 和切导航时，向当前网址对应的 DSH 各报一次前台/后台（`POST /api/done-notify/presence`，带该地址现有的 WebView Cookie，5 秒超时、失败不重试）。它只服务于「任务完成提醒」：DSH 侧据此判断任务是否在 App 前台发起、结束时是否已离开。没装对应插件时服务端返回 404，App 照常工作，两者不构成依赖；上报内容不含会话、页面或消息内容。

## 截图提示（Agent 入口）

系统截图后不用再去相册选图：Agent 入口里，20 秒内的新截图会在顶部弹出一张提示卡，点「添加到附件」即进入当前 DSH 会话输入框的附件区，随下一条消息一起发送。

- **触发**：进入或切回 Agent 入口时查一次最近 20 秒的截图；停留在页面时监听相册新增。只认 `Screenshots` 目录下 png / jpeg / webp 的图片，按 MediaStore id 去重。
- **提示卡**：顶部居中、独立于悬浮球，竖版缩略图 + 相对时间 + 「忽略」「添加到附件」；底边进度线 10 秒流尽自动收起，上滑可提前收起。跟随系统深色模式。
- **添加**：点「添加到附件」才读取这张图并 `POST /api/shotdrop`（JSON，base64，≤ 15 MiB，带当前地址的 WebView Cookie，20 秒超时），DSH 侧由独立插件 `@local/shotdrop` 交给打开的页面放进输入框附件区，**不自动发送**。成功后卡片变绿色「已添加到附件区」并淡出；失败保留卡片可重试。
- **已处理**：添加成功、点「忽略」或 10 秒超时的截图，本次运行内不再提示；离开页面时未处理的卡片收起，回到页面若仍在 20 秒内会再次提示。
- **权限**：首次进入 Agent 入口申请一次照片读取权限（Android 13+ `READ_MEDIA_IMAGES`；Android 12 及以下 `READ_EXTERNAL_STORAGE`，限 12L）。拒绝或不授权时只是没有提示，其他功能照常。Android 14 只授权「部分照片」时可能读不到截图目录。
- 仅在 App 进程存活、Agent 页面可见时工作；不复制图片到私有目录、不写日志、不记录地址与正文。DSH 侧没装 `@local/shotdrop` 时返回 404，卡片提示失败，可忽略。

## 安全边界

- 关闭文件 URL 和内容 URL 直接访问、混合内容、第三方 Cookie、WebView 调试；没有 JavaScript 原生桥，`onReceivedSslError` 一律拒绝。
- 信任系统 CA 与用户自己安装的根证书（`network_security_config.xml`），全量主机生效；非用户主动安装的证书不受影响。
- 禁止 Android 备份，排除 Android 12+ 云备份和设备迁移。
- Cookie、DOM Storage 保存在 App 私有 WebView 存储，与 Chrome 等系统浏览器不共享；不复制进 SharedPreferences、源码或日志。下载记录只保存文件元数据和用户选择的 document URI，不保存来源 URL、Cookie 或用于续传的凭据。
- 除截图提示只读相册图片（`READ_MEDIA_IMAGES`；Android 12 及以下 `READ_EXTERNAL_STORAGE`，限 12L）外，不申请广泛存储、悬浮窗或麦克风权限；不记录请求 URL、Cookie、Authorization 或正文。

## 构建与安装

### 本机构建：一键出包

```bash
cd android && ./scripts/build-android.sh
```

脚本随 Git 同步、不含任何密钥，用相对路径定位 `.local/`，自动查找 JDK 17 与 Android SDK，Linux / macOS 同一份：

- `.local/debug.keystore` —— 与历史包一致的调试签名 key（store 密码 `android`、alias `androiddebugkey`、key 密码 `android`；证书 SHA-256 以 `78:2A:FA` 开头）。它是 `.local/` 里人工传递的文件，新机器从任何已有它的工作副本复制；本机 `~/.android/debug.keystore` 是每台机器各自生成的另一把，用它打的包无法覆盖安装。
- JDK/SDK 优先读 `JAVA_HOME` / `ANDROID_HOME`，未设置时依次尝试常见安装路径，再回退到 PATH 里的 `javac`；`GRADLE_USER_HOME` 仅在 `.local/gradle-home` 已存在时指向它（供不允许写 `~/.gradle` 的沙箱），否则用系统默认。
- 签名经 `-Pandroid.injected.signing.*` 注入，不写回 `~/.android`；构建与项目缓存位于 `.local/android-build/`、`.local/android-gradle-cache/`。

默认输出 `.local/android-build/app/outputs/apk/debug/app-debug.apk`，脚本另存 `.local/agent-<版本>-<时间>-debug.apk`。0.13.0（versionCode 47）沿用相同 `applicationId` 与调试签名，可覆盖安装；**不要先卸载**，以保留 Cookie。正式发布需要长期签名，不能把密钥提交到 Git。

### 新机器：准备环境

需要 JDK 17、Android SDK Platform 35 和 Build Tools（AGP 8.9.0），Gradle Wrapper 8.11.1 随仓库提供；首次可能下载依赖，不自动安装 SDK 或接受许可证。不依赖 DSH 源码或第三方运行时库。

```bash
export JAVA_HOME=/你的/jdk-17
export ANDROID_HOME=/你的/android-sdk
./gradlew --project-cache-dir .local/android-gradle-cache \
  -Pandroid.injected.signing.store.file=$PWD/.local/debug.keystore \
  -Pandroid.injected.signing.store.password=android \
  -Pandroid.injected.signing.key.alias=androiddebugkey \
  -Pandroid.injected.signing.key.password=android \
  :app:assembleDebug :app:lintDebug
```

源码检查：`cd android && npm test`（Node 静态/VM 测试 + Java 访问策略与下载策略断言；需要 `JAVA_HOME` 指向 JDK 17，否则 Java 部分失败）。编译/Lint 通过不等于装机或真机 UI 验收。

## 0.13.0 变更

- 新增截图提示：Agent 入口检测 20 秒内的系统截图，顶部卡片「添加到附件」直接进入当前 DSH 会话输入框的附件区（需 DSH 侧安装独立插件 `@local/shotdrop`）。
- 新增权限 `READ_MEDIA_IMAGES`（Android 13+）与 `READ_EXTERNAL_STORAGE`（限 Android 12L 及以下），仅用于读取截图；首次进入 Agent 入口申请一次。
- 版本 0.13.0（versionCode 47），同一签名可覆盖升级。

## 0.12.0 变更

- 移除飞牛 AIO / FN ID 入口：删除 `AccessPolicy`、`/app/aio/s/` 地址识别、健康检查与登录恢复轮询、所有者权限提示，`AccessRoute` 只描述用户保存的直连网址。
- 移除构建期 `NAS_ORIGIN` / `DIRECT_URL`：App 不再硬编码默认入口，构建不需要 `.local/android-build.env`；网址完全由 App 内列表维护。Agent 不再自动追加 `?toolbox=0`，需要时写进网址。
- 版本 0.12.0（versionCode 46），同一签名可覆盖升级；`web_entry` / `toolbox_entry` 中已保存的网址保留，其中旧的 `/app/aio/s/…` 地址需在列表里改成本机或反代后的直连地址。

## 手机验收清单

不主动启动手机、浏览器、模拟器或截图；以下需安装后确认：

1. 覆盖安装后桌面仍是 Agent、聊天、工具箱、Jot 四个图标，名称与图标正确，原有列表和登录 Cookie 不丢。
2. 悬浮球可拖动、记住位置、点击向下展开；屏幕各边缘、旋转、键盘弹出后不丢失；点数等于当前链接索引。
3. Agent 新增、修改、删除、拖动排序多个网址（含路径和查询参数），非法地址（账号密码、`#` 片段、非 http(s)）被拒绝；重进仍停在上次选中的网址。
4. 工具箱与 Jot 入口首次为空并引导新增；带 `?toolbox=1` 与 `?token=…` 的地址能直接进入工具箱页面；写 `?toolbox=0` 时原样加载；三套列表互不覆盖。
5. 用带 token 的地址登录一次后改成无 token 地址仍可进入；登录失效时由页面自身处理（0.12.0 起 App 不再弹飞牛登录并自动恢复）。
6. 同源普通链接/新窗口在 App 内打开；外部链接和外部新窗口交给系统浏览器；自动跨站跳转需确认。
7. 网页有历史时返回上一页，菜单展开时先收起，第一页弹退出确认；手势返回与传统返回键一致。
8. 下载真实 PDF/图片/Office 文件出现系统「另存为」，网页 blob/data 导出、中文文件名、取消保存、下载中退出/刷新、外站跳转阻止；下载管理中取消、移除记录不删真实文件，未完成任务显示中断。
9. APK 首次授权/拒绝/取消、授权页进程重建、返回后继续安装、已授权直接调起安装、安装取消/签名冲突/损坏包、错误 MIME 和大写扩展名、浏览定位及回退。
10. 聊天入口：覆盖安装后从原桌面图标打开新版，用移动网络连接飞书；新话题发一条记录并收到结果，复用时确认 DSH 保留上下文；用选项和文字回答追问，退出重进后补收不重发。
11. 截图提示：首次进入 Agent 入口弹照片权限；系统截图后顶部出现卡片，缩略图正确；「添加到附件」后 DSH 输入框附件区出现该图且未自动发送；「忽略」、上滑、10 秒超时后不再提示同一张；进入页面 20 秒内的截图会提示、更早的不提示；深色模式下配色正确；未装 `@local/shotdrop` 时提示失败可忽略。
