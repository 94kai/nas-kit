# Android Agent

DSH 的 Android 客户端（WebView 宿主 + 原生聊天/下载），与同仓库的 `../dsh-plugin/` 相互独立：不导入、不启动、不修改对方，也不构成安装包或运行时的依赖。App 只访问用户配置的地址，不改动 NAS 上的 DSH、Lucky 或其他服务。

- 界面统一中文；四个桌面入口共用一个安装包，网页入口共用 WebView Cookie。
- 0.12.0 起不再有飞牛 AIO / FN ID 入口逻辑，也没有构建期私有入口；网址完全由 App 内列表维护。
- 不保存网页登录密码或访问 token；Cookie 只在 WebView 私有存储。日志不写请求 URL、Cookie、Authorization 或正文。没有 JavaScript 原生桥，不跳过 TLS 校验。
- 聊天入口只向固定的飞书 OpenAPI 公网域名发请求。用户手动配置专用群和应用机器人；App Secret 用 Android Keystore 加密保存，不硬编码、不输出日志；访问 token 仅在内存。桌面组件名 `VoiceChatActivity` 是指向新版聊天的别名，保持不变以兼容升级，不再保留旧直连实现。
- 聊天图片用系统选择器或系统相机，不增加相册或相机权限。只读明确选中的图片；相机只获单张私有暂存文件的临时授权。草稿在内存，点「发送」才上传，图片与文字一并发到当前话题。已发图片仅保留发送用的压缩副本，保存在不参与备份的 App 私有目录，随本地历史淘汰清理。
- `jot:background` / `jot:foreground` 是 Jot 入口向离开 / 恢复的当前服务版 Jot 文档派发的无数据 DOM 事件，不广播给其他入口或后台 WebView。
- 下载/文件能力只使用系统选择器，不申请广泛存储、悬浮窗或麦克风权限。
- 截图提示只读取 `Screenshots` 目录、20 秒内的系统截图，且只在用户点「添加到附件」时上传给当前 DSH（`@local/shotdrop`）；对应权限仅 `READ_MEDIA_IMAGES`（Android 12 及以下 `READ_EXTERNAL_STORAGE`，限 12L），不扩展到其他媒体或存储。
- 私人构建产物、签名 key 与 Gradle 缓存放 `.local/`，已排除 Git。
- 开始任务先读本文件与 `README.md`，按任务查阅 `docs/android.md`。
- 出包只用仓库内 `./scripts/build-android.sh`（机器无关、不含密钥；只读 `.local/debug.keystore`）。不得裸跑 `./gradlew assembleDebug` 跳过签名；遇到真实构建错误再报告具体阻塞。
- 不主动运行浏览器、Playwright 或截图；编译通过、装机、真实 UI 验收要分别说明。
- 修改行为、安全边界或使用方式时同步更新 `README.md` 与 `docs/android.md`。
