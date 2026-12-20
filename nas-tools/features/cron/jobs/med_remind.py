#!/usr/bin/env python3
"""吃药提醒：推一条带「已吃药」按钮的 Server酱 Max 通知；点了按钮脚本就结束。
没点的话前 10 次每 10 分钟推一次，之后每小时一次再 10 次，推完就收工；点了之后会再补一条确认回执。

按钮走 Server酱 ActionMotion 的 sccall://：手机点确认后由 App 直接发起空体 HTTPS POST，
请求的是配置里的公网地址（由反代把该地址映射到本脚本监听的 127.0.0.1:<端口>）。
脚本收到 POST 就停止推送并退出；同一个地址在浏览器里打开会看到一个确认页。

由工具箱「定时任务」每天 07:40 调用（jobs/med_remind.py），配置在同目录的
.local/data/cron/med-remind.json，SendKey 与其它通知共用 ~/.scmax-key。

  med_remind.py                                 正常运行：监听 → 推送 → 等确认/重推
  med_remind.py --dry-run                       只打印第一条 payload，不监听也不发送
  med_remind.py --interval 0.2 --fast-pushes 3 --slow-interval 0.5 --max-pushes 5   临时缩短节奏做测试
"""
import argparse
import datetime as dt
import html
import json
import os
import re
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]          # dsh-plugin/
CONFIG_FILE = ROOT / '.local' / 'data' / 'cron' / 'med-remind.json'
KEY_FILE = Path.home() / '.scmax-key'
ACCENT_FILE = ROOT / '.local' / 'data' / 'accent' / 'device.json'
KEY_RE = re.compile(r'^scx-(\d+)-[A-Za-z0-9]{20,}$')
TZ = dt.timezone(dt.timedelta(hours=8))
TIMEOUT = 10
MAX_DESP = 32 * 1024

DEFAULTS = {
    # 手机点按钮时请求的公网 HTTPS 地址，形如 https://med.example.com/take。
    # 反代（Lucky 等）把它映射到 listen_host:listen_port；留空则脚本直接报错退出。
    'public_url': '',
    'listen_host': '127.0.0.1',
    'listen_port': 17340,
    'interval_minutes': 10,       # 前 fast_pushes 次的间隔
    'fast_pushes': 10,            # 前几次推得密
    'slow_interval_minutes': 60,  # 超过之后改成每小时
    'slow_pushes': 10,            # 之后每小时再推几次，推完就收工
    'stop_at': '22:00',           # 兜底：到这个钟点还没推完也收工，别和第二天那次抢端口
    'confirm_push': True,         # 点了确认后，再推一条回执，方便回看
    'title': '💊 该吃药了',
    'tags': ['吃药'],
}


def log(text):
    print(f'[{dt.datetime.now(TZ):%Y-%m-%d %H:%M:%S}] {text}', flush=True)


def load_config():
    config = dict(DEFAULTS)
    try:
        saved = json.loads(CONFIG_FILE.read_text(encoding='utf-8'))
    except FileNotFoundError:
        saved = {}
    except (OSError, ValueError) as error:
        sys.exit(f'配置读不出来：{CONFIG_FILE}（{error}）')
    if not isinstance(saved, dict):
        sys.exit(f'配置必须是 JSON 对象：{CONFIG_FILE}')
    config.update({k: v for k, v in saved.items() if k in DEFAULTS})
    return normalize(config)


def normalize(config):
    if isinstance(config['tags'], str):
        config['tags'] = [config['tags']]
    config['interval_minutes'] = float(config['interval_minutes'])
    config['slow_interval_minutes'] = float(config['slow_interval_minutes'])
    config['fast_pushes'] = int(config['fast_pushes'])
    config['slow_pushes'] = int(config['slow_pushes'])
    config['confirm_push'] = config['confirm_push'] is not False and config['confirm_push'] != 'false'
    config['listen_port'] = int(config['listen_port'])
    if config['interval_minutes'] <= 0:
        sys.exit('interval_minutes 必须大于 0')
    if config['slow_interval_minutes'] <= 0:
        sys.exit('slow_interval_minutes 必须大于 0')
    if config['fast_pushes'] < 1:
        sys.exit('fast_pushes 至少为 1')
    if config['slow_pushes'] < 0:
        sys.exit('slow_pushes 不能是负数')
    if not re.fullmatch(r'([01]?\d|2[0-3]):[0-5]\d', str(config['stop_at'])):
        sys.exit('stop_at 要写成 HH:MM，例如 22:00')
    return config


