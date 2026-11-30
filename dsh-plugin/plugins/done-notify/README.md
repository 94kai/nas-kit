# 任务完成提醒 · Done notify（独立插件）

`@local/done-notify`：从手机 App 的 WebView 发起的任务，完成时 App 已经不在前台，就通过 clawbot（dsh-im 微信通道）发一条微信。

只有 Host 半边，**没有客户端脚本、没有心跳**：App 的前后台状态由 fn-aio 的 `MainActivity` 在 `onResume` / `onPause` / 切导航时主动上报。

## 判定链路

```text
App 前台/后台/切导航 ──POST /api/done-notify/presence──▶ 时间线（落盘，保留 24h）
消息到达 ──▶ 查「发出时刻」的状态 ──▶ 前台？记下这条消息（按会话）
任务结束(idle) ──▶ 这一轮有标记？──▶ 查「现在」的状态 ──▶ 不是前台 → 发微信
```

- **消息归属**：只有「发出时 App 在前台」的消息才打标记；标记跟着这一轮走，任务跑多久都不会过期。早于轮次起点 60 秒以上的残留标记直接丢弃。
- **切后台延后 5 秒**：判定「发消息时是否前台」时把 `background` 延后 5 秒生效，容忍消息落库的延迟；**完成判定不延后**，已经离开就发。
- **完成即发**：任务结束立刻判断，没有静默期。代价是「完成的同一秒切后台」会漏发一次。
- **不通知**：子代理会话、已绑定微信会话（会在微信里回复）、以及完成时 App 仍在前台的任务。
- **未知即离开**：24 小时内没有任何上报（App 被杀、上报丢失、DSH 重启且状态过期）按「不在前台」处理，宁可多发也不静默。

## 数据与文件

| 路径 | 说明 |
| --- | --- |
| `.local/done-notify/presence.json` | 前后台时间线（`{version:1, entries:[{at,state}]}`），目录 0700、文件 0600，只留 24 小时 |
| `.local/done-notify/config.json` | 投递配置，见下 |
| `.local/done-notify/relay.key` | **只有 Dev 放**：存在才注册代发入口 |

三个文件都在被 Git 忽略的 `.local/` 下，不进仓库、不进发布包。

### config.json

> `<Dev 的 DSH 地址>` 指运行 clawbot 的那台 DSH；地址见本机 `dsh-plugin/.local/deploy-notes.md`，没有就向用户索取。

```jsonc
// Dev（本机直接发）
{ "botId": "wx_…", "targetId": "tgt_…" }

// Mac（转发给 Dev 代发）
{ "remote": { "url": "https://<Dev 的 DSH 地址>/api/done-notify/relay", "token": "<与 Dev 的 relay.key 相同>" } }
```

显式配置，不做自动降级：有 `remote` 就只走转发，没有就用本地 `ctx.dshIm.send`。设备名默认读 accent 的实例名（`.local/data/accent/device.json`），可用 `device` 覆盖。

## 接口

```http
POST /api/done-notify/presence      # 登录态路由，X-Done-Notify: 1
{"state":"foreground"|"background"} # → 204
```

```http
POST /api/done-notify/relay         # 匿名路由，Authorization: Bearer <relay.key>
{"text":"【Mac】…"}                 # → {"sent":true} / 401 / 400 / 502
```

代发入口只在存在 `relay.key` 的机器上注册，只接受 POST、只收一段文本（≤1000 字、请求体 ≤4 KiB），失败只记日志。

## 限制

- 判定依据只有 App 上报的时刻，服务端时间戳为准；手机时钟不参与判定。
- 「前台」只看 DSH 的 WebView 页面：从 DSH 页面点进 App 的「聊天」入口会算作离开。
- 同一台机器的桌面浏览器发起、而手机 App 恰好在前台时，会被当作 App 发起（无法只凭消息区分来源）。
- 上报失败不重试；下一次前后台切换会重新上报。

## 安装

```sh
# 在 dsh-plugin 目录
plugin_manager install_bundle  target: link:/绝对路径/dsh-plugin/plugins/done-notify
```

装好后重载插件（或重启 DSH）生效；改 `config.json` / `relay.key` 同样需要重载。手机端需要 fn-aio 0.11.11 及以上版本才会上报。
