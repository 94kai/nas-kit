# 随身工具箱 · Pocket Kit

一个只为自己使用、手机优先的 DSH 个人工具包：`@local/pocket-kit`。
统一安装和构建，按功能维护代码，不把不同业务塞进一个大文件。

## 工具箱导航

从左侧栏底部「工具箱」进入，集中展示全部个人工具和现有快捷链接。旧工具箱弹出菜单及会话上方的个人工具入口已移除；工具页面保留，各页可返回工具箱。详情见[工具箱文档](docs/features/home.md)。

也可以直接打开 `/toolbox/` 使用同源迷你壳：它只加载现有客户端 bundle，不等 DSH 的整棵客户端插件树；DSH 内的 `?toolbox=1`、顶部按钮和 Android 入口保持不变。边界与验证见[独立入口文档](docs/standalone.md)。

## 现有功能

- **进京证**：状态查询、手动办理、监控和 Server酱 Max 手机提醒；设置方法见[进京证文档](docs/features/beijing-pass.md)。
- **原生终端增强**：仅从工具箱入口打开当前会话的DSH原生终端；Esc、36px高单方向按钮、Ctrl+C及软键盘避让。属于当前插件，不再单独安装；内置兼容桥的升级限制见[终端按键文档](docs/features/terminal-touch-keys.md)。
- **工具箱终端**：打开DSH原生终端，左侧独立入口已移除；旧轻量快照终端已移除，已有tmux会话和本机配置数据保留。不自动执行命令。
- **记账单**：微信/支付宝/招商银行账单导入、分类过滤和统一Excel导出。
- **定时任务**：管理 NAS 上当前用户的 crontab——新建、编辑、启停、删除、同步、立即运行与执行日志；自带百度网盘备份周报。见[定时任务文档](docs/features/cron.md)。

- **快捷访问**：工具箱快捷链接与详情/备注；本地 HTML（体重记录等）可注册成卡片，在「常用网站」里直接打开。
- **连接测速**：工具箱 → 连接测速；测量当前浏览器与 DSH 服务端之间的连接。
- **出门清单**：从工具箱进入，在主面板管理可重复使用的物品清单。

