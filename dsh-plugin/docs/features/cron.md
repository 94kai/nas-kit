# 定时任务（2.2.0）

## 目的、入口与非目标

在工具箱里管理 **运行 DSH 的用户**（NAS 上为 `xuekai`）的 crontab：看任务、新建、编辑、启停、删除、同步到 crontab、立即运行、看执行日志和当前 crontab 全文。任务以该用户身份执行任意命令，所以这个功能只面向本人；不负责 DSH 自己的 schedule（会话级定时消息），也不管其它用户的 crontab。

- 入口：工具箱首页卡片与主面板 `pocket-kit.cron`，由 `features/utilities/client.js` 装配（第四个 utility 视图）；Host 条目 `pocket-kit-cron`，子路径 `@local/pocket-kit/cron`。
- Host 关闭时页面仍在，请求返回 503；页面不缓存任务列表，每次打开重新读取。
- 自带一条任务 `backup-baidu-notify`：每周一 20:00 把飞牛「备份百度网盘」最近一次结果推到 Server酱 Max，脚本在 `jobs/backup_baidu_notify.py`（只读飞牛备份数据库，通知渠道与 done-notify 共用 `~/.scmax-key`）。
- 周报只用 `百度网盘` 标签，标题为 `⏰ 备份百度网盘 · 成功/进行中/失败`；若当天无记录，正文会注明展示的是最近一次结果。

## API 与行为

路由走 utility 骨架：`POST /api/pocket-kit/cron`，JSON envelope `{path,method,body}`，要求同源、`Content-Type: application/json` 和 `X-Pocket-Kit: 1`；路径限制在 `/api/modules/cron` 内。Agent 工具 `pocket_cron` 只放行 GET，所有写操作 `userOnly`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/status` | 就绪状态、用户、任务数、启用数、运行中任务、外来条目数 |
| GET | `/jobs` | 任务列表、`inSync`、外来条目、当前 crontab 全文、日志路径 |
| POST | `/jobs` | 新建 `{name,schedule,command,enabled?,force?}`，201；重名 409 |
| PUT | `/jobs/<name>` | 编辑 `{schedule?,command?,enabled?,force?}`，未传的字段沿用原值，名称不可改 |
| DELETE | `/jobs/<name>` | 删除，可带 `{force}` |
| POST | `/sync` | 按任务列表重装 crontab，可带 `{force}` |
| POST | `/run` | `{name,timeout?}` 立即运行，默认 120 秒、上限 540 秒，输出截最后 8 KB |
| GET | `/log?lines=100` | 执行日志末尾，1–500 行，只读文件末尾 256 KB |
| GET | `/crontab` | 当前 crontab 全文 |

校验：任务名 `^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$`；时间必须 5 段且每段只含数字和 `* / , ? -`；命令非空、不超过 1000 字、不能含 `%` 或换行（crontab 把 `%` 当换行）。写操作先做外来条目检查再改 `jobs.json`，不会出现「文件改了、crontab 没改」的半成品。

crontab 由任务列表**整个覆盖**生成：固定头部（`SHELL=/bin/sh`、`PATH`、`LANG=C.UTF-8`、`MAILTO=""`）加每条启用任务一行，输出统一追加到 `.local/data/cron/cron.log`。停用的任务保留在列表但不写入。覆盖前比对 `crontab -l` 与当前列表的渲染结果：crontab 里出现列表之外的非注释行即视为外来条目，`sync`/保存/删除返回 409 并在页面列出这些行，只有显式 `force` 才覆盖。

## 数据与隐私

- `.local/data/cron/jobs.json`：`{version:1,jobs:[{name,schedule,command,enabled,createdAt,updatedAt}]}`，目录 0700、文件 0600，临时文件 + rename 原子写。它不在 `files` 清单里，不进安装包，不入 Git。
- `.local/data/cron/cron.log`：所有任务（含手动运行）的输出，手动运行会加一行带时间、退出码和用时的头。日志可能包含任务自身的输出，页面只回显末尾有限行。
- 命令里不要写凭据；需要凭据的任务自己去读运行用户的私有文件（如 `~/.scmax-key`），页面和 API 原样显示命令，不做脱敏。

## 重要决策

- 任务列表存 JSON 而不是一文件一任务：页面需要整表读写与校验，JSON 一次原子写更简单；「一文件一任务」的好处只在手工编辑，而这里明确以页面为唯一入口。
- 整个覆盖而不是增删单行：crontab 没有事务，整表覆盖才能保证「列表即事实」；代价是必须配外来条目保护，所以 `force` 只在页面看过列表后由本人确认。
- 立即运行直接 `sh -c` 任务命令，不经过 crontab：方便从页面验证任务本身；与 cron 执行的差别只是环境变量更干净（同样只给 `HOME`/`PATH`/`LANG`）。
- 前端只做中文，不接 locale：遵循 dsh-plugin 的只考虑中文约定；`locale/*.json` 只保留包元信息。

## 生命周期

Host 条目由 `mountUtility` 注册：`CronModule` 在 `factory` 里读 `jobs.json`，卸载时 `shutdown()` 置 `closed`，之后的请求返回 503；正在运行的「立即运行」子进程不强制终止，让其自然结束（杀掉可能损坏任务自身的数据）。页面卸载时 `useApi` 中止未完成的请求；`execFile` 设有超时与 1 MB 输出上限。

## 移动端

复用 utilities 共享样式：44px 控件、16px 输入、可换行长命令（`pk-cron-cmd` 等宽 + `overflow-wrap:anywhere`）、`<dialog>` 弹层限制在 `100dvh` 内只有正文滚动、底部安全区留白、所有动作不依赖 hover；删除与强制覆盖都有确认。加载中、空列表、未同步、外来条目、运行结果、日志为空各有状态。真机软键盘与四档宽度截图未做，见下文。

## 验证结果与限制

- `npm run build` 通过（Node v26.13.1，2.2.0）：`dist/client.js` 已含 cron 视图，`/toolbox` 迷你壳一并生成。
- 迁移：用 `CronModule.save(..., force)` 写入 `jobs.json` 并覆盖 crontab，返回 `inSync=true`、无外来条目；`crontab -l` 为新渲染结果；周报脚本在新路径 `--dry-run` 正常。
- `dsh --profile web --dump-config` 出现 `pocket-kit-cron` 条目；`pm2 restart dsh` 后 online，重启后日志无报错。未登录探测三条路由统一 401（登录门槛在路由之前），Host 实际响应须在 GUI 打开「定时任务」卡片确认，由用户刷新原页面验证。
- 未执行：浏览器四档宽度与真机软键盘验收；`npm run check` / `npm test` 按仓库约定未运行。

## 变更记录

- 2.2.0：新增功能；`local/` 下临时的 `cron.sh` 与周报脚本迁入本功能并删除 `local/`，crontab 由本模块接管（迁移时用 `force` 覆盖了旧工具写入的一行）。
