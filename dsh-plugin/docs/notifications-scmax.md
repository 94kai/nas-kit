# 通知模板 · Server酱 Max（SCMax）

本项目给手机发告警/任务通知统一走 Server酱 Max。本文定义**消息模板**与边界；配置与发送见 [Server酱 Max 通知指南](notifications.md)，官方发送格式文档见 <https://doc.max.ft07.com/guide/send-markdown.md>。

## 接口与鉴权

```http
POST https://<uid>.max.ft07.com/v1/send
Authorization: Bearer $SERVERCHAN_SENDKEY
Content-Type: application/json
```

```json
{
  "title": "✅ 已完成 · 整理 NAS 备份",
  "short": "DEV · 用时 3 分 20 秒 · 已生成周报",
  "desp": "## ✅ 任务完成\n…",
  "tags": ["DEV", "任务完成"]
}
```

- SendKey 形如 `scx-<uid>-…`，只从环境变量或 `~/.scmax-key` 读取，不写进代码、日志或 Git。
- 成功：HTTP 200，返回 `{"pushid":"…","message_id":"…"}`；失败按 HTTP 400/401/403/429 区分。
- 限制：正文 32 KB、title 100 字、short 200 字、tags 最多 10 个（单个 32 字）；账号每分钟 50 条，防火墙 24 小时 1000 次。

## 通用规则

| 字段 | 规则 |
| --- | --- |
| `title` | 必填，单行；去掉换行与多余空格；超过 100 字截断。**前 20 字必须是结论**：`✅ 已完成`、`⏸ 等你回答`、`⏸ 等你授权`、`❌ 失败`、`⏰ 定时`。 |
| `short` | 可选，单行，最多 200 字；格式建议 `设备 · 耗时/状态 · 一句摘要`。不填时 App 会从正文提取。 |
| `desp` | GFM Markdown；不写原始 HTML；图片只允许 `https://`；超过 32 KB 截断并标记。 |
| `tags` | 业务通知按业务归类（如进京证只用 `["进京证"]`）；DSH 任务提醒只用设备名和 `任务完成` 或 `任务询问`（含授权）。通用告警和定时任务可参考下方模板。 |

---

## 跳转到 DSH

正文末尾放一个**独占段落**的 ActionMotion 按钮，点击后按包名拉起 Android 客户端，并把 `session`、`base` 作为 Intent extras 传过去：

```markdown
[打开 DSH 会话](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=external-link&sc.title=打开 DSH 会话)
```

- `sc.button=1` 必须独占一个段落，才会渲染成大按钮；
- `scopen` 首次会弹确认框，勾选「以后不再确认此应用」后一键直达；
- `base` 必须是 URL 编码的 DSH 根地址；不传时客户端用当前 Agent 入口；
- 客户端需已支持 `scopen` 的 extras（Android Agent 0.16.0+）。

## 一步确认：触发请求（sccall://）

按钮点击后由 App 直接对目标发**空体 HTTPS POST**，把响应前 100 字纯文本弹在底部，不打开浏览器。适合「我确认了」「签收」这类一步操作：

```markdown
[✅ 我吃过药了](sccall://med.example.com/take?sc.button=1&sc.style=primary&sc.icon=check&sc.title=确认今天吃过药)
```

- 写法是 `sccall://<主机>/<路径>?<原有参数>&sc.*`，客户端自动换成 `https://`；`sccallback://` 是等价别名。
- 只认公网 HTTPS：客户端强制拒绝 `10.*`、`172.16-31.*`、`192.168.*`、`127.*`、`169.254.*`、`::1`、`fe80::`、`*.local` 与 `http://`，目标必须先经反代暴露。
- 回应就是提示语：返回纯文本一句话（如 `✅ 07:41 已确认吃过药`），客户端不解析 HTML 或 Markdown，只取前 100 字。
- `sc.title`（确认框标题）≤ 30 字，放在查询参数里，写 Markdown 的 `"标题"` 不生效；整个查询串 ≤ 2 KB。
- 点击必弹确认框并展示真实主机名，防止「按钮写 A、实际请求 B」；不想每次都弹只能在 App「已信任的应用」里放行（仅 `scopen`）。
- 点击结果只存在于那次 toast：服务端拿不到回执、也没有更新原消息的接口，想让列表里留痕就在处理完后自己再发一条结果推送（仓库实例 `med-remind` 的「确认回执」就是这么做的）。
- 仓库内实例：定时任务 `med-remind` 的吃药提醒，见 [定时任务文档](features/cron.md)。

## 模板 1：任务完成

`title`：`✅ 已完成 · 整理 NAS 备份`
`short`：`DEV · 用时 3 分 20 秒 · 备份已校验通过`
`tags`：`["DEV","任务完成"]`

```markdown
## ✅ 任务完成

| 项目 | 内容 |
| --- | --- |
| 会话 | 整理 NAS 备份 |
| 设备 | DEV |
| 耗时 | 3 分 20 秒 |
| 完成 | 2026-12-06 07:20 |

### 最后回复

> 备份已校验通过，共 31.6 GB；旧快照保留 7 天。

[打开 DSH 会话](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=external-link&sc.title=打开 DSH 会话)
```

