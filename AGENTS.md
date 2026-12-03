# nas-kit 仓库索引

本仓库把两个**相互独立**的个人项目放在同一套 Git 历史和工作区里，便于一起阅读、提交和维护。合并的只是代码仓库，不是运行环境。

| 目录 | 项目 | 是什么 | 怎么运行 |
| --- | --- | --- | --- |
| [`dsh-plugin/`](dsh-plugin/) | 随身工具箱 · Pocket Kit（`@local/pocket-kit`） | DSH 插件。按功能分模块的个人工具包：进京证、健康、终端、记账单、音乐、小爱音箱、旁边记、快捷访问等，界面在现有 DSH GUI 的「工具箱」里。同目录 [`plugins/`](dsh-plugin/plugins/) 放不随工具箱安装的独立插件：`@local/dsh-accent`（实例配色）、`@local/aside-note`（旁边记，2.0.0 起从工具箱抽出）、`@local/file-preview`（DSH 原生右侧栏文件预览，音频与视频播放）。 | 构建后以 `link:` 方式安装进 DSH 的 `web` profile；不单独监听端口，不替代 DSH 服务。 |
| [`android/`](android/) | Android Agent（`dsh-android-agent`） | 装在手机上的 DSH 客户端：WebView 宿主 + 原生聊天/下载，桌面三个入口 Agent、聊天、工具箱；只按用户保存的 HTTP(S) 网址直连访问。 | Android Studio/Gradle 构建调试 APK（仓库内 `android/scripts/build-android.sh`），装到手机；不依赖、不启动 DSH 宿主或业务服务。 |
| [`local/`](local/) | NAS 本地脚本与定时任务 | 跑在 NAS 上、以 `xuekai` 用户的 cron 运行的小工具：[`cron/`](local/cron/)（crontab 管理，`cron.d/` 一文件一任务）、[`bin/`](local/bin/)（任务脚本，如百度网盘备份周报，推飞书）。运行日志放 `cron/.local/`，不入库。 | `local/cron/cron.sh list / add / rm / sync`；详见 [`local/README.md`](local/README.md)。 |

## 先读哪个文件

- 改工具箱：本文件 → [`dsh-plugin/AGENTS.md`](dsh-plugin/AGENTS.md) → 对应的 `dsh-plugin/docs/`。
- 发用户通知或维护 Webhook：[飞书通知指南](dsh-plugin/docs/notifications.md)。
- 改 Android 客户端：本文件 → [`android/AGENTS.md`](android/AGENTS.md) → [`android/README.md`](android/README.md) 与 `android/docs/android.md`。
- 改本地定时任务或 NAS 上的脚本：本文件 → [`local/README.md`](local/README.md)。
- 子项目的 `AGENTS.md` 和文档是第一手规范；本文件只做导航，不覆盖它们的约束。

## 边界

- 两个子项目不得互相依赖、导入、启动或修改对方的代码与配置。共用仓库不等于共用运行时，也不构成拆包、合并安装包或共享数据的理由。
- 一次任务默认只改一个子项目；需要跨项目改动时先说明范围并取得同意。
- 私有数据、凭据、构建产物分别放在各子项目的 `.local/`，已被 Git 忽略；不得写入文档、提交或发布包。
- `local/` 的脚本以 NAS 上 `xuekai` 用户的 cron 运行，只读系统数据，不改飞牛服务与 DSH 宿主。
- 不因本仓库合并而修改 DSH 宿主、飞牛 Nginx/Lucky、PM2 进程或其他旁路服务；宿主与设备侧的操作仍按子项目文档的授权和风险说明执行。

## 本机路径

- 仓库根目录：`/home/xuekai/project/nas-kit/`
- 工具箱源码与 DSH `link:` 安装目标：`/home/xuekai/project/nas-kit/dsh-plugin/`
- 工具箱私有运行数据：`/home/xuekai/project/nas-kit/dsh-plugin/.local/`
- 进京证凭据配置：`/home/xuekai/project/nas-kit/dsh-plugin/.local/data/beijing-pass/config.json`
- Android 客户端源码：`/home/xuekai/project/nas-kit/android/`
- Android 私有构建产物、调试签名与 Gradle 缓存：`/home/xuekai/project/nas-kit/android/.local/`
- NAS 本地脚本与定时任务：`/home/xuekai/project/nas-kit/local/`（运行日志在 `local/cron/.local/`，不入库）
- 兼容软链：`/home/xuekai/project/dsh-plugin/` 指向 `nas-kit/` 下的对应子目录，供 DSH 工作区与 PM2 等旧引用继续使用；不要把软链当独立仓库开发，也不要在未经用户确认时删除。

## 常用命令

```sh
# 工具箱：构建、语法检查和测试
cd dsh-plugin && npm run verify

# Android：源码检查与策略测试（无 JDK 时 Java 部分跳过）
cd android && npm test

# Android：本机一键出调试 APK（自动定位 JDK 17 / Android SDK）
cd android && ./scripts/build-android.sh
```

```sh
# 本地定时任务：列出现有任务（add / rm / sync 见 local/README.md）
local/cron/cron.sh list
```

APK 安装、真机验收与 DSH 插件重载的注意事项见 [`android/docs/android.md`](android/docs/android.md)、[`dsh-plugin/README.md`](dsh-plugin/README.md)。

## Git

- 两个上游仓库的提交历史已完整合入本仓库，分别位于 `dsh-plugin/` 与 `android/`（原 `fn-aio/` 目录，Android 客户端 2026-12 起独立到根目录，飞牛 AIO 服务端已移除；单文件回溯用 `git log --follow -- <文件>`）。
- 合并前的上游为 `git@github.com:94kai/dsh-plugin.git`（`master`）和 `git@github.com:94kai/fn-aio.git`（`main`，含现 `android/` 源码）。
- 远端为 `git@github.com:94kai/nas-kit.git`（`origin`），`main` 已跟踪 `origin/main`；两个旧上游地址只作历史参考，不要强推。
- 本仓库由两台设备同时迭代，每次 `git push` 前先 `git fetch origin && git rebase origin/main`，把自己的提交叠到最新远端之上再推；rebase 冲突不要用强推或 merge 绕过，解决不了就停下来说明。
- 本文件是仓库级导航；修改任一子项目的行为、安全边界或配置结构时，同步更新该项目自己的 README、文档和 `AGENTS.md`。
