# @local/shotdrop · 手机截图贴入附件

Android Agent（`android/` 0.13.0+）检测到系统截图后，在 App 顶部弹出提示卡；点「添加到附件」时 App 把图片发给当前 DSH 页面，由本插件的网页端把它放进**当前会话输入框的附件区**。不自动发送，附件与手动选图完全一样（缩略图、可移除、随消息提交）。

## 链路

```
App 原生层「添加到附件」
  └─ POST /api/shotdrop   { mediaType, data(base64), name, takenAt }   X-Shotdrop: 1
      └─ Host 半边：校验后放进内存单槽（最新一张覆盖旧图，10 分钟未领即丢弃）
          └─ 打开的 DSH 页面长轮询 GET /api/shotdrop（App 内 WebView 优先领取）
              └─ conversation.createDrafts + input.addAttachments → 输入框附件区
```

## 文件

| 文件 | 作用 |
| --- | --- |
| `index.js` | Host 半边：`ctx.connection.fetch.register` 注册 `/api/shotdrop`，收图与分发 |
| `client.js` | Client 半边：`shell.overlay` 空组件跟踪当前主视图会话；长轮询领取后贴入附件区 |
| `cordis.patch.yml` | 插入 `shotdrop` 行 |

## 判定与限制

- 校验：`X-Shotdrop: 1` 头；浏览器请求须 `sec-fetch-site` 为 `same-origin`/`none`（原生请求无此头，放行）；`Content-Type: application/json`；mediaType 仅 png/jpeg/webp/gif；图片 ≤ 15 MiB。
- 分发：单槽、一次领取即清空；等待中的长轮询优先唤醒带 `?webview=1` 的（Android WebView UA），避免桌面页面抢先领走。
- 页面隐藏时不轮询；没有输入框可用时客户端最多保留 60 秒，等当前会话的输入框出现再贴。
- 不落盘、不进会话日志、不记日志；DSH 重启后待领图片清空。
- 没装 Android 客户端时插件只是空转的长轮询，不影响其他功能。
