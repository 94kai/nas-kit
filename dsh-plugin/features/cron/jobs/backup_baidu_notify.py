#!/usr/bin/env python3
"""百度网盘备份周报：读飞牛备份服务的数据库，把「备份百度网盘」最近一次结果推到 Server酱 Max。

由工具箱「定时任务」在每周一 20:00 调用（备份任务本身周一 16:00 跑）。只读打开数据库，不碰备份服务。
通知渠道与 done-notify 共用 ~/.scmax-key（scx-<uid>-…），成功返回 pushid 即受理。

  backup_baidu_notify.py             发送，并打印一行结果
  backup_baidu_notify.py --dry-run   只打印 payload，不发送
"""
import argparse
import datetime as dt
import json
import os
import re
import sqlite3
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

DB = '/usr/trim/var/backup_service/basic_backup.db3'
TASK_ID = 563090048  # user_tasks.id：任务「备份百度网盘」
KEY_FILE = Path.home() / '.scmax-key'
KEY_RE = re.compile(r'^scx-(\d+)-[A-Za-z0-9]{20,}$')
TZ = dt.timezone(dt.timedelta(hours=8))
TIMEOUT = 10
MAX_DESP = 32 * 1024
ERROR_HINTS = {84934746: '百度网盘授权失效，去飞牛「备份」页点「重新授权」'}
ACCENT_FILE = Path(__file__).resolve().parents[3] / '.local' / 'data' / 'accent' / 'device.json'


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
        return '失败', f'**原因**：任务从未运行过\n**目标**：{target}', '任务从未运行过'
    start_ms, end_ms, done_n, done_size, new_n, new_size, err, err_msg = op
    start_ms, end_ms = to_ms(start_ms), to_ms(end_ms)
    start, end = ms(start_ms), ms(end_ms)
    outcome = '失败' if err else ('进行中' if end is None else '成功')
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
    short = f'{outcome} · {when}' + (f' · {ERROR_HINTS.get(err, "")}' if err and ERROR_HINTS.get(err) else '')
    return outcome, '\n'.join(lines), short


def device():
    try:
        name = json.loads(ACCENT_FILE.read_text(encoding='utf-8')).get('name')
        if isinstance(name, str) and name.strip():
            return name.strip()
    except Exception:
        pass
    return os.uname().nodename or 'DEV'


def read_key(strict):
    key = (os.environ.get('SERVERCHAN_SENDKEY') or '').strip()
    if not key:
        try:
            key = KEY_FILE.read_text(encoding='utf-8').strip()
        except OSError:
            key = ''
    if not KEY_RE.match(key):
        if strict:
            sys.exit('请先配置有效的 ~/.scmax-key（scx-<uid>-…）')
        return ''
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


def payload_for(task, outcome, body, short):
    desp = f'## ⏰ 定时任务结果\n\n**任务**：{task[0]}\n**结果**：{outcome}\n\n{body}'
    level = '完成' if outcome == '成功' else '告警'
    return {
        'title': clip(f'⏰ 定时 · {task[0]} · {outcome}', 100),
        'short': clip(f'{device()} · {short}', 200),
        'desp': clip_bytes(desp, MAX_DESP),
        'tags': ['家庭', '定时', level],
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
    sys.exit(f'推送失败：{last}')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--dry-run', action='store_true', help='只打印 payload，不发送')
    args = ap.parse_args()
    task, storage, op = load()
    outcome, body, short = build(task, storage, op, dt.datetime.now(TZ).date())
    payload = payload_for(task, outcome, body, short)
    if args.dry_run:
        print(json.dumps(payload, ensure_ascii=False, indent=2))
        return
    key = read_key(strict=True)
    result = send(key, payload)
    print(f'[{dt.datetime.now(TZ):%Y-%m-%d %H:%M:%S}] 已推送：{payload["title"]}（pushid {result["pushid"]}）')


if __name__ == '__main__':
    main()
