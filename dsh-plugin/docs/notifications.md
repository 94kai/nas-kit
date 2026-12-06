# 给用户发通知：Server酱 Max（SCMax）

项目通知统一走 **Server酱 Max（SCMax）**：手机 App 直接收推送，支持 Markdown、Tag 和 ActionMotion 按钮；不再使用飞书群自定义机器人。消息模板与字段边界见 [SCMax 通知模板](notifications-scmax.md)，官方发送格式文档见 <https://doc.max.ft07.com/guide/send-markdown.md>。

## 配置

在**运行 DSH 的机器上**、用**运行 DSH 的账号**写入 SendKey（形如 `scx-<uid>-…`）：

```sh
(umask 077; printf '%s' 'scx-<uid>-你的密钥' > ~/.scmax-key)
chmod 600 ~/.scmax-key
```

- 也可以不写文件，改用环境变量 `SERVERCHAN_SENDKEY`；两者同时存在时环境变量优先。
- 每台发通知的机器单独配置；密钥不要贴进会话、日志或 Git。
- 旧配置 `~/.feishu-webhook` 不再读取，可以自行删除。

## 发一条通知

```sh
curl -sS -X POST "https://<uid>.max.ft07.com/v1/send" \
  -H "Authorization: Bearer $SERVERCHAN_SENDKEY" \
  -H 'Content-Type: application/json' \
  --data-binary @- <<'JSON'
{
  "title": "✅ 已完成 · 整理 NAS 备份",
  "short": "DEV · 用时 3 分 20 秒 · 备份已校验通过",
  "desp": "## ✅ 任务完成\n\n备份已校验通过，共 31.6 GB。",
  "tags": ["DEV", "任务完成"]
}
JSON
```

成功返回 HTTP 200 和 `{"pushid":"…","message_id":"…"}`，表示 SCMax 已受理，不代表手机已展示或已读。

## 字段

| 字段 | 说明 |
| --- | --- |
| `title` | 必填，单行，最多 100 字；前 20 字放结论。 |
| `short` | 通知栏摘要，最多 200 字；不填时 App 自动从正文提取。 |
| `desp` | GFM Markdown，最大 32 KB；不支持原始 HTML，图片只允许 `https://`。 |
| `tags` | 最多 10 个、单个 32 字；任务提醒只用设备名和 `任务完成` 或 `任务询问`（含授权）。告警和定时任务见[模板文档](notifications-scmax.md)。 |

正文里可以用 `scopen://top.fnaio.direct?session=…&sc.button=1` 放一个跳回 Android Agent 指定会话的按钮，写法见 [模板文档](notifications-scmax.md)。

## 限制

- 账号每分钟 50 条成功受理；防火墙按 Key 滚动 24 小时 1000 次、按 IP 100000 次，超限 HTTP 429。
- `desp` 超过 32 KB 直接 `400 invalid_body`；`title` 为空 `400 invalid_title`；Key 错误 `401`；域名与 Key 的 uid 不匹配 `403 host_mismatch`。
- 通知是“尽力送达”：App 本地 SQLite 保存消息，服务端只中转 72 小时；手机离线时由厂商通道或下次打开 App 补收。
- SCMax 的桌面角标是 App 内设置，不是推送 API 字段。
