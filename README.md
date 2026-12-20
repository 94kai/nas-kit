# nas-kit

个人自用工具仓库，包含三个相互独立的项目：

- **[nas-tools](nas-tools/README.md)**：独立 NAS 工具箱。自带网页、HTTP 后端、跨 Agent skills，不需要 DSH。
- **[dsh-plugin](dsh-plugin/README.md)**：随身工具箱 · Pocket Kit，DSH 插件（`@local/pocket-kit`），功能入口在 DSH GUI 的工具箱中。
- **[android](android/README.md)**：Android Agent，装在手机上的 DSH 客户端（Agent / 聊天 / 工具箱三个桌面入口），以 APK 安装。

各项目共享 Git 仓库，但运行环境、安装方式与安全边界彼此独立，不互相依赖。

仓库结构、路径约定、常用命令和边界说明见 [AGENTS.md](AGENTS.md)；各项目的功能与开发细节见各自的 README 和 `docs/`。
