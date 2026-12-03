# 独立入口 /toolbox（迷你壳）

## 目的

`/toolbox/` 是工具箱的同源独立页面载体：只加载 React、现有 `dist/client.js` 和一层迷你运行时，不启动 DSH 的 104 个客户端插件。它解决“打开工具箱首页必须等整棵 DSH 插件树激活”的问题，不替代 DSH 内入口。

## 入口与边界

- 新入口：`/toolbox/`，必须已登录 DSH（路由 `auth: 'required'`，复用 DSH Cookie）。
- 原入口继续可用：`/?toolbox=1`、会话顶部栏工具箱按钮、Android 桌面入口。
- 两边共用同一份 `dist/client.js`、同一套 `/api/...` 和同一份数据，不需要迁移。
- 迷你壳服务端只新增一个 Host 路由；DSH 安装目录、业务 Host、客户端插件和既有 GUI 均不修改。

## 组成

| 文件 | 作用 |
| --- | --- |
| `features/standalone/host.mjs` | 注册 `prefix /toolbox`，白名单静态资源，CSP/缓存头 |
| `features/standalone/shell.js` | 迷你运行时：`__ModuleLoader__`、slots、layout、locale、effect |
| `features/standalone/index.html` | 页面骨架；`<base href="/">` 保持现有 API 相对路径 |
| `features/standalone/theme.css` | view 使用的 13 个 `--dsw-*` 变量和全屏布局 |
| `scripts/build-standalone.mjs` | 打包 React 运行时，复制客户端 bundle 与静态文件 |
| `dist/standalone/` | 构建产物，由 Host 读取 |

运行时只实现现有 bundle 用到的契约：

- `ctx.slots.inject/register`
- `ctx.layout.selectPanel/panelInfo/beginNavigation`
- `ctx.locale.register/bind/subscribe/getSnapshot`
- `ctx.effect`
- `ctx.sidebarRight` / `ctx.documentPreviews` 不提供；终端入口被单独拦截

## 包含与不包含

包含首页、快捷访问、出门清单、音乐、小爱音乐、小爱控制、测速浮层、进京证、健康、记账单。

不包含：

- DSH 原生终端：卡片点击显示说明并提供“在 DSH 中打开工具箱”。
- 右侧栏 CSV 预览、文件预览：不属于工具箱主面板。
- 旁边记、文件管理、实例配色、快捷聊天：它们是独立插件，不在 `pocket-kit` bundle 内。

## 构建与部署

```sh
npm install          # 首次需要安装 devDependencies（esbuild/react/react-dom）
npm run build        # dist/client.js + dist/standalone/*
```

Host 行 `pocket-kit-standalone` 由包内 `cordis.patch.yml` 提供，重启/重载 DSH 后生效。构建产物带内容版本 `?v=...`，静态资源 `immutable`；HTML `no-cache`。

当前按 DSH 根路径部署（`/toolbox/`）。如果以后把 DSH 放在子路径，需要同时调整路由前缀、`index.html` 的资源前缀和 `<base href>`。

## 安全与数据

- 路由继承 DSH 登录鉴权，不另开端口。
- 静态资源只允许固定文件名，不读取任意路径，不暴露 `.local/`。
- CSP：脚本仅同源，样式允许内联（现有 view 会注入 `<style>`），图片允许 `data:`，媒体允许 `blob:`。
- API 继续使用浏览器自带的同源 Cookie；不缓存 API 响应，不新增数据文件或迁移。

## 验证

2026-12-03：

- `npm run build`：`dist/client.js` 与 `dist/standalone/*` 构建成功；React 运行时 19.3.1。
- `npm run check`：通过。
- HTTP 自检：登录 Cookie 下 `/toolbox/` 200；四个静态资源 200；无 Cookie 401；未知资源 404；`/toolbox` 308 到 `/toolbox/`。
- 未做浏览器实页验收；首页卡片、书签、面板切换、手机布局和耗时对比待用户验证。

## 维护点

迷你壳依赖 `dist/client.js` 实际使用的 `ctx` 契约。业务新增 DSH 服务或改变 slot 语义时，需要同步补 `shell.js`；构建后先验证首页和九个主面板。React 版本固定在 devDependencies，避免与宿主版本漂移。
