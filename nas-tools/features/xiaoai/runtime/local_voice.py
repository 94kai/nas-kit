"""NAS-only wake word; model files are shared, each worker owns its recording."""
import asyncio
import json
import logging
import re
import sys
import time
import unicodedata
from collections import deque
from datetime import datetime, timedelta, time as dtime
from ctypes import CDLL, byref, c_int, c_void_p
from zoneinfo import ZoneInfo

import open_xiaoai_server as device
from music_search import normalize_keyword
from player_control import get_volume, set_volume
from wake_activity import ACTIVE, LISTENING, OFF, WakeActivity

logger = logging.getLogger(__name__)
ZONE = ZoneInfo("Asia/Shanghai")
RATE = 16000
RECORD_CHANNELS = 8
# 采集声道数不变；各设备分别指定麦克风路数和播放参考。
WAKE_CHANNELS = {"new-speaker": (3, 3), "living-room": (6, 6)}
RECORD_CONFIG = {"pcm": "noop", "channels": RECORD_CHANNELS, "bits_per_sample": 16,
                 "sample_rate": RATE, "period_size": 160, "buffer_size": 480}
DEFAULT_WAKE_WORD = "理想同学"
DEFAULT_WAKE_TOKENS = "l ǐ x iǎng t óng x ué"
KWS_DIR = "kws-zh-en-2025-12"
KWS_MODEL = "epoch-13-avg-2-chunk-16-left-64"
CLOCK = re.compile(r"(?:[01][0-9]|2[0-3]):[0-5][0-9]\Z")


class WakeEchoCancel:
    """Mono microphone and playback reference in synchronized 10 ms blocks."""
    BLOCK = 160
    TAIL_BLOCKS = 30  # 停播后保留 300 ms 的回声尾音处理。

    def __init__(self, np, path):
        self.np = np
        self.lib = lib = CDLL(str(path))
        lib.speex_echo_state_init.argtypes = [c_int, c_int]
        lib.speex_echo_state_init.restype = c_void_p
        lib.speex_echo_ctl.argtypes = [c_void_p, c_int, c_void_p]
        lib.speex_echo_ctl.restype = c_int
        lib.speex_echo_cancellation.argtypes = [c_void_p] * 4
        lib.speex_echo_cancellation.restype = None
        lib.speex_echo_state_destroy.argtypes = [c_void_p]
        lib.speex_echo_state_destroy.restype = None
        self.state = lib.speex_echo_state_init(self.BLOCK, 2048)
        if not self.state:
            raise OSError("无法初始化 SpeexDSP")
        if lib.speex_echo_ctl(self.state, 24, byref(c_int(RATE))) != 0:
            self.close()
            raise OSError("无法设置 SpeexDSP 采样率")
        self.tail = np.empty((2, 0), dtype=np.float32)
        self.tail_blocks = 0

    def close(self):
        self.lib.speex_echo_state_destroy(self.state)

    def process(self, mono, reference):
        np = self.np
        data = np.concatenate((self.tail, np.array([mono, reference], dtype=np.float32)), axis=1)
        size = data.shape[1] // self.BLOCK * self.BLOCK
        self.tail = data[:, size:].copy()
        out = data[0, :size].copy()
        for i in range(0, size, self.BLOCK):
            block = data[:, i:i + self.BLOCK]
            if block[1].any():
                self.tail_blocks = self.TAIL_BLOCKS
            elif self.tail_blocks:
                self.tail_blocks -= 1
            else:
                continue
            mic, ref = block.astype(np.int16)
            target = np.empty(self.BLOCK, dtype=np.int16)
            self.lib.speex_echo_cancellation(self.state, mic.ctypes.data, ref.ctypes.data, target.ctypes.data)
            out[i:i + self.BLOCK] = target
        return out


