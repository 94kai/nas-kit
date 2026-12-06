# 飞牛备份 · 百度网盘自动重新授权（runbook）

## 背景

飞牛「备份」里的「备份百度网盘」任务（`user_tasks.id=563090048`，周一 16:00）走百度网盘 OAuth。refresh_token 失效后每次运行报 `84934746`（前端 `isAuthExpired`），只能人工在界面重新授权；周报由工具箱「定时任务」里的 `backup-baidu-notify` 每周一 20:00 推到 Server酱 Max。

## 前端到底怎么触发授权

读自 `/usr/trim/www/assets/BackupAndSync-*.js`：

- 任务卡片上的「重新授权」**只是打开任务编辑器**（`ha.onClick → editBackupTask`），不是授权入口。
- 编辑器「备份文件位置」tab 滚到下面的「备份目的地位置」：`百度网盘 · 第三方授权信息失效 · 重新授权`（红字）才是真入口——`ds.openOAuth → fileBackup.getAuthUrl({type:6, redirectUrl: origin + '/static/oauth.html'})`，**新标签**打开 `openapi.baidu.com` 的 OAuth 页。
- 百度同意后回跳 `/static/oauth.html?nonce=…`，页面把 nonce 交回 opener，前端调更新接口写入新 token；编辑器里授权状态变为正常，再点「确认」保存。

## 界面路径（1280×800 视口，坐标仅供参考）

1. `https://nas.xuekai.top:8888` 登录（勾「保持登录」）→ 桌面「备份」→ 左侧「备份飞牛」。
2. 「备份百度网盘」卡片 → 文字「重新授权」（一个 SPAN，≈(798,416)）→ 打开编辑器。
3. 编辑器里滚到「备份目的地位置」→ 红字「重新授权」（≈(591,550)）→ 新标签打开百度。
4. 百度页：未登录则扫码 / 登录（需人工）；已登录则点「同意」。授权成功后回到 fnOS 标签，编辑器点「确认」。
5. 卡片上的「错误原因：网盘授权不可用或过期」消失即为恢复。

## 网络约束（决定在哪台机器跑）

- **本机（10.37.64.x）到不了百度**：DNS 把 `openapi.baidu.com`、`pan.baidu.com`、`www.baidu.com` 全解析到 ULA `fdbd:dc01:16::90`，v4/v6 均超时。本机 DSH 的浏览器打不开授权页（已实测 `ERR_CONNECTION_TIMED_OUT`）。
- **NAS 到百度全通**（v4/v6 均 200）。所以浏览器自动化必须在 **NAS 上的 DSH**（`dsh.xuekai.top:8888`，profile `web`，已装 `@restregular/dsh-visual-browser`）里跑；SCMax 通知直接用 NAS 的 `~/.scmax-key`。

## 怎么跑：CDP 遥控 NAS 上的无头 Chrome（零 NAS token）

不在 NAS 的 DSH 里开会话。本机 DSH 用 `nas.sh` 在 NAS 上跑 `dsh-plugin/scripts/fnos-reauth-cdp.mjs`（零依赖，Node ≥ 22 自带 WebSocket/fetch），它通过 CDP 遥控 NAS 上一个独立 profile 的无头 Chrome：

- Chrome：`~/tools/visual-browser-chrome/opt/google/chrome/chrome`（与 DSH 浏览器插件同一个二进制，profile 独立：`~/.local/share/fnos-reauth/chrome-profile`，飞牛「保持登录」与百度登录态都留在里面）。监听 `127.0.0.1:9333`，仅 NAS 本机；脚本首次调用自动拉起。
- 飞牛凭据：`~/.local/share/fnos-reauth/config.json`（0600，`{"user","pass"}`），只在会话过期落到登录页时用。
- 子命令：`check`（只检测，取消退出）；`reauth [--notify]`（检测 → 失效才授权 → 要扫码就截图到 `/tmp/fnos-reauth-qr-*.png` 并 SCMax 叫人、最多等 15 分钟 → 点确认 → 成败都发 SCMax）；另有 nav/text/find/clicktext/fill/shot/eval 等单步指令供排障。
- **检测依据**：编辑器「备份目的地位置」显示「第三方授权信息失效」= 失效；显示账号名与容量 = 正常。卡片上的「重新授权」不能用——它反映上一次运行的错误码，要等下次备份成功才消失。

## 定时任务（建在本机 DSH）

- 「巡检百度网盘备份授权」（`schedule-3206abe6`）：每周一 12:20，`DTSTART;TZID=Asia/Shanghai:20261207T122000` + `RRULE:FREQ=WEEKLY;BYDAY=MO;BYHOUR=12;BYMINUTE=20`，target=this_session；prompt 即执行 `reauth --notify` 并汇报，二维码出现时取回图片在会话里展示。
- 顺序：12:20 巡检授权 → 16:00 飞牛备份 → 20:00 周报（工具箱定时任务 `backup-baidu-notify`）。

## 辅助信号

- 打开备份页会触发 `/usr/trim/logs/backup_service.log` 里的 `refreshing baidu_netdisk token`，紧随其后的结果行可作辅助判断（失效时是 `No token was changed!` + RESTY 解析错误）。
- `operations` 表最新 `error_code=84934746` 只说明**上次运行**失败，不反映 token 当前状态。

## 2026-12-03 探索记录

本机浏览器登录 fnOS、进入备份、定位到真入口并点开百度标签，因本机网络被拒而止步；未完成授权，未创建定时任务。

## 2026-12-03 验证记录

- 本机浏览器：登录 fnOS → 备份 → 两处「重新授权」→ 新标签 openapi.baidu.com，因本机网络被拒止步。
- NAS 无头 Chrome：同流程走通；百度扫码（人工）后目的地显示「音樂V純粹 1.27 TB / 2 TB」，`storages` 表旧授权行被替换（create_time 23:29:06），点「确认」。
- `check` 与 `reauth --notify` 各跑一次通过，SCMax 已收到「授权正常」；定时任务已建。
- 未验证：百度登录态能保留多久（过期时巡检会发 SCMax 叫人扫码，二维码在本机 DSH 会话里）。
