# 会话深链 · Deep link（独立插件）

`@local/dsh-deep-link`：让 DSH 页面识别 `?session=<会话 ID>`，并调用 `ctx.uiWorkspace.openSession()` 打开对应会话。只服务于 Android Agent 的 `dshagent://open?session=…` 协议；不读写数据、没有 Host 逻辑。

## 为什么需要

DSH 的 Web 地址不随会话变化，加载 `?session=` 不会自动打开会话。Android 客户端收到深链后只能把页面地址加上 `?session=` 再交给 WebView，由这个客户端插件完成选中。

## 安装

```sh
plugin_manager install_bundle  target: link:/绝对路径/dsh-plugin/plugins/deep-link
```

装好后重载插件（或刷新页面）生效。Android 端需要已注册 `dshagent` 协议的版本。

## 限制

- 只认 `session-` 开头的会话 ID；不存在或已删除时静默保持当前页面。
- 依赖 `@deepseek-ai/dsh-client-ui-workspace` 的 `uiWorkspace.openSession` 接口。
