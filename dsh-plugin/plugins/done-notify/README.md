# 任务完成提醒 · Done notify（独立插件）

`@local/done-notify`：从手机 App 的 WebView 发起的任务，完成时 App 已经不在前台，就由**飞书群自定义机器人**推送一张卡片；任务中途停下来问人（提问、工具授权）时也推一张。

只有 Host 半边，**没有客户端脚本、没有心跳**：App 的前后台状态由 Android Agent（仓库根目录 `android/`）的 `MainActivity` 在 `onResume` / `onPause` / 切导航时主动上报。两台机器各自直连 webhook，没有中继。

## 判定链路

```text
App 前台/后台/切导航 ──POST /api/done-notify/presence──▶ 时间线（落盘，保留 24h）
消息到达 ──▶ 查「发出时刻」的状态 ──▶ 前台？记下这条消息（按会话）
中途提问/授权 ──▶ 这一轮有标记？──▶ 4 秒内没被答复、现在不在前台 → 推 webhook
任务结束(idle) ──▶ 这一轮有标记？──▶ 查「现在」的状态 ──▶ 不是前台 → 推 webhook
```

- **消息归属**：只有「发出时 App 在前台」的消息才打标记；标记跟着这一轮走，任务跑多久都不会过期。早于上一轮结束的残留标记直接丢弃。
- **切后台延后 5 秒**：判定「发消息时是否前台」时把 `background` 延后 5 秒生效，容忍消息落库的延迟；**完成判定不延后**。
- **结束后等 4 秒**再判定：锁屏/切后台的上报常常晚到一两秒；这段时间内回到前台就跳过。
- **中途提问不靠 idle**：`ask_user_question` 和工具授权都会卡住这一轮，任务状态一直是运行中，等不到 idle。插件改听宿主的两条瀑布事件 `user-questions/request`（提问）、`approval/request`（授权），判定条件与完成提醒一致。
- **提问也等 4 秒**再判定：4 秒内被答复（说明人就在跟前）或这时仍在前台就不推；锁屏、切后台晚到的上报也赶得上。
- **提问卡片**只放问题与选项标签，不含 `detail`（计划正文等长内容留在 App 里看）；**授权卡片**带工具名和申请理由。
- **不通知**：子代理会话，以及完成时 App 仍在前台的任务。
- **未知即离开**：24 小时内没有任何上报按「不在前台」处理，宁可多发也不静默。

## 数据与文件

| 路径 | 说明 |
| --- | --- |
| `~/.feishu-webhook` | 第一行是飞书群自定义机器人地址；第二、三行可配置姓名和 Open ID，两项都配置后优先艾特。每次投递时读取。见[飞书通知指南](../../docs/notifications.md) |
| `.local/done-notify/config.json` | `{"device": "可选，覆盖设备名前缀"}`；旧 `webhook` 字段不再读取 |
| `.local/done-notify/presence.json` | 前后台时间线（`{version:1, entries:[{at,state}]}`），目录 0700、文件 0600，只留 24 小时 |
| `.local/done-notify/deliver.log` | 诊断日志：`presence` / `mark` / `ask` / `finish` 的判定与投递结果，不记消息正文 |

设备名默认读 accent 的实例名（`.local/data/accent/device.json`），没有 accent 时用 `config.json` 的 `device`，最后退回主机名。`config.json` 在被加载时读取，改完需要重载插件。

## 接口

```http
POST /api/done-notify/presence      # 登录态路由，X-Done-Notify: 1
{"state":"foreground"|"background"} # → 204
```

投递走飞书自定义机器人的 HTTPS Webhook，不跟随重定向；消息类型为 `interactive`，HTTP 成功且 `code === 0` 视为飞书接受。失败重试一次，结果写进 `deliver.log`，不记录地址和正文；迁移未向真实群试发。

完成提醒每轮只发一条消息：设备、标题、耗时及本轮最后一条助手回复的正文，保留原始换行，不发送思考或工具过程。为提问/授权另发一条同类卡片，头部标签换成「等你回答」「等你授权」。整条 Markdown 消息按 UTF-8 限制为 4096 字节（含标题和超长提示）；能放下就发全文，超过时截断并标记，不拆成多条。

## 限制

- 判定依据只有 App 上报的时刻，以服务端时间戳为准；手机时钟不参与判定。
- 「前台」只看 DSH 的 WebView 页面：从 DSH 页面点进 App 的「聊天」入口会算作离开。
- 同一台机器的桌面浏览器发起、而手机 App 恰好在前台时，会被当作 App 发起（无法只凭消息区分来源）。
- 提问/授权提醒同样只认「这一轮是从 App 前台发起的」；桌面发起、手机没参与的任务不会提醒，只能自己在桌面看。
- 一轮里既提问又完成时可能收到两条卡片：先「等你回答」，回答后跑完再「已完成」。
- 群机器人频率限制见[飞书通知指南](../../docs/notifications.md)；前后台上报失败不重试，下一次切换会重新上报。

## 安装

```sh
# 在 dsh-plugin 目录
plugin_manager install_bundle  target: link:/绝对路径/dsh-plugin/plugins/done-notify
```

装好后重载插件（或重启 DSH）生效。在每台运行 DSH 的机器上为服务运行用户配置 `~/.feishu-webhook`；手机端需要 Android Agent 0.11.11 及以上版本才会上报。
