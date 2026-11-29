"""Per-speaker wake pipeline time, with no audio or transcripts."""
import json
import logging
import time
from datetime import date, datetime, time as dtime, timedelta
from tempfile import NamedTemporaryFile
from zoneinfo import ZoneInfo

ZONE = ZoneInfo("Asia/Shanghai")
MINUTE = 60_000
DAY = 1440 * MINUTE
KEEP_DAYS = 7
ACTIVE, LISTENING, OFF = range(3)
logger = logging.getLogger(__name__)


class WakeActivity:
    def __init__(self, path):
        self.path = path
        self.state = None
        self.since = self.now_ms()
        self.next_save = time.monotonic() + 300
        self.dirty = False
        try:
            self.minutes = {int(k): v for k, v in json.loads(path.read_text()).items()
                            if isinstance(v, list) and len(v) == 3
                            and all(type(n) is int and 0 <= n <= MINUTE for n in v)
                            and sum(v) <= MINUTE}
        except FileNotFoundError:
            self.minutes = {}
        except (OSError, ValueError, AttributeError):
            self.minutes = {}
            logger.warning("无法读取唤醒运行统计，重新计数")

    @staticmethod
    def now_ms():
        return time.time_ns() // 1_000_000

    def mark(self, state):
        if self.state != state:
            self.advance(self.now_ms())
            self.state = state

    def advance(self, end):
        end = max(self.since, end)
        start = max(self.since, end - DAY * KEEP_DAYS)
        if self.state is not None:
            while start < end:
                key = start // MINUTE
                boundary = min(end, (key + 1) * MINUTE)
                row = self.minutes.setdefault(key, [0, 0, 0])
                row[self.state] += min(boundary - start, MINUTE - sum(row))
                start = boundary
                self.dirty = True
        self.since = end

    def midnights(self, now):
        today = datetime.fromtimestamp(now / 1000, ZONE).date()
        first = today - timedelta(days=KEEP_DAYS - 1)
        return first, today

    @staticmethod
    def midnight(day):
        return int(datetime.combine(day, dtime(), ZONE).timestamp() * 1000)

    def snapshot(self, requested):
        now = self.now_ms()
        first, today = self.midnights(now)
        try:
            day = today if requested == "" else date.fromisoformat(requested)
        except (TypeError, ValueError):
            raise ValueError("统计日期格式应为 YYYY-MM-DD") from None
        if not first <= day <= today:
            raise ValueError("只能查看最近 7 天的唤醒统计")
        self.advance(now)
        start = self.midnight(day)
        start_min = start // MINUTE
        rows = [[i, *self.minutes[start_min + i]] for i in range(1440) if start_min + i in self.minutes]
        return {"day": day.isoformat(), "firstDay": first.isoformat(), "today": today.isoformat(),
                "elapsedMs": min(DAY, now - start), "rows": rows}

    def flush(self, force=False):
        clock = time.monotonic()
        if not force and clock < self.next_save:
            return
        self.next_save = clock + 300
        now = self.now_ms()
        self.advance(now)
        first, _ = self.midnights(now)
        cutoff = self.midnight(first) // MINUTE
        for k in list(self.minutes):
            if k < cutoff:
                del self.minutes[k]
                self.dirty = True
        if not self.dirty:
            return
        try:
            with NamedTemporaryFile(mode="w", dir=self.path.parent, prefix=self.path.name + ".", delete=False) as f:
                temp = self.path.with_name(f.name.rsplit("/", 1)[-1])
                try:
                    json.dump(self.minutes, f, separators=(",", ":"))
                    f.close()
                    temp.replace(self.path)
                finally:
                    temp.unlink(missing_ok=True)
            self.dirty = False
        except OSError:
            logger.warning("无法保存唤醒运行统计，将在下次重试")
