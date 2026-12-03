# 架构与兼容边界

## 目标

随身工具箱 Pocket Kit（`@local/pocket-kit`）是一个根安装包，不是把全部业务塞进一个文件。业务实现和测试分别位于 `features/shortcuts/`、`features/network-speed/`、`features/outing-checklist/`、`features/music/`、`features/xiaoai/`。各目录承载业务边界；目录存在不等于运行验证通过。

统一构建输出 `dist/client.js`，只注册一个客户端载体。服务端按功能导出独立 Host 子路径条目，由 bundle 挂载；Host 子路径为 `@local/pocket-kit/{shortcuts,network-speed,outing-checklist,music,xiaoai}`，对应条目 `pocket-kit-shortcuts`、`pocket-kit-network-speed`、`pocket-kit-outing-checklist`、`pocket-kit-music`、`pocket-kit-xiaoai`；客户端载体条目为 `pocket-kit`。客户端装配层只负责依赖与注册，业务逻辑留在功能目录；构建产物不手工修改。

## 边界

- 一包统一安装、版本和构建；不同功能保留自己的 API、数据模型、测试与清理逻辑。
- UI 入口可以分别位于侧栏、菜单、主面板或浮层，入口数量不决定包数量。
- Host 条目独立有助于管理生命周期，不提供进程级或安全隔离。客户端统一启停，五个 Host 独立启停；关闭某 Host 不会移除其 UI，当前界面会显示后端不可用错误。
- 不让书签、清单、测速相互读取内部状态。共享代码只抽取真实重复的基础能力，不引入全局可变业务仓库。
- React 与 DSH 服务使用宿主提供的依赖；不另起页面框架或替代服务器。

## 保留的兼容标识

| 功能 | API | UI 标识 |
| --- | --- | --- |
| 快捷访问 | `GET /api/shortcuts/bookmarks` | 主面板及侧栏条目 `shortcuts`；菜单扩展槽 `local.shortcuts.menu.action` |
| 连接测速 | `/api/network-speed/{start,ping,download,upload,stop}` | 菜单动作、浮层条目 `network-speed` |
| 出门清单 | `GET/POST /api/outing-checklist` | 主面板及侧栏条目 `local.outing-checklist` |

不因包改名而改这些标识。测速依赖快捷访问提供入口；不默认增加另一个侧栏入口。

## 数据不随代码合并

私人文件统一放根目录 `.local/`，加入 Git 忽略并排除打包；书签目标路径为 `.local/bookmarks.json`。清单默认路径继续使用 `~/.dsh/outing-checklist.json`，不能因合并而创建第二份空清单。其他功能未来独立定义数据迁移和备份策略，不把全部业务揉成一个大 JSON。

## 迁移状态

根包清单已提供上述导出与统一脚本。构建读取四个功能工厂（media 工厂显式内联 music/xiaoai 两个独立视图），合并为唯一运行时模块 `@local/pocket-kit`；功能源码保留旧 wrapper 便于测试，不表示运行时还分别注册旧客户端。测速 measurement 由根构建内联，无需子构建。安装步骤与回滚留存见[迁移记录](migration.md)，后续操作遵循[开发流程](development.md)。避免旧、新 Host 同时注册相同 API。

构建、137 项测试及打包检查结果已记录在[迁移记录](migration.md)；客户端刷新、真机布局与交互仍有验证限制，不以 Host 激活替代浏览器验收。

## 共享页面装配与导航

- `features/shared/chrome.js` 在构建时内联到 home、media、utilities、shortcuts、outing-checklist 和终端客户端工厂，统一「返回会话」按钮样式与上次页面记忆，避免各页面各写一套。
- 上次页面只把 `pocket-kit.last-panel.v1` 写入浏览器 localStorage，值是稳定主面板 id；不保存业务数据。目标面板不存在时回退 `pocket-kit.home`，原生终端入口不参与记忆。
- 页面装配仍只负责导航，不读取业务模块内部状态。音乐信息编辑弹窗属于 media 视图，遮罩和滚动只作用于当前页面。

## 音乐与小爱迁移边界

- `features/media/client.js` 只提供共享手机页面壳、请求/状态控件和两个独立面板的注册；音乐、小爱各自只渲染自己的 `view.js`，页面内不再互相切换。音乐和小爱仍各有独立后端。
- `lib/module-host.mjs` 的 FeatureService 是 UI 和 Agent 工具共用的操作入口；`lib/http-adapter.mjs` 把原 Node HTTP 业务处理器接到 DSH Fetch，不另开管理服务器。
- 实际管理路由为 `POST /api/pocket-kit/music` 和 `POST /api/pocket-kit/xiaoai`，输入 `{module,path,method,body}`，path 是功能内短路径。外层只允许带 `X-Pocket-Kit: 1` 的同源 JSON；内层支持旧 GET/POST/PUT/DELETE 语义。
- 音乐 module 为 `music`；小爱为 `playback`（默认）和 `assistant`。浏览器音频单独走已认证的 `GET /api/pocket-kit/music/audio?file=...`，支持 Range，不把整个音频缓存在内存。该 GET 路由必须用 `requestBody:'buffered'`；声明为 `streaming` 会让 Fetch 桥接层构造带 body 的 GET Request 并返回空 400。
- 主面板 key：`pocket-kit.music`、`pocket-kit.xiaoai`、`pocket-kit.xiaoai-control`；音乐、小爱音乐、小爱控制各有独立入口，页面内不互相切换。
- Agent 的 `pocket_music` / `pocket_xiaoai` 先 help 发现具体操作，再 request；与 UI 共用业务方法。登录授权与下载器安装不开放给 Agent 工具。真实设备控制必须符合用户明确请求。
- 查询请求取消会中止音乐搜索/刮削/标签读取的网络或子进程；已接收的下载任务归 Host，页面关闭不撤销入队。卸载会中止本实例任务并清理。
- 小爱 worker 是业务必须的设备协议桥，不是替代 DSH GUI 的服务器；已确认局域网风险且未关闭自动启动时，Host 加载后自动连接；未确认风险仍暂停，始终不连接或接管其他进程的旧 worker。详细数据与验证见[迁移记录](music-xiaoai-migration.md)。