## 模板 2：等你回答

`title`：`⏸ 等你回答 · 整理 NAS 备份`
`short`：`DEV · 备份完成后是否删除 7 天前的快照？`
`tags`：`["DEV","任务询问"]`

```markdown
## ⏸ 需要你回答

**会话**：整理 NAS 备份
**问题**：备份完成后是否删除 7 天前的快照？

- 删除 7 天前的快照
- 全部保留
- 先只删 30 天前的

[去回答](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=bell&sc.title=去回答)
```

## 模板 3：等你授权

`title`：`⏸ 等你授权 · bash`
`short`：`DEV · bash 请求执行 rsync`
`tags`：`["DEV","任务询问"]`

```markdown
## ⏸ 需要你授权

**工具**：`bash`
**理由**：需要执行 `rsync` 同步备份目录。

[去授权](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=check&sc.title=去授权)
```

## 模板 4：失败/告警

`title`：`❌ 失败 · 整理 NAS 备份`
`short`：`DEV · rsync 退出码 23 · Input/output error`
`tags`：`["家庭","DSH","告警"]`

````markdown
## ❌ 任务失败

**会话**：整理 NAS 备份
**阶段**：rsync 同步
**退出码**：`23`

```text
rsync: [sender] read errors mapping "/volume1/photo/2026/12": Input/output error (5)
```

[查看 DSH 会话](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=external-link&sc.title=查看会话)
````

## 模板 5：定时任务

`title`：`⏰ 定时 · backup-baidu-notify · 成功`
`short`：`DEV · 18 分钟 · 下次 12-07 20:00`
`tags`：`["家庭","定时","完成"]`

```markdown
## ⏰ 定时任务完成

| 项目 | 内容 |
| --- | --- |
| 任务 | backup-baidu-notify |
| 结果 | 成功 |
| 耗时 | 18 分钟 |
| 下次 | 2026-12-07 20:00 |

[打开 DSH](scopen://top.fnaio.direct?session=session-xxxx&base=https%3A%2F%2F10.37.64.126%3A3080%2F&sc.button=1&sc.icon=external-link&sc.title=打开 DSH)
```

## 截断与清洗（Node）

```js
const TITLE_MAX = 100, SHORT_MAX = 200, DESP_MAX = 32 * 1024, TAG_MAX = 32, TAGS_MAX = 10;

const oneLine = value => String(value ?? '').replace(/[\r\n]+/g, ' ').replace(/\s+/g, ' ').trim();
const clip = (value, max) => {
  const chars = [...oneLine(value)];
  return chars.length <= max ? chars.join('') : `${chars.slice(0, max - 1).join('')}…`;
};
const clipBytes = (value, max) => {
  if (Buffer.byteLength(value, 'utf8') <= max) return value;
  const suffix = '\n\n…（内容超长，已截断）';
  let out = '';
  for (const char of value) {
    if (Buffer.byteLength(out + char + suffix, 'utf8') > max) break;
    out += char;
  }
  return out + suffix;
};
const cleanTags = values => [...new Set((values ?? []).map(oneLine).filter(Boolean))]
  .slice(0, TAGS_MAX)
  .map(tag => clip(tag, TAG_MAX));
const clipCode = value => String(value ?? '').replace(/[`]/g, 'ˋ').slice(0, 4000);
```

`desp` 里的用户正文建议按段落截断到 4000–8000 字后再拼模板，不要等 32 KB 上限；代码/日志放进围栏代码块并转义反引号。

## 发送示例

```sh
curl -sS -X POST "https://<uid>.max.ft07.com/v1/send" \
  -H "Authorization: Bearer $SERVERCHAN_SENDKEY" \
  -H 'Content-Type: application/json' \
  --data-binary @payload.json
```

```js
const response = await fetch('https://<uid>.max.ft07.com/v1/send', {
  method: 'POST',
  headers: {
    Authorization: `Bearer ${process.env.SERVERCHAN_SENDKEY}`,
    'Content-Type': 'application/json',
  },
  body: JSON.stringify(payload),
  signal: AbortSignal.timeout(10_000),
});
if (!response.ok) throw new Error(`SCMax HTTP ${response.status}`);
const result = await response.json();
// 200 且带 pushid/message_id 即受理；不代表手机已展示。
```

## 注意

- 不要把 SendKey 写进插件配置或提交；运行环境读 `SERVERCHAN_SENDKEY`，或读 `~/.scmax-key`（0600）。
- 正文里不要写原始 HTML；`<`、`>` 用反斜杠转义或放进代码块。
- 图片只能 `https://`，否则会被降级成文字占位。
- 一次任务只发一条；批量结果合并成列表，避免撞每分钟 50 条限制。
- SCMax App 支持桌面未读角标（App 内设置），但角标不是推送 API 字段，服务端控制不了。
