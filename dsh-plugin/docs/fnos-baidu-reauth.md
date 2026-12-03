# 飞牛备份 · 百度网盘自动重新授权（runbook）

## 背景

飞牛「备份」里的「备份百度网盘」任务（`user_tasks.id=563090048`，周一 16:00）走百度网盘 OAuth。refresh_token 失效后每次运行报 `84934746`（前端 `isAuthExpired`），只能人工在界面重新授权；周报由工具箱「定时任务」里的 `backup-baidu-notify` 每周一 20:00 推到飞书。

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
- **NAS 到百度全通**（v4/v6 均 200）。所以浏览器自动化必须在 **NAS 上的 DSH**（`dsh.xuekai.top:8888`，profile `web`，已装 `@restregular/dsh-visual-browser`）里跑；飞书通知直接用 NAS 的 `~/.feishu-webhook`。

## 定时任务（建在 NAS DSH）

- 每周一 12:20（Asia/Shanghai）：`DTSTART;TZID=Asia/Shanghai:20261207T122000` + `RRULE:FREQ=WEEKLY;BYDAY=MO;BYHOUR=12;BYMINUTE=20`。备份 16:00 跑、周报 20:00 发，顺序正好。
- 每次流程：打开 fnOS 备份页 → 看卡片是否仍有「第三方授权信息失效 / 重新授权」→ 没有就发飞书「授权正常」结束；有则走上面的授权路径 → 百度需要登录时发飞书叫人，并轮询页面等待（给足时间）→ 成功或失败都发飞书。
- 建议 `target=this_session`：同一工作区复用浏览器 profile，百度登录态能跨周保留；换新会话则每次都可能要重新登录百度。

## 辅助信号

- 打开备份页会触发 `/usr/trim/logs/backup_service.log` 里的 `refreshing baidu_netdisk token`，紧随其后的结果行可作辅助判断（失效时是 `No token was changed!` + RESTY 解析错误）。
- `operations` 表最新 `error_code=84934746` 只说明**上次运行**失败，不反映 token 当前状态。

## 2026-12-03 探索记录

本机浏览器登录 fnOS、进入备份、定位到真入口并点开百度标签，因本机网络被拒而止步；未完成授权，未创建定时任务。