def public_target(config):
    """把配置的公网地址拆成 (host, route, sccall_url)；地址不合法直接退出。"""
    raw = str(config['public_url']).strip()
    parsed = urllib.parse.urlparse(raw)
    if parsed.scheme != 'https' or not parsed.netloc:
        sys.exit(
            '请先在 ' + str(CONFIG_FILE) + ' 里填 public_url，例如 '
            'https://med.example.com/take（必须是手机能访问的公网 HTTPS 地址；'
            'Server酱 的 sccall:// 按钮只认公网 HTTPS，会拒绝内网和回环地址）')
    route = (parsed.path or '/').rstrip('/') or '/'
    title = urllib.parse.quote('确认今天吃过药', safe='')
    sccall = f'sccall://{parsed.netloc}{route}?sc.button=1&sc.style=primary&sc.icon=check&sc.title={title}'
    return parsed.netloc, route, sccall


def device():
    try:
        name = json.loads(ACCENT_FILE.read_text(encoding='utf-8')).get('name')
        if isinstance(name, str) and name.strip():
            return name.strip()
    except Exception:
        pass
    return os.uname().nodename or 'DEV'


def read_key():
    key = (os.environ.get('SERVERCHAN_SENDKEY') or '').strip()
    if not key:
        try:
            key = KEY_FILE.read_text(encoding='utf-8').strip()
        except OSError:
            key = ''
    if not KEY_RE.match(key):
        sys.exit('请先配置有效的 ~/.scmax-key（scx-<uid>-…）')
    return key


def clip(value, limit):
    text = re.sub(r'\s+', ' ', str(value)).strip()
    return text if len(text) <= limit else text[: limit - 1] + '…'


def clip_bytes(text, limit):
    raw = text.encode('utf-8')
    if len(raw) <= limit:
        return text
    suffix = '\n\n…（内容超长，已截断）'
    budget = limit - len(suffix.encode('utf-8'))
    return raw[:budget].decode('utf-8', 'ignore') + suffix


def duration(minutes):
    minutes = float(minutes)
    if minutes >= 60 and minutes % 60 == 0:
        return f'{int(minutes / 60)} 小时'
    return f'{minutes:g} 分钟' if minutes >= 1 else f'{round(minutes * 60)} 秒'


def stop_deadline(config):
    """stop_at 是今天的钟点；钟点之后再手动跑，就把它当成「已经到点」，只推这一次。"""
    hour, minute = (int(part) for part in str(config['stop_at']).split(':'))
    now = dt.datetime.now(TZ)
    return now.replace(hour=hour, minute=minute, second=0, microsecond=0)


def payload_for(config, sccall, count, started):
    now = dt.datetime.now(TZ)
    fast = config['fast_pushes']
    total = fast + config['slow_pushes']
    rhythm = (f'前 {fast} 次每 {duration(config["interval_minutes"])}一次，'
              f'之后每 {duration(config["slow_interval_minutes"])}一次再 {config["slow_pushes"]} 次，'
              f'共 {total} 次')
    title = config['title'] if count == 1 else f"{config['title']} · 第 {count} 次"
    lines = [
        '## 💊 该吃药了',
        '',
        f'**时间**：{now:%Y-%m-%d %H:%M}',
        f'**这是第 {count} 次提醒**',
        f'**节奏**：{rhythm}',
    ]
    if count > 1:
        lines.append(f'**开始**：{started:%H:%M} 起还没确认')
    lines += [
        '',
        '点下面的按钮就是确认，不用打开任何页面：',
        '',
        f'[我吃过药了]({sccall})',
    ]
    desp = '\n'.join(lines)
    return {
        'title': clip(title, 100),
        'short': clip(f'{device()} · {now:%H:%M} · 第 {count} 次，点「我吃过药了」停止', 200),
        'desp': clip_bytes(desp, MAX_DESP),
        'tags': list(config['tags'])[:10],
    }


