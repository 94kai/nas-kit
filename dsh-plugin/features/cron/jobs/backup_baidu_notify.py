#!/usr/bin/env python3
"""百度网盘备份周报：读飞牛备份服务的数据库，把「备份百度网盘」最近一次结果推到飞书群。

由 local/cron 在每周一 20:00 调用（备份任务本身周一 16:00 跑）。只读打开数据库，不碰备份服务。
通知渠道与 done-notify 共用 ~/.feishu-webhook：第一行 Webhook，第二、三行姓名和 Open ID（可选）。

  backup_baidu_notify.py             发送，并打印一行结果
  backup_baidu_notify.py --dry-run   只打印卡片内容，不发送
"""
import argparse
import datetime as dt
import json
import re
import sqlite3
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

DB = '/usr/trim/var/backup_service/basic_backup.db3'
TASK_ID = 563090048  # user_tasks.id：任务「备份百度网盘」
WEBHOOK_FILE = Path.home() / '.feishu-webhook'
WEBHOOK_RE = re.compile(r'^https://open\.(?:feishu\.cn|larksuite\.com|larkoffice\.com)/open-apis/bot/v2/hook/[\w-]+$')
TZ = dt.timezone(dt.timedelta(hours=8))
TIMEOUT = 10
ERROR_HINTS = {84934746: '百度网盘授权失效，去飞牛「备份」页点「重新授权」'}


def to_ms(value):
    """库里的时间戳秒、毫秒混用（operations 是秒，user_tasks/storages 是毫秒）：大于 1e11 的才是毫秒。"""
    return value * 1000 if value and value < 1e11 else value


def ms(value):
    return dt.datetime.fromtimestamp(value / 1000, TZ) if value else None


def size(n):
    for unit in ('B', 'KB', 'MB', 'GB', 'TB'):
        if n < 1024 or unit == 'TB':
            return f'{n:.0f} {unit}' if unit == 'B' else f'{n:.1f} {unit}'
        n /= 1024


def took(start_ms, end_ms):
    h, rest = divmod(max(0, (end_ms - start_ms) // 1000), 3600)
    m, s = divmod(rest, 60)
    if h:
        return f'{h} 小时 {m} 分'
    return f'{m} 分 {s} 秒' if m else f'{s} 秒'


def load():
    con = sqlite3.connect(f'file:{DB}?mode=ro', uri=True, timeout=5)
    try:
        task = con.execute('SELECT name, target_path FROM user_tasks WHERE id = ?', (TASK_ID,)).fetchone()
        if task is None:
            sys.exit(f'数据库里没有任务 {TASK_ID}')
        storage = con.execute(
            'SELECT s.name, s.user_name FROM storages s JOIN user_tasks t ON t.target_id = s.id WHERE t.id = ?',
            (TASK_ID,)).fetchone()
        op = con.execute(
            'SELECT start_time, finished_time, completed_count, completed_size, actual_count, actual_size,'
            ' error_code, error_message FROM operations WHERE task_id = ? ORDER BY start_time DESC LIMIT 1',
            (TASK_ID,)).fetchone()
    finally:
        con.close()
    return task, storage, op


def build(task, storage, op, today):
    name, target_path = task
    target = f'{storage[0]}（{storage[1]}）{target_path}' if storage else target_path
    if op is None:
        return '失败', 'red', f'**原因**：任务从未运行过\n**目标**：{target}'
    start_ms, end_ms, done_n, done_size, new_n, new_size, err, err_msg = op
    start_ms, end_ms = to_ms(start_ms), to_ms(end_ms)
    start, end = ms(start_ms), ms(end_ms)
    outcome, color = ('失败', 'red') if err else ('进行中', 'orange') if end is None else ('成功', 'green')
    when = f'{start:%Y-%m-%d %H:%M} 开始' + (f'，用时 {took(start_ms, end_ms)}' if end else '，尚未结束')
    lines = [f'**时间**：{when}']
    if err:
        lines.append(f'**原因**：{(ERROR_HINTS.get(err) or err_msg or "未提供错误信息")[:120]}（错误码 {err}）')
    if done_n or done_size:
        extra = f'，本次新传 {new_n} 个 / {size(new_size)}' if new_n else ''
        lines.append(f'**文件**：{done_n:,} 个，共 {size(done_size)}{extra}')
    lines.append(f'**目标**：{target}')
    if start.date() != today:
        lines.append('⚠️ 今天没有运行记录，以上是最近一次')
    return outcome, color, '\n'.join(lines)


def read_webhook(strict):
    try:
        lines = [l.strip() for l in WEBHOOK_FILE.read_text(encoding='utf-8').splitlines()]
    except OSError:
        lines = []
    webhook, name, open_id = (lines + ['', '', ''])[:3]
    if not WEBHOOK_RE.match(webhook):
        if strict:
            sys.exit('请先配置有效的 ~/.feishu-webhook')
        return '', ''
    at = f'<at id={open_id}></at> ' if name and re.fullmatch(r'ou_[\w-]+', open_id) else ''
    return webhook, at


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def send(webhook, card):
    data = json.dumps({'msg_type': 'interactive', 'card': card}, ensure_ascii=False).encode()
    opener = urllib.request.build_opener(NoRedirect)
    last = '连接失败、超时或响应无效'
    for attempt in range(2):
        try:
            req = urllib.request.Request(webhook, data=data, headers={'Content-Type': 'application/json'}, method='POST')
            with opener.open(req, timeout=TIMEOUT) as resp:
                code = json.loads(resp.read()).get('code')
            if code != 0:
                raise RuntimeError(f'飞书错误码 {code}')
            return
        except urllib.error.HTTPError as e:
            last = f'HTTP {e.code}'
        except RuntimeError as e:
            last = str(e)
        except Exception:
            pass
        if attempt == 0:
            time.sleep(2)
    sys.exit(f'推送失败：{last}')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--dry-run', action='store_true', help='只打印卡片内容，不发送')
    args = ap.parse_args()
    task, storage, op = load()
    outcome, color, body = build(task, storage, op, dt.datetime.now(TZ).date())
    webhook, at = read_webhook(strict=not args.dry_run)
    if outcome != '成功':
        body = at + body
    title = f'{task[0]} · {outcome}'
    if args.dry_run:
        print(title)
        print(re.sub(r'ou_\w+', 'ou_***', body))
        return
    send(webhook, {
        'schema': '2.0',
        'header': {'title': {'tag': 'plain_text', 'content': title}, 'template': color},
        'body': {'elements': [{'tag': 'markdown', 'content': body}]},
    })
    print(f'[{dt.datetime.now(TZ):%Y-%m-%d %H:%M:%S}] 已推送：{title}')


if __name__ == '__main__':
    main()