- **音乐 tab**：跨来源搜索、网易云登录、下载队列、试听、移动/改名/删除、标签/歌词/封面编辑。
- **小爱音乐 / 小爱控制两个独立页面**：小爱音乐负责播放、运行队列、曲库、歌单/收藏与定时规则；小爱控制负责播报、小爱指令、音量和快捷控制。两台音箱可独立配置 [本地唤醒词（2–8 个汉字）、离线点歌、识别及修正记录、可缩放的唤醒运行时间条与监听时段](docs/features/xiaoai.md#本地语音监听)。

- **旁边记**：已抽成独立插件 `@local/aside-note`（2.0.0 起不在工具箱内），见 [plugins/aside-note](plugins/aside-note/README.md)；数据仍是 `.local/data/aside-note/notes.json`，无需迁移。

一个客户端载体、九个业务 Host，另有 `/toolbox` 独立入口 Host。音乐和小爱从工具箱进入，也可在页面顶部互相切换。后端条目可以单独启停，但不提供进程级隔离；关闭某后端不会自动隐藏相应界面。

小爱服务在用户确认局域网风险后可自动启动；监听、回声消除与静音门控按设备独立设置。设备端程序、NAS 模型、控制链路和排查步骤见[小爱音箱交接手册](docs/features/xiaoai-runbook.md)。

## 独立插件（`plugins/`）

`plugins/` 放不随工具箱安装的独立插件，各自是独立包、独立安装、独立版本：

- [plugins/accent](plugins/accent/README.md)：`@local/dsh-accent`，在页面 index 注入 CSS，把主背景、侧栏底色、链接与发送按钮换成一种低饱和识别色，并在输入卡左上角挂一枚设备名小标签，用来区分不同的 DSH 实例。
- [plugins/aside-note](plugins/aside-note/README.md)：`@local/aside-note`，旁边记；2.0.0 起从工具箱抽出，数据路径不变。
- [plugins/files](plugins/files/README.md)：`@local/files`，左侧栏「文件」；浏览主目录、切换隐藏文件、收藏目录、打开文档和媒体，以及移动、重命名和删除。
- [plugins/file-preview](plugins/file-preview/README.md)：`@local/file-preview`，给 DSH 原生右侧栏的文件预览加文件类型渲染器；音频与视频文件可直接播放（视频按 Range 分块流式读取），后续扩展其他文件类型。

- [plugins/done-notify](plugins/done-notify/README.md)：`@local/done-notify`，手机 App 离开前台后通过 Server酱 Max 推送完成提醒，Markdown 展示本轮最后一条助手回复，并带跳回会话的按钮。
- [plugins/quick-chat](plugins/quick-chat/README.md)：`@local/dsh-quick-chat`，在 DSH Web 用侧栏顶部「新建会话」或原生新建快捷键，到可配置的固定工作区新开临时问答。
- [plugins/session-workspace-label](plugins/session-workspace-label/README.md)：`@local/dsh-session-workspace-label`，在侧栏「单列表」的会话时间旁显示所属工作区，保留原有排序。

这些包不进工具箱的 `package.json` 导出、`files` 清单和 `scripts/build.mjs` 构建；装了工具箱不等于装了它们，反之亦然。

## 开发

需要支持内置 `node:test`、Fetch 和 ESM 的现代 Node.js（本环境验证版本见迁移记录）。构建使用 devDependencies 中的 esbuild、react、react-dom 生成 `/toolbox` 的 React 运行时；运行时 `qrcode` 用于网易云二维码，`xlsx`/`pdfjs-dist` 用于账单；原生终端使用DSH自带能力；用户可自行在shell中使用tmux。全新检出先执行 `npm ci`（esbuild 需要平台二进制）。音乐标签依赖系统 FFmpeg/ffprobe，小爱依赖 Python 3.10+；不会自动安装系统工具或启动设备服务。

```sh
npm run build   # 功能源代码 → dist/client.js，并生成 dist/standalone/*
npm run check   # 语法和导出资源检查
npm test        # 功能测试与合并注册测试；首次先 build
npm run verify # 完整执行以上步骤
```

只安装 `dsh-plugin/` 根目录，不再分别安装功能子目录。通过 DSH `plugin_manager install_bundle` 安装；不要手写 profile 配置。已有三个旧包的迁移与回滚见 [迁移记录](docs/migration.md)。首次本地安装前必须先构建。

更新客户端后先运行构建，再按安装结果重新加载并刷新原 GUI；Host 更新若要求重启，应重启既有 DSH 服务。没有验证同一 checkout 的开发 watcher 时，不承诺热更新，也不启动替代服务器。

## NAS 上 DSH 的 PM2 启动与重启

`dsh-plugin/` 根目录的 [dsh.sh](dsh.sh) 和 [dsh-rescue.sh](dsh-rescue.sh) 是 **PM2 首次启动脚本**，不是日常重启脚本：

| 脚本 | PM2 进程名 | DSH profile | 端口 |
| --- | --- | --- | --- |
| [dsh.sh](dsh.sh) | `dsh` | `web` | `2007` |
| [dsh-rescue.sh](dsh-rescue.sh) | `dsh-rescue` | `rescue` | `2008` |

首次在 `dsh-plugin/` 根目录执行所需脚本，确认启动正常后保存进程列表：

```sh
sh ./dsh.sh
sh ./dsh-rescue.sh  # 需要救援实例时执行
pm2 save
```

保存后，后续每次直接按进程名重启即可，无需重复运行首次启动脚本：

```sh
pm2 restart dsh
pm2 restart dsh-rescue
```

PM2 分别运行 `~/.local/bin/dsh-start.sh` 和 `~/.local/bin/dsh-rescue-start.sh`。两个启动器使用本机 fnm 的 Node.js `v26.13.1`，从 `~/.local/share/dsh-runtime/current` 运行已安装的 DSH；重启不访问 npm，也不依赖 npx 缓存。更新时从官方 npm 的 `latest` 渠道确认版本，装到 `~/.local/share/dsh-runtime/releases/<版本>` 后切换 `current` 链接，再逐个重启和验证。旧的 PM2 `npx` 条目需要重新注册；只编辑首次启动脚本不会改变已有条目。NAS 的 `pm2-xuekai.service` 开机用 `pm2 resurrect` 恢复 `pm2 save` 保存的配置。

## 私人配置

私人书签放在 `.local/bookmarks.json`，该目录被 Git 忽略且不进入发布文件清单。全新配置可从 [示例](features/shortcuts/bookmarks.example.json) 复制；已有文件不要覆盖。缺少书签文件时显示空列表。

Key、token 等未来私密配置也放在忽略的本地文件中并仅由 Host 读取，或使用 DSH 的 credentials service。**书签备注会发给已登录浏览器，不是密钥保险箱。** 清单沿用原服务端数据位置，不因合包自动搬迁或重置。

音乐和小爱数据位于 `.local/data/{music-download,xiaoai-music,xiaoai-assistant}/`，私密集成配置在 `.local/integrations.json`。现有下载文件与加密登录状态已迁移；外部 NAS 曲库保留目录引用，不重复复制整座曲库。一次性迁移脚本会拒绝覆盖已有目标，不要再次盲目执行。详情见[音乐与小爱迁移记录](docs/music-xiaoai-migration.md)。

## 文档

- [AGENTS 开发索引](AGENTS.md)：后续 Agent 的最小入口。
- [架构](docs/architecture.md) · [新增功能流程](docs/development.md)
- [安全与隐私](docs/security-privacy.md) · [手机适配规范](docs/mobile.md)
- [Server酱 Max 通知指南](docs/notifications.md)：配置 `~/.scmax-key`、给用户发通知及排查投递；模板见[消息模板](docs/notifications-scmax.md)。
- [快捷访问](docs/features/shortcuts.md) · [测速](docs/features/network-speed.md) · [出门清单](docs/features/outing-checklist.md)
- [功能文档模板](docs/features/_template.md)：新增功能时记录数据、API、重要决策、生命周期和实际验证结果。

本次为保留既有行为的结构合并和移动端基础改进，不代表所有历史 UI 已完成视觉验收；实际验证范围和限制见迁移记录。

五个新模块的数据保护、验证和已知差异见[五模块迁移记录](docs/utilities-migration.md)。

1.5.1为终端入口恢复版本：隐藏专用会话方案已撤回，普通终端仍依赖当前会话。启动故障和回滚验证见[终端按键记录](docs/features/terminal-touch-keys.md)。
