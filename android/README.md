# Android Agent

装在 Android 手机上的 DSH（DeepSeek Harness）客户端，一个安装包、三个桌面入口：

| 入口 | 名称 | 进入 |
| --- | --- | --- |
| Agent | **Agent** | 保存的多个网址之一，悬浮球里新增、修改、拖动排序、一键切换 |
| 聊天 | **聊天** | 原生文字、图片、文件聊天，直接调用当前 DSH 会话接口 |
| 工具箱 | **工具箱** | 另一套链接列表，只按 HTTP(S) 直连加载，默认追加 `?toolbox=1` |

三者共用同一 WebView 宿主、悬浮球、下载管理、登录 Cookie 和本机数据；卸载任一入口等于卸载整个应用。App 只按用户保存的 HTTP(S) 网址直连访问，不识别、不依赖任何特定网关或反代实现，也不修改 NAS 上的 DSH、Lucky 等服务。

## 能力

- WebView 内保留站点 Cookie，首次登录、2FA 由用户在该页面完成；不保存密码、不做原生 JS 桥、不跳过 TLS 校验（信任系统 CA 与用户自己安装的根证书）。
- 悬浮球（34dp 视觉 / 44dp 触控，可拖动、记住位置）展开「切换导航 / 刷新当前页面 / 下载管理」。
- 返回键和 Android 13+ 返回手势：先收起菜单 → 网页后退 → 第一页确认退出。
- 下载：系统「另存为」、网页 blob/data 导出、原生下载管理（最近 100 条、进度、取消、打开、分享、APK 安装）；单文件 256 MiB。
- 前后台上报：`onResume` / `onPause` / 切导航时向当前 DSH 报一次 `POST /api/done-notify/presence`，供「任务完成微信提醒」判断；未装插件返回 404 时忽略。
- 聊天入口支持文字、图片、文件发送与本地记录、补收；助手消息按常用 Markdown 原生渲染。

## 构建与安装

本机一键出包（脚本在仓库内，机器无关、不含密钥）：

```bash
cd android && ./scripts/build-android.sh
```

脚本自动定位 JDK 17 与 Android SDK（也可用 `JAVA_HOME` / `ANDROID_HOME` 指定），复用 `.local/` 下的 Gradle 缓存与调试签名 key，产出 `:app:assembleDebug` + `:app:lintDebug`，APK 复制为 `.local/agent-<版本>-<时间>-debug.apk`。

`.local/` 被 Git 忽略，每台机器只需备好：

- `.local/debug.keystore` —— 与旧包一致的调试签名 key（密码/别名是 Android 调试 key 公开默认值：store 密码 `android`、alias `androiddebugkey`、key 密码 `android`），可直接从 `~/.android/debug.keystore` 复制。

需要 JDK 17、Android SDK Platform 35 与 Build Tools（AGP 8.9.0）；Gradle Wrapper 8.11.1 随仓库提供。默认 `applicationId` 为 `top.fnaio.direct`，与历史版本一致，可覆盖安装、保留 Cookie。

源码检查与策略测试：

```bash
cd android && npm test
```

包含 Node 静态/VM 测试和 Java 访问策略断言；没有 JDK 时 Java 部分自动跳过。编译通过不等于真机验收。

## 文档

使用说明、隐私边界与手机验收清单见 [Android 使用说明](docs/android.md)。