class QuietWakeGate:
    """Skip wake inference in quiet rooms without discarding the speech onset."""
    PREROLL = RATE // 2
    HOLD = RATE
    OPEN_SAMPLES = RATE * 40 // 1000
    MIN_RMS = 12  # PCM16 input, not the scaled model waveform.
    PLAYBACK_MIN_RMS = 8  # Ignore the low-level reference signal while stopped.

    def __init__(self, np):
        self.np = np
        self.before = np.empty(0, dtype=np.float32)
        self.remaining = 0
        self.above = 0

    def process(self, samples, playing):
        loud = not playing and self.np.mean(samples * samples) >= self.MIN_RMS ** 2
        self.above = min(self.above + samples.size, self.OPEN_SAMPLES) if loud else 0
        if playing or self.above >= self.OPEN_SAMPLES:
            self.remaining = self.HOLD
            if self.before.size:
                samples = self.np.concatenate((self.before, samples))
                self.before = self.np.empty(0, dtype=self.np.float32)
                return samples, True
        elif self.remaining:
            self.remaining = max(0, self.remaining - samples.size)
        else:
            self.before = self.np.concatenate((self.before, samples))[-self.PREROLL:]
            return None, False
        return samples, False


class LocalVoice:
    def __init__(self, root, profile_id, dispatch):
        self.root = root
        self.mic_channels, self.reference_channel = WAKE_CHANNELS.get(profile_id, (6, None))
        has_reference = self.reference_channel is not None
        self.wake_aec_flag = root / f"{profile_id}-wake-aec" if has_reference else None
        self.wake_gate_flag = root / f"{profile_id}-wake-gate" if has_reference else None
        self.wake_aec = self.wake_gate = None
        self.dispatch = dispatch
        self.recognition_history = deque(maxlen=30)
        self.wake_activity = WakeActivity(root / f"{profile_id}-wake-activity.json")
        self.path = root / f"{profile_id}-settings.json"
        source = self.path if self.path.is_file() or profile_id != "new-speaker" else root / "settings.json"
        try:
            self.settings = json.loads(source.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            self.settings = {}
        self.connection = None
        self.recording = False
        self.last_frame_at = 0
        self.error = ""
        self.kws = self.asr = self.stream = None
        self.capture = None
        self.command = None
        self.resume_at = 0
        self.cue_until = 0.0
        self.profile_id = profile_id
        self.level = 0.0
        self.duck_volume = None
        self.lock = asyncio.Lock()
        self.timer = asyncio.create_task(self.run())

    def schedules(self):
        rules = self.settings.get("schedules")
        if isinstance(rules, list):
            return [rule for rule in rules if rule.get("days") and rule.get("start") and rule.get("stop")]
        start, stop = self.settings.get("start"), self.settings.get("stop")
        if start and stop:
            return [{"days": [1, 2, 3, 4, 5, 6, 7], "start": start, "stop": stop}]
        return []

    def edges(self):
        """所有时段规则在昨天到未来 8 天内的切换点，按时间排序。"""
        now = datetime.now(ZONE)
        rules = self.schedules()
        edges = []
        for offset in range(-1, 8):
            day = (now + timedelta(days=offset)).date()
            for rule in rules:
                if day.isoweekday() not in rule["days"]:
                    continue
                for clock, enabled in ((rule["start"], True), (rule["stop"], False)):
                    hour, minute = map(int, clock.split(":"))
                    edges.append((datetime.combine(day, dtime(hour, minute), ZONE), enabled))
        edges.sort(key=lambda item: item[0])
        return edges

    def next_edge(self):
        now = datetime.now(ZONE)
        for at, _ in self.edges():
            if at > now:
                return at
        return None

    @staticmethod
    def _rule_active(rule, now):
        start_hour, start_minute = map(int, rule["start"].split(":"))
        stop_hour, stop_minute = map(int, rule["stop"].split(":"))
        start, stop = dtime(start_hour, start_minute), dtime(stop_hour, stop_minute)
        weekday, clock = now.isoweekday(), now.time()
        if start < stop:
            return weekday in rule["days"] and start <= clock < stop
        # 跨午夜：今天开始、或昨天开始延续到今天
        return (weekday in rule["days"] and clock >= start) or ((weekday - 2) % 7 + 1 in rule["days"] and clock < stop)

    def desired(self):
        override = self.settings.get("override")
        if override and override["until"] > time.time():
            return override["enabled"]
        rules = self.schedules()
        if not rules:
            return bool(self.settings.get("enabled", False))
        now = datetime.now(ZONE)
        return any(self._rule_active(rule, now) for rule in rules)

    @property
    def wake_word(self):
        return self.settings.get("wakeWord", DEFAULT_WAKE_WORD)

    def status(self):
        return {"wakeWord": self.wake_word, "enabled": self.desired(), "recording": self.recording,
                "streaming": self.recording and 0 < time.monotonic() - self.last_frame_at < 3,
                "start": self.settings.get("start"), "stop": self.settings.get("stop"),
                "schedules": self.schedules(), "error": self.error}

    def save(self, settings):
        tmp = self.path.with_suffix(".tmp")
        tmp.write_text(json.dumps(settings, ensure_ascii=False), encoding="utf-8")
        tmp.replace(self.path)
        self.settings = settings

    async def update(self, changes):
        if not isinstance(changes, dict):
            raise ValueError("监听设置必须是对象")
        async with self.lock:
            settings = dict(self.settings)
            next_edge = self.next_edge()
            if set(changes) == {"wakeWord"}:
                word = changes["wakeWord"].strip() if isinstance(changes["wakeWord"], str) else ""
                tokens = self.keyword_tokens(word)
                if word != self.wake_word:
                    # 先准备好新检测器，失败则旧词继续工作。仅替换 KWS，不碰录音或播放器。
                    kws = await asyncio.to_thread(self.build_spotter, word, tokens) if self.recording else None
                    stream = kws.create_stream() if kws else None
                    settings["wakeWord"] = word
                    self.save(settings)
                    self.kws, self.stream = kws, stream
                    logger.info("NAS 唤醒词已更新: %s", word)
                return self.status()
            if set(changes) == {"enabled"} and type(changes["enabled"]) is bool:
                if next_edge:
                    settings["override"] = {"enabled": changes["enabled"], "until": next_edge.timestamp()}
                else:
                    settings["enabled"] = changes["enabled"]
            elif set(changes) == {"schedules"}:
                settings.update(schedules=self.clean_schedules(changes["schedules"]), enabled=False, override=None)
                settings.pop("start", None)
                settings.pop("stop", None)
            elif set(changes) == {"start", "stop"}:
                start, stop = changes["start"], changes["stop"]
                if start is not None or stop is not None:
                    if not all(isinstance(value, str) and CLOCK.fullmatch(value) for value in (start, stop)) or start == stop:
                        raise ValueError("启停时间必须为不同的 HH:MM")
                settings.update(start=start, stop=stop, schedules=[], enabled=False, override=None)
            else:
                raise ValueError("请设置监听开关、唤醒词、监听时段或一组启停时间")
            self.save(settings)
            await self.sync_locked()
            return self.status()

    @staticmethod
    def clean_schedules(rules):
        if rules is None:
            return []
        if not isinstance(rules, list) or len(rules) > 12:
            raise ValueError("监听时段最多 12 条")
        clean = []
        for rule in rules:
            if not isinstance(rule, dict):
                raise ValueError("监听时段格式不正确")
            try:
                days = sorted({int(day) for day in (rule.get("days") or [])})
            except (TypeError, ValueError):
                raise ValueError("星期选择不正确") from None
            if not days or any(day < 1 or day > 7 for day in days):
                raise ValueError("每条时段至少选择一个星期")
            start, stop = rule.get("start"), rule.get("stop")
            if not all(isinstance(value, str) and CLOCK.fullmatch(value) for value in (start, stop)) or start == stop:
                raise ValueError("启停时间必须为不同的 HH:MM")
            clean.append({"days": days, "start": start, "stop": stop})
        return clean

    def keyword_tokens(self, word):
        if not re.fullmatch(r"[\u4e00-\u9fff]{2,8}", word):
            raise ValueError("唤醒词请输入 2–8 个汉字")
        if word == DEFAULT_WAKE_WORD:
            return DEFAULT_WAKE_TOKENS
        try:
            from pypinyin import Style, lazy_pinyin
            from pypinyin.contrib.tone_convert import to_initials, to_finals_tone
        except ImportError as exc:
            raise ValueError("NAS 未安装拼音依赖，暂不能自定义唤醒词") from exc

        def tokenize(phrase):
            return [token for syllable in lazy_pinyin(phrase, style=Style.TONE)
                    for token in (to_initials(syllable, strict=False), to_finals_tone(syllable, strict=False)) if token]

        def toneless(tokens):
            return ''.join(ch for ch in unicodedata.normalize('NFD', ' '.join(tokens)) if not unicodedata.combining(ch))

        tokens = tokenize(word)
        if toneless(tokens) == toneless(tokenize("小爱同学")):
            raise ValueError("请避开原厂唤醒词「小爱同学」及其同音词")
        known = {line.split()[0] for line in (self.kws_dir() / "tokens.txt").read_text(encoding="utf-8").splitlines() if line.strip()}
        if not tokens or any(token not in known for token in tokens):
            raise ValueError("唤醒模型不支持这个词的读音，请换一个")
        return ' '.join(tokens)

    def kws_dir(self):
        path = self.root / KWS_DIR
        return path if (path / "tokens.txt").is_file() else self.root / "kws"

    def build_spotter(self, word, tokens):
        import sherpa_onnx

        kws_dir = self.kws_dir()
        if kws_dir.name == KWS_DIR:
            def pick(name):
                for suffix in (".int8.onnx", ".onnx"):
                    path = kws_dir / f"{name}-{KWS_MODEL}{suffix}"
                    if path.is_file():
                        return str(path)
                raise FileNotFoundError(name)
            encoder, decoder, joiner = pick("encoder"), pick("decoder"), pick("joiner")
        else:
            model = "epoch-12-avg-2-chunk-16-left-64.onnx"
            encoder = str(kws_dir / f"encoder-{model}")
            decoder = str(kws_dir / f"decoder-{model}")
            joiner = str(kws_dir / f"joiner-{model}")
        keywords = self.path.with_suffix(".keywords.txt")
        keywords.write_text(f"{tokens} @{word}\n", encoding="utf-8")
        return sherpa_onnx.KeywordSpotter(tokens=str(kws_dir / "tokens.txt"),
            encoder=encoder, decoder=decoder, joiner=joiner,
            keywords_file=str(keywords), num_threads=1, provider="cpu",
            keywords_score=3.5, keywords_threshold=0.02)

    def load_models(self):
        if self.asr is None:
            sys.path.insert(0, str(self.root / "deps"))
            import numpy as np
            import sherpa_onnx
            self.np = np
            asr_dir = self.root / "asr"
            self.asr = sherpa_onnx.OfflineRecognizer.from_paraformer(
                paraformer=str(asr_dir / "model.int8.onnx"), tokens=str(asr_dir / "tokens.txt"), num_threads=2)
        if self.kws is None:
            self.kws = self.build_spotter(self.wake_word, self.keyword_tokens(self.wake_word))

    def close_wake_aec(self):
        if self.wake_aec is not None:
            self.wake_aec.close()
            self.wake_aec = None

    async def set_recording(self, enabled):
        self.wake_activity.mark(None)
        self.last_frame_at = 0
        self.close_wake_aec()
        self.wake_gate = None
        if enabled:
            await asyncio.to_thread(self.load_models)
            if self.wake_gate_flag is not None and self.wake_gate_flag.is_file():
                self.wake_gate = QuietWakeGate(self.np)
                logger.info("静音唤醒门控已启用（ch%d）", self.reference_channel)
            if self.wake_aec_flag is not None and self.wake_aec_flag.is_file():
                try:
                    self.wake_aec = WakeEchoCancel(self.np, self.root / "echo-deps" / "libspeexdsp.so.1")
                    logger.info("唤醒回声消除已启用（ch%d）", self.reference_channel)
                except OSError as exc:
                    logger.warning("回声消除不可用，继续使用原始麦克风信号: %s", exc)
            # A start timeout is ambiguous. Keep the connection marked as recording so
            # disabling still sends a stop; an unsuccessful stop closes this socket.
            self.recording = True
            self.stream = self.kws.create_stream()
            device.register_fn("on_record", self.on_record)
        else:
            device.unregister_fn("on_record")
            self.capture = self.stream = None
            if self.command and not self.command.done():
                self.command.cancel()
            await self.restore()
        connection = self.connection
        try:
            result = await device.call_device("start_recording" if enabled else "stop_recording",
                                              RECORD_CONFIG if enabled else None, timeout_millis=1600)
            if result.get("code") not in (None, 0):
                raise RuntimeError(result.get("msg") or "音箱拒绝录音指令")
        except Exception:
            device.unregister_fn("on_record")
            self.close_wake_aec()
            if connection:
                connection.close()
            self.recording = False
            raise
        self.recording = enabled
        if not enabled:
            self.wake_activity.mark(OFF)
        logger.info("%s监听%s", self.wake_word, "已开启" if enabled else "已关闭（录音已停止）")

    async def sync(self):
        async with self.lock:
            await self.sync_locked()

    async def sync_locked(self):
        connection = device.connection()
        if connection is not self.connection:
            self.wake_activity.mark(None)
            self.last_frame_at = 0
            device.unregister_fn("on_record")
            self.close_wake_aec()
            self.wake_gate = None
            self.connection = connection
            self.recording = False
            self.capture = self.stream = None
            if self.command and not self.command.done():
                self.command.cancel()
        if connection and self.desired() != self.recording:
            try:
                await self.set_recording(self.desired())
                self.error = ""
            except Exception as exc:
                self.error = "音箱录音控制失败或本地模型不可用"
                logger.warning("%s: %s", self.error, exc)
        if not connection or self.error or (self.recording and time.monotonic() - self.last_frame_at >= 3):
            self.wake_activity.mark(None)
        elif not self.recording:
            self.wake_activity.mark(OFF)

    async def wake_activity_for_day(self, day):
        return self.wake_activity.snapshot(day)

    async def run(self):
        while True:
            await self.sync()
            self.wake_activity.flush()
            await asyncio.sleep(1 if not self.error else 5)

    async def close(self):
        self.wake_activity.mark(None)
        self.wake_activity.flush(force=True)
        self.timer.cancel()
        await asyncio.gather(self.timer, return_exceptions=True)
        if self.recording and device.connection() is self.connection:
            try:
                await self.set_recording(False)
            except Exception:
                logger.warning("退出时未收到停止录音确认，关闭设备连接")

    def on_record(self, raw):
        if not self.recording or self.stream is None:
            return
        try:
            message = json.loads(raw)
            if message.get("tag") != "record":
                return
            pcm = bytes(message["bytes"])
            if not pcm or len(pcm) % (2 * RECORD_CHANNELS):
                return
        except (AttributeError, KeyError, TypeError, ValueError):
            return
        now = time.monotonic()
        self.last_frame_at = now
        skip = now < self.resume_at or (self.command and not self.command.done())
        if skip:
            self.wake_activity.mark(LISTENING)
        if skip and self.wake_aec is None:
            return
        np = self.np
        frames = np.frombuffer(pcm, dtype="<i2").astype(np.float32).reshape(-1, RECORD_CHANNELS)
        mono = frames[:, :self.mic_channels].mean(axis=1)
        wake_mono = self.wake_aec.process(mono, frames[:, self.reference_channel]) if self.wake_aec is not None else None
        if skip:
            return
        if self.capture is not None:
            self.wake_activity.mark(LISTENING)
            chunks, started, last_voice = self.capture
            level = float(np.sqrt(np.mean(mono ** 2)))
            chunks.append(np.clip(mono * (8 / 32768), -1, 1))
            if level >= 40 and now >= self.cue_until:
                last_voice = now
            if now - started >= 4.5 or (last_voice and now - last_voice >= 0.65) or (not last_voice and now - started >= 3.0):
                self.capture = None
                audio_all = np.concatenate(chunks)
                logger.info("收音结束: 时长=%.2f秒", now - started)
                self.command = asyncio.create_task(self.handle_command(audio_all))
            else:
                self.capture = chunks, started, last_voice
            return
        wake_input = mono if wake_mono is None else wake_mono
        if not wake_input.size:
            return
        if self.wake_gate is not None:
            reference = frames[:, self.reference_channel]
            playing = np.mean(reference * reference) >= self.wake_gate.PLAYBACK_MIN_RMS ** 2
            wake_input, resumed = self.wake_gate.process(wake_input, playing)
            if wake_input is None:
                self.wake_activity.mark(LISTENING)
                return
            if resumed:
                self.kws.reset_stream(self.stream)
        energy = float(np.mean(wake_input * wake_input))
        self.level += min(1.0, wake_input.size / (0.4 * RATE)) * (energy - self.level)
        self.wake_activity.mark(ACTIVE)
        self.stream.accept_waveform(RATE, np.clip(wake_input * (8 / 32768), -1, 1))
        while self.kws.is_ready(self.stream):
            self.kws.decode_stream(self.stream)
            if self.kws.get_result(self.stream):
                self.kws.reset_stream(self.stream)
                logger.info("NAS 唤醒命中: %s", self.wake_word)
                self.command = asyncio.create_task(self.answer(self.level))
                return

    # 跨音箱仲裁：两台都听到同一句唤醒时只让一台应答。先命中者优先；命中时间差
    # 在 0.15 秒内比响度，再按设备名兜底，保证两台各自算出的结果一致。
    CLAIM_WINDOW = 2.0
    CLAIM_SETTLE = 0.15
    CLAIM_TIE = 0.15

    def claim_path(self):
        return self.root / f"{self.profile_id}-wake-claim.json"

    def write_claim(self, level):
        try:
            path = self.claim_path()
            tmp = path.with_suffix(".tmp")
            tmp.write_text(json.dumps({"at": time.time(), "level": level}), encoding="utf-8")
            tmp.replace(path)
        except OSError:
            pass

    def claims(self):
        now, found = time.time(), {}
        for path in self.root.glob("*-wake-claim.json"):
            try:
                claim = json.loads(path.read_text(encoding="utf-8"))
                at = float(claim["at"])
            except (OSError, ValueError, KeyError, TypeError):
                continue
            if now - at <= self.CLAIM_WINDOW:
                found[path.name[: -len("-wake-claim.json")]] = {"at": at, "level": float(claim.get("level") or 0)}
        return found

    def answer_first(self, claims):
        mine = claims.get(self.profile_id)
        if mine is None:
            return True
        others = {name: claim for name, claim in claims.items() if name != self.profile_id}
        if any(claim["at"] < mine["at"] - self.CLAIM_TIE for claim in others.values()):
            return False
        group = {self.profile_id: mine}
        group.update({name: claim for name, claim in others.items() if abs(claim["at"] - mine["at"]) <= self.CLAIM_TIE})
        return min(group, key=lambda name: (-group[name]["level"], name)) == self.profile_id

    async def answer(self, level):
        self.write_claim(level)
        await asyncio.sleep(self.CLAIM_SETTLE)
        if self.answer_first(self.claims()):
            await self.cue()
            return
        # 落败方删掉自己的命中，避免影响下一句话在两台之间的取舍。
        try:
            self.claim_path().unlink()
        except OSError:
            pass
        logger.info("另一台音箱已应答，本次保持静默")

    async def duck(self):
        """放歌时先压低音量再收音，让静音判定能生效。"""
        if self.duck_volume is not None:
            return
        try:
            volume = await get_volume()
        except Exception:
            return
        if not volume or volume <= 6:
            return
        self.duck_volume = volume
        try:
            await set_volume(max(6, volume // 4))
        except Exception:
            self.duck_volume = None

    async def restore(self):
        volume, self.duck_volume = self.duck_volume, None
        if volume is None:
            return
        try:
            await set_volume(volume)
        except Exception:
            logger.info("语音收音后恢复音量未确认: %s", volume)

    async def cue(self):
        # 原厂自带本地提示音；直接播放文件，不调用原厂唤醒或云端合成。
        # 提示音本身会被麦克风收进来，1 秒内不把它当作说话，否则会在提示音结束后立刻截断。
        try:
            await device.run_shell("miplayer -f /usr/share/sound-vendor/AiNiRobot/wakeup_zai_01.wav", 2000)
        except Exception:
            logger.info("NAS 唤醒提示音未确认")
        if not (self.recording and self.desired()):
            return
        # 提示音按原音量播完再压低音乐开始收音，避免「在」也被压小声。
        self.cue_until = time.monotonic() + 0.8
        self.capture = [], time.monotonic(), 0
        logger.info("开始收音")
        await self.duck()

    def transcribe(self, audio):
        stream = self.asr.create_stream()
        stream.accept_waveform(RATE, audio)
        self.asr.decode_stream(stream)
        return stream.result.text

    async def handle_command(self, audio):
        at = datetime.now(ZONE).isoformat(timespec="milliseconds")
        raw = ""
        result = None
        corrected = None
        try:
            raw = (await asyncio.to_thread(self.transcribe, audio)).strip()
            text = normalize_keyword(raw).rstrip("。！？?!，,").strip()
            await self.restore()
            if not self.recording or not self.desired():
                return
            result = await self.dispatch(text) if text else "empty"
            if isinstance(result, tuple):
                result, corrected = result
        except Exception as exc:
            result = "failed"
            logger.warning("NAS 本地语音处理失败 (%s)", type(exc).__name__)
        finally:
            if result is not None:
                record = {"at": at, "text": raw[:500], "result": result}
                if corrected:
                    record["correctedText"] = corrected
                self.recognition_history.appendleft(record)
            await self.restore()
            self.resume_at = time.monotonic() + 1
