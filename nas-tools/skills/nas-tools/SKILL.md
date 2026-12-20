---
name: nas-tools
description: 在用户的 NAS 工具箱中查看或修改出门清单、查询书签和本地页面、搜索下载音乐、管理小爱音箱和播放列表、查看进京证、定时任务或转换新账单附件、整理或核对已导入的账单时使用。通过独立 API 发现与调用工具，不需要 DSH 插件。
---

仅在 NAS 上从本技能目录运行，使用 Python 3 标准库。开发机必须先通过 `nas.sh` 在 NAS 上读取本说明，再用 `nas.sh` 执行 CLI；不要在开发机运行客户端或复制 Token。服务地址固定为 `http://127.0.0.1:4181`，只从 `~/.config/nas-tools/token` 读取管理员 Token。未配置就提示用户将 Token 安全写入该文件（权限 0600），不要请用户在对话中粘贴密钥。

1. `python3 scripts/nas-tools.py list`：列出当前服务开放的工具。
2. `python3 scripts/nas-tools.py help <工具名>`：读取受支持方法、路径、输入和副作用。不要猜路径。
3. `python3 scripts/nas-tools.py call <工具名> <方法> '<路径含查询串>' [--module playback|assistant] [--body '<JSON对象>']`。路径参数替换为响应中的真实标识；搜索词等查询值使用 URL 编码。含私人信息的 JSON 可用 `--body -` 从标准输入传入。

**收到微信、支付宝、招行账单附件或订单截图时**，先读 [账单整理手册](references/bills.md)，用 `python3 scripts/nas-tools.py convert-bills --help` 查看远程转换命令。不要使用网页上传接口代替临时转换。

示例：用户要查看出门清单时运行 `python3 scripts/nas-tools.py call checklist GET /`；询问账单导入情况时用 `python3 scripts/nas-tools.py call bill-manager GET /summary`，不要默认取账目正文。

只在用户明确请求的范围内读取私人数据。删除、批量移动/改标签、覆盖规则、下载、播放、控制设备或开启麦克风前，确认目标和范围。清单与书签写入先读取最新 revision；409 时重新读取，不盲重试。写入超时先查状态，不自动重复提交。网页和 skill 同为管理员权限。定时任务支持 `call cron POST /jobs` 新建、`PUT /jobs/<name>` 修改、`DELETE /jobs/<name>` 删除、`POST /sync` 同步、`POST /run` 立即运行（body 为 `{"name":"任务名"}`）。先用 `help cron` 看参数，仅按用户明确要求操作；覆盖外来 crontab 条目必须单独确认，不自动重试立即运行。不要绕过服务改数据。
