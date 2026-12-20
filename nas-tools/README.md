# NAS Tools · 独立工具箱

同一个后端服务两类客户端：本人通过网页使用完整工具箱；DSH 或其他 Agent 通过独立的 Bearer API 发现和调用明确开放的操作。不需要运行 DSH、安装插件或共享 DSH Cookie。旧 `dsh-plugin/` 保留作在用版本及切换前的回退，不是构建或运行依赖。

## 启动

在 NAS 上进入 `/home/xuekai/project/nas-kit/nas-tools`，使用 Node 22.13+、npm：

```sh
npm ci
npm run build
npm run keys     # 首次生成两个独立的 0600 文件；不会打印或覆盖密钥
npm start
```

打开 **http://127.0.0.1:4180/toolbox/**（这里的本机是 NAS）。浏览器弹出认证框时用户名填 `nas`，密码在 `.local/web-password`，只给本人使用。服务默认仅监听回环地址。其他机器通过可信隧道或 HTTPS 反代访问，**不要把 Basic 或 Bearer 凭据发到明文局域网地址**。用 `NAS_TOOLS_PORT` 指定监听端口，`NAS_TOOLS_ORIGIN` 指定浏览器实际使用的站点源（例如 `https://tools.example.org`）；转发整个站点根路径并保留 Authorization。无需修改 DSH、PM2 或 Lucky 才能启动。

首页含音乐、小爱音乐/控制、进京证、账单、定时任务、出门清单、快捷访问/本地 HTML 和连接测速。DSH 原生终端、旁边记及其他独立插件不属于本程序。新目录没有旧账户、设备和清单；需要外部组件的功能不会仅凭 `npm ci` 自动就绪（如音乐下载器、音箱 Python 环境、飞牛音乐服务、系统 crontab）。

### 内网 IP 直连（HTTPS）

在 `.local/lan.crt`、`.local/lan.key` 放置包含该 IP 的 TLS 证书和私钥。设置 `NAS_TOOLS_HOST=192.168.11.111 npm start` 后仅绑定该网卡，网页入口为 `https://192.168.11.111:4180/toolbox/`，沿用原有网页密码及独立 Agent Token。自签证书需通过可信渠道核验指纹并信任；不要分发私钥。Python 客户端可指定 `SSL_CERT_FILE` 为信任的证书文件、`NAS_TOOLS_URL` 为该 HTTPS 源。

## Agent 接入

`skills/nas-tools/` 可以单独复制到 Agent 机器，只有 Python 3 标准库依赖。把**整个目录**放入目标 Agent 的 skills 目录（DSH 可放在 `${DSH_HOME:-$HOME/.dsh}/skills/`），开启会重新发现技能的会话。不要将 `.local/` 随技能分发。不能加载 skill 的客户端也能用以下 CLI 或 HTTP API。

```sh
# 在 NAS 本机；外部 Agent 则配置自己的 HTTPS URL 和私下分发的 token 文件
export NAS_TOOLS_URL=http://127.0.0.1:4180
export NAS_TOOLS_TOKEN_FILE="$PWD/.local/agent-token"
python3 skills/nas-tools/scripts/nas-tools.py list
python3 skills/nas-tools/scripts/nas-tools.py help music
python3 skills/nas-tools/scripts/nas-tools.py call checklist GET /
```

| HTTP（均需 `Authorization: Bearer …`） | 返回/用途 |
| --- | --- |
| `GET /api/v1/tools` | 当前开放的工具名与中文名 |
| `GET /api/v1/tools/<name>` | 方法、路径模板、输入说明和副作用 |
| `POST /api/v1/tools/<name>` | `application/json`，如 `{"module":"assistant","method":"GET","path":"/state"}`（小爱）；一般只需 `method,path`，写入可带 `body` |

目录包括 `music`、`xiaoai`、`bill-manager`、`cron`、`beijing-pass`、`checklist`、`bookmarks`、`local-pages`。用发现接口提供的路由白名单执行；Agent Token 不能直接调用网页 API。登录/安装、改变可操作的文件根目录、进京证办理、定时任务写入、账单上传导出均不对该 Token 开放；读取私人内容和控制真实设备仍需用户授权。账单附件转换也在同一个 `skills/nas-tools/` 内。通过 `POST /api/v1/tools/bill-manager/convert` 发送 multipart（`wechat`, `alipay`, `cmb` 文件字段），返回仅含本次明细的 xlsx；不会上传到正式账单库。首次使用见 [账单整理手册](skills/nas-tools/references/bills.md)。

```sh
python3 skills/nas-tools/scripts/nas-tools.py convert-bills --wechat 本期微信.xlsx -o 整理结果.xlsx
```

## 从旧插件切换

**代码已抽出，正式数据没有自动迁移。** 新服务默认只读写 `nas-tools/.local/`。不要把整个旧 `.local` 软链过来，也不要让两个进程管理同一份数据、crontab 或音箱。先停止新服务；备份旧数据并停止相关旧 Host/worker，再按实际需要离线迁移：

| 来源 | 独立版目标或处理方式 |
| --- | --- |
| `dsh-plugin/.local/bookmarks.json`、`local-pages.json` | `nas-tools/.local/` 下同名文件；本地 HTML 的实际路径仍需存在 |
| `~/.dsh/outing-checklist.json`（或旧配置指定文件） | `nas-tools/.local/outing-checklist.json`，保留 revision |
| `dsh-plugin/.local/data/` 中需要的模块目录 | `nas-tools/.local/data/` 下对应目录；账单模板/规则、音乐下载文件/索引等按模块整体迁移，不复制无关插件数据 |
| `dsh-plugin/.local/integrations.json` | 新 `.local/integrations.json`；保留必要密钥、核对授权根目录及下载器、解释器等绝对路径，尤其不要再指向旧实例的可写目录 |
| 飞牛音乐授权 | 在新网页重新授权；不读取 DSH 凭据库，新授权保存在独立私有文件 |

切换前在旧 UI 停用进京证自动办理，确保没有办理中或待审核监控；新实例会恢复有效保存状态，不应在两侧重复运行。小爱自动启动需要同时显式批准局域网风险与 `XIAOAI_AUTO_START=true`，迁移时保持关闭。定时任务的系统 crontab **不随目录迁移**：检查脚本绝对路径、日志、任务所有权与现有条目，不要直接强制同步。确认新实例数据后再决定是否设置开机启动和更换旧入口；回退前先停新服务，并单独处理切换后产生的新数据。

## 源码

- `features/`：模块业务实现、React 页面与独立页面壳；`scripts/build*.mjs` 仅从本项目源码构建静态资源。
- `server/`：监听与认证、网页路由、工具目录及权限边界；`lib/`：适配既有业务处理器。
- `skills/`：可分发的技能及命令行客户端。

已用空的独立数据在 NAS 临时端口做过构建与 HTTP 冒烟：8 个工具的发现/帮助、清单和账单摘要、网页入口、无认证与越权拒绝。未做浏览器验收、真实办理、播放或正式迁移。