## 1.3.0 五模块扩展

新增独立Host子路径 file-manager、health、beijing-pass、terminal、bill-manager；共10个业务Host和1个客户端载体。客户端 utilities 工厂显式内联五个独立 view.js（file-manager 已于 1.8.0 移除，现为9个Host），业务后端仍按模块隔离。utility-host复用FeatureService，并为原始上传/下载提供认证路由。详见[五模块迁移记录](utilities-migration.md)。

## 1.4.0 原生终端增强合包

terminal-touch-keys工厂和viewport辅助逻辑纳入根构建，与已有六个工厂一起输出唯一dist/client.js。沿用原生终端扩展桥与侧栏扩展桥，不增加Host条目、不增加独立安装包。独立terminal-touch-keys安装已移除，旧目录归档至.local/legacy-plugins。新增功能默认遵守AGENTS的单包迭代约定。

## 1.6.0 终端统一

旧轻量terminal Host退役，该版本为9个业务Host和1个客户端载体。工具箱终端由terminal-touch-keys工厂贡献，指向与侧栏相同的pocket-kit.native-terminal；utilities工厂只内联进京证、健康、记账单三个视图（文件管理已于 1.8.0 移除）。原tmux和配置数据保留，自动t命令未部署且已取消。

## 1.7.0 旁边记服务端化

旁边记客户端工厂接入唯一载体，入口用会话顶部栏 `conversation.session.header.utilities`，浮层用 `shell.overlay`；同包新增 `aside-note` Host 子路径，共10个业务Host与1个客户端载体。便笺、草稿、转发标记和设置保存到独立 `.local/data/aside-note/notes.json`，通过带版本的 Connection API 访问，不向浏览器持久化。原独立插件保留，旧浏览器数据通过显式迁移合并。详见[旁边记](../plugins/aside-note/README.md)。

## 2.0.0 旁边记抽成独立插件

按多设备使用需要，旁边记从工具箱移到 `plugins/aside-note/`，成为独立安装包 `@local/aside-note`：Host 条目 `aside-note`、客户端模块 `@local/aside-note`、业务路由 `/api/aside-note`。工具箱去掉对应导出、打包条目、patch 行与构建入口，Host 条目降为八个。数据文件仍是 `.local/data/aside-note/notes.json`（新目录与旧目录同层级，路径不变），无需迁移。见[旁边记插件](../plugins/aside-note/README.md)。

## 1.8.0 移除文件管理

按用户要求删除文件管理：`features/file-manager/` 移出仓库，根 `package.json` 去掉对应导出与打包条目，`cordis.patch.yml` 删除 `pocket-kit-file-manager`，Host 条目降为九个；utilities 工厂只保留进京证、健康、记账单三个视图，首页去掉文件卡片，Agent 工具 `pocket_file_manager` 不再注册。`.local/data/file-manager/` 与用户文件均保留，不再有入口读取。详见[移除记录](features/file-manager.md)。

## 2.2.0 定时任务

新增 utility 模块 `cron`：Host 子路径 `@local/pocket-kit/cron`、条目 `pocket-kit-cron`，共九个业务 Host 和一个客户端载体；utilities 工厂内联第四个视图 `features/cron/view.js`，首页卡片 `pocket-kit.cron`。任务以运行 DSH 的用户身份写入其 crontab，`.local/data/cron/jobs.json` 是唯一事实来源，整表覆盖前检查外来条目。Agent 只读。详见[定时任务](features/cron.md)。

## 独立入口 /toolbox（迷你壳）

`/toolbox/` 是同源独立页面载体，不替代 DSH 内的 `?toolbox=1`。它只加载 React 运行时、现有 `dist/client.js` 和 `features/standalone/shell.js` 迷你运行时，不加载 DSH 的 104 个客户端插件；数据继续走同一套 `/api/...` 和 DSH Cookie。

- Host 条目 `pocket-kit-standalone` 注册 `prefix /toolbox`，鉴权 `required`，只返回白名单静态文件；不修改 DSH 安装目录、业务 Host、客户端载体或 profile。
- 迷你运行时只实现 bundle 实际使用的 `ctx.slots/layout/locale/effect`；终端卡片被拦截并指向完整 DSH，右侧栏预览和独立插件不包含。
- 构建由 `scripts/build-standalone.mjs` 生成 React 运行时与 `dist/standalone/*`；`npm run build` 同时构建客户端 bundle 和迷你壳。
- 入口按 DSH 根路径部署；子路径部署需要同步调整路由前缀、资源前缀和 `<base>`。详见[独立入口文档](standalone.md)。
