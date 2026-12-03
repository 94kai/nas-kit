# local/ · NAS 本地脚本与定时任务

跑在 NAS 上、以 `xuekai` 用户运行的小工具，不随 DSH 插件或 App 发布。运行日志和私有数据放各自目录的 `.local/`（已被仓库 `.gitignore` 忽略）。

## cron/ · 定时任务工具

管当前用户的 crontab。`cron.d/` 里一个文件一条任务，文件名就是任务名，`cron.d/` 是唯一事实来源。

```sh
cron/cron.sh                              # 列出任务，标出是否已安装
cron/cron.sh add <名> <时间> <命令...>      # 新建并安装，例如：
cron/cron.sh add backup-baidu-notify "0 20 * * 1" /usr/bin/python3 /home/xuekai/project/nas-kit/local/bin/backup_baidu_notify.py
cron/cron.sh rm <名>                      # 删除并安装
cron/cron.sh sync                         # 手改过 cron.d/ 后重新安装；crontab 里有别的来源的条目时要加 --force
cron/cron.sh log                          # 看最近的执行日志
```

- `add` 会自动把任务输出追加到 `cron/.local/log/cron.log`；时间写法同 crontab（分 时 日 月 周），时区跟 NAS（Asia/Shanghai）。
- 别用 `crontab -e` 改：下次 `sync` 会按 `cron.d/` 覆盖。`sync` 发现 crontab 里有 `cron.d/` 之外的条目会先停下，确认后才用 `--force`。

## bin/ · 任务脚本

- `backup_baidu_notify.py` — 只读飞牛备份服务的数据库，把「备份百度网盘」最近一次结果推到飞书群：成功绿色卡片，失败红色并艾特 `~/.feishu-webhook` 里配的人，授权失效时附上处理提示。`--dry-run` 只打印不发送。由 cron 每周一 20:00 跑（备份任务本身在周一 16:00）。

## 通知

与 `dsh-plugin/plugins/done-notify` 共用 `~/.feishu-webhook`（Webhook、姓名、Open ID 三行），格式与注意事项见[飞书通知指南](../dsh-plugin/docs/notifications.md)。
