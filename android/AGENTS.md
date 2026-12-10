# Android Agent

DSH 的 Android 客户端（WebView 宿主 + 原生聊天/下载），与同仓库的 `../dsh-plugin/` 相互独立：不导入、不启动、不修改对方，也不构成安装包或运行时的依赖。App 只访问用户配置的地址，不改动 NAS 上的 DSH、Lucky 或其他服务。

- 界面统一中文；四个桌面入口共用一个安装包，网页入口共用 WebView Cookie。
- 0.12.0 起不再有飞牛 AIO / FN ID 入口逻辑，也没有构建期私有入口；网址完全由 App 内列表维护。
- 不保存网页登录密码或访问 token；Cookie 只在 WebView 私有存储。日志不写请求 URL、Cookie、Authorization 或正文。没有 JavaScript 原生桥，不跳过 TLS 校验。
- 聊天只注册一个桌面入口 `RelayChatActivity`，只向固定的飞书 OpenAPI 公网域名发请求。支持多个工作区（每个工作区对应一个 DSH 机器人）和每个工作区多个 App 创建的飞书话题；用户手动配置专用群、传话机器人和各工作区机器人；App Secret 用 Android Keystore 加密保存，不硬编码、不输出日志；访问 token 仅在内存。发送时在前台启动等待服务，离开聊天后按话题继续后台轮询，用带工作区/话题的系统通知提醒；返回键只退到后台。只为此申请 `POST_NOTIFICATIONS`（Android 13+）、短时 `WAKE_LOCK` 和等待期间的 `FOREGROUND_SERVICE`（`dataSync`，一条低优先级通知）。
- 聊天图片用系统选择器或系统相机，不增加相册或相机权限。只读明确选中的图片；相机只获单张私有暂存文件的临时授权。草稿在内存，点「发送」才上传，图片与文字一并发到当前话题。已发图片仅保留发送用的压缩副本，保存在不参与备份的 App 私有目录，随本地历史淘汰清理。收到的飞书图片/文件也下载到私有目录；文件只通过只读私有 ContentProvider 按次授权给用户选择的查看器，不把附件目录暴露给其他入口。图片/文件的「保存」自动写入公共「下载/DSH」（Android 10+ 用 MediaStore，不选位置、不申请广泛存储权限），完成后弹提示，APK 可直接进入系统安装；下载记录与 Agent 入口共用 `DownloadHistory`，只保存元数据，下载管理里可多选删除文件。Android 9 及以下没有免权限的公共下载目录，仍走系统 `ACTION_CREATE_DOCUMENT`。
- `jot:background` / `jot:foreground` 是 Jot 入口向离开 / 恢复的当前服务版 Jot 文档派发的无数据 DOM 事件，不广播给其他入口或后台 WebView。
- 下载自动保存到公共「下载/DSH」，Android 10+ 用 MediaStore 写自己的文件，不申请广泛存储、悬浮窗或麦克风权限；只有 Android 9 及以下才回退到系统选择器。
- 截图提示只读取 `Screenshots` 目录、20 秒内的系统截图，且只在用户点「添加到附件」时上传给当前 DSH（`@local/shotdrop`）；对应权限仅 `READ_MEDIA_IMAGES`（Android 12 及以下 `READ_EXTERNAL_STORAGE`，限 12L），不扩展到其他媒体或存储。
- 私人构建产物、签名 key 与 Gradle 缓存放 `.local/`，已排除 Git。
- 开始任务先读本文件与 `README.md`，按任务查阅 `docs/android.md`。
- 出包只用仓库内 `./scripts/build-android.sh`（机器无关、不含密钥；只读 `.local/debug.keystore`）。不得裸跑 `./gradlew assembleDebug` 跳过签名；遇到真实构建错误再报告具体阻塞。
- 不主动运行浏览器、Playwright 或截图；编译通过、装机、真实 UI 验收要分别说明。
- 修改行为、安全边界或使用方式时同步更新 `README.md` 与 `docs/android.md`。