def send(key, payload):
    uid = KEY_RE.match(key).group(1)
    url = f'https://{uid}.max.ft07.com/v1/send'
    data = json.dumps(payload, ensure_ascii=False).encode('utf-8')
    last = '连接失败、超时或响应无效'
    for attempt in range(2):
        try:
            req = urllib.request.Request(url, data=data, headers={
                'Content-Type': 'application/json',
                'Authorization': f'Bearer {key}',
            }, method='POST')
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                result = json.loads(resp.read())
            if not result.get('pushid'):
                raise RuntimeError('SCMax 响应缺少 pushid')
            return result
        except urllib.error.HTTPError as e:
            last = f'HTTP {e.code}'
        except RuntimeError as e:
            last = str(e)
        except Exception:
            last = '连接失败、超时或响应无效'
        if attempt == 0:
            time.sleep(2)
    raise RuntimeError(last)


def receipt_payload(config, count, started, confirmed_at):
    """点了确认之后再推的那条——Server酱 那边不会回写动作结果，只能靠它留痕。"""
    elapsed = int((confirmed_at - started).total_seconds())
    minutes, seconds = divmod(elapsed, 60)
    took = f'{minutes} 分 {seconds} 秒' if minutes else f'{seconds} 秒'
    rows = [
        f'| 第一次提醒 | {started:%H:%M} |',
        f'| 确认时间 | {confirmed_at:%H:%M} |',
        f'| 用了 | {took}（第 {count} 次提醒时点的） |',
        '| 今日状态 | 已吃完，不再提醒 |',
    ]
    return {
        'title': clip('✅ 已确认 · 吃药', 100),
        'short': clip(f'{device()} · {confirmed_at:%H:%M} 确认 · 第 {count} 次提醒时点的', 200),
        'desp': clip_bytes('## ✅ 已确认吃过药\n\n| 项目 | 内容 |\n| --- | --- |\n' + '\n'.join(rows), MAX_DESP),
        'tags': list(config['tags'])[:10],
    }


class ConfirmHandler(BaseHTTPRequestHandler):
    server_version = 'med-remind'
    protocol_version = 'HTTP/1.1'

    def route_ok(self):
        return (urllib.parse.urlparse(self.path).path.rstrip('/') or '/') == self.server.route

    def reply(self, status, body, content_type='text/plain; charset=utf-8'):
        data = body.encode('utf-8')
        self.send_response(status)
        self.send_header('Content-Type', content_type)
        self.send_header('Content-Length', str(len(data)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(data)
        self.wfile.flush()

    def read_body(self):
        length = int(self.headers.get('Content-Length') or 0)
        if length > 0:
            self.rfile.read(min(length, 64 * 1024))

    def do_POST(self):
        self.read_body()
        if not self.route_ok():
            return self.reply(404, '没有这个接口')
        now = dt.datetime.now(TZ)
        self.reply(200, f'✅ {now:%H:%M} 已确认吃过药，今天不再提醒')
        log(f'{self.address_string()} 点了确认，停止提醒')
        self.server.confirmed.set()

    def do_GET(self):
        if not self.route_ok():
            return self.reply(404, '没有这个接口')
        started = self.server.started
        self.reply(200, PAGE.format(
            started=started.strftime('%Y-%m-%d %H:%M'),
            action=html.escape(self.server.route),
        ), 'text/html; charset=utf-8')

    def log_message(self, *args):
        pass


PAGE = """<!doctype html>
<html lang="zh-CN">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>吃药提醒</title>
<style>
  :root {{ color-scheme: light dark; }}
  body {{ margin: 0; min-height: 100dvh; display: grid; place-items: center;
         font: 16px/1.6 -apple-system, "PingFang SC", "Noto Sans SC", sans-serif;
         background: #f5f6f8; color: #1c1d21; }}
  @media (prefers-color-scheme: dark) {{ body {{ background: #17181c; color: #eceef2; }} }}
  main {{ width: min(86vw, 360px); padding: 28px 24px 24px; border-radius: 20px;
         background: #fff; box-shadow: 0 12px 32px rgba(0,0,0,.08); text-align: center; }}
  @media (prefers-color-scheme: dark) {{ main {{ background: #212329; box-shadow: none; }} }}
  h1 {{ margin: 6px 0 4px; font-size: 22px; }}
  p {{ margin: 6px 0 0; font-size: 14px; opacity: .62; }}
  button {{ margin-top: 24px; width: 100%; height: 48px; border: 0; border-radius: 14px;
           background: #2f6bff; color: #fff; font-size: 17px; font-weight: 600; letter-spacing: .5px; }}
  button:active {{ transform: scale(.98); }}
</style>
<main>
  <div style="font-size:40px">💊</div>
  <h1>该吃药了</h1>
  <p>提醒开始于 {started}<br>点下面的按钮确认，提醒就停</p>
  <form method="post" action="{action}">
    <button type="submit">✅ 我吃过药了</button>
  </form>
</main>
</html>
"""


def start_server(config, route):
    server = ThreadingHTTPServer((config['listen_host'], config['listen_port']), ConfirmHandler)
    server.daemon_threads = True
    server.route = route
    server.started = dt.datetime.now(TZ)
    server.confirmed = threading.Event()
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--config', help=f'配置文件，默认 {CONFIG_FILE}')
    ap.add_argument('--public-url', help='临时覆盖配置里的 public_url')
    ap.add_argument('--port', type=int, help='临时覆盖配置里的 listen_port')
    ap.add_argument('--interval', type=float, help='临时覆盖配置里的 interval_minutes（可写小数，如 0.2）')
    ap.add_argument('--slow-interval', type=float, help='临时覆盖配置里的 slow_interval_minutes')
    ap.add_argument('--fast-pushes', type=int, help='临时覆盖配置里的 fast_pushes')
    ap.add_argument('--slow-pushes', type=int, help='临时覆盖配置里的 slow_pushes')
    ap.add_argument('--stop-at', help='临时覆盖配置里的 stop_at（HH:MM）')
    ap.add_argument('--no-confirm-push', action='store_true', help='确认后不发回执')
    ap.add_argument('--dry-run', action='store_true', help='只打印第一条 payload，不监听也不发送')
    args = ap.parse_args()

    config = load_config()
    if args.public_url:
        config['public_url'] = args.public_url
    if args.port:
        config['listen_port'] = args.port
    if args.interval:
        config['interval_minutes'] = args.interval
    if args.slow_interval:
        config['slow_interval_minutes'] = args.slow_interval
    if args.fast_pushes:
        config['fast_pushes'] = args.fast_pushes
    if args.slow_pushes:
        config['slow_pushes'] = args.slow_pushes
    if args.stop_at:
        config['stop_at'] = args.stop_at
    if args.no_confirm_push:
        config['confirm_push'] = False
    config = normalize(config)
    tz, route, sccall = public_target(config)
    started = dt.datetime.now(TZ)

    if args.dry_run:
        payload = payload_for(config, sccall, 1, started)
        print(json.dumps(payload, ensure_ascii=False, indent=2))
        return

    key = read_key()
    try:
        server = start_server(config, route)
    except OSError as error:
        sys.exit(f'端口 {config["listen_port"]} 起不来（{error}），可能有上一次的提醒还在等确认')
    log(f'监听 {config["listen_host"]}:{config["listen_port"]}{route}，公网地址 {config["public_url"]}')
    deadline = stop_deadline(config)
    total = config['fast_pushes'] + config['slow_pushes']
    try:
        count = 0
        while True:
            count += 1
            try:
                result = send(key, payload_for(config, sccall, count, started))
            except RuntimeError as error:
                sys.exit(f'推送失败：{error}')
            log(f'第 {count} 次提醒已推送（pushid {result["pushid"]}）')
            if count >= total:
                log(f'推满 {total} 次还没确认，今天就到这儿')
                return 1
            gap = config['interval_minutes'] if count < config['fast_pushes'] else config['slow_interval_minutes']
            # 最后一次等待不超过 stop_at，免得到点后还空转一小时
            remain = max(0.0, (deadline - dt.datetime.now(TZ)).total_seconds())
            if server.confirmed.wait(min(gap * 60, remain)):
                confirmed_at = dt.datetime.now(TZ)
                log(f'{confirmed_at:%H:%M:%S} 已确认，结束')
                if config['confirm_push']:
                    try:
                        receipt = send(key, receipt_payload(config, count, started, confirmed_at))
                        log(f'已发确认回执（pushid {receipt["pushid"]}）')
                    except RuntimeError as error:
                        log(f'确认回执没发出去：{error}')
                return 0
            if dt.datetime.now(TZ) >= deadline:
                log(f'到 {config["stop_at"]} 还没确认，放弃今天的提醒')
                return 1
    finally:
        server.shutdown()
        server.server_close()


if __name__ == '__main__':
    sys.exit(main())
