from __future__ import annotations

import logging
import os
import re
import threading
import time

from music_search_core import MusicIndexer
from music_search_core import MusicIndexStore
from music_search_core import MusicSearchEngine
from stop_commands import is_stop_command


logger = logging.getLogger(__name__)


def normalize_keyword(text: str) -> str:
    return text.strip().strip("：:，,。！？!？")


def extract_play_keyword(text: str, play_keywords: list[str] | None = None) -> str | None:
    prefixes = play_keywords or []
    for prefix in prefixes:
        normalized_prefix = normalize_keyword(prefix)
        if normalized_prefix and text.startswith(normalized_prefix):
            keyword = normalize_keyword(text[len(normalized_prefix) :])
            return keyword or None
    return None


def is_stop_play_command(text: str, stop_keywords: set[str] | list[str] | None = None) -> bool:
    return is_stop_command(text, stop_keywords)


class MusicSearcher:
    def __init__(
        self,
        music_dirs: list[str] | None = None,
        max_results: int = 50,
        extensions: set[str] | None = None,
        index_file: str = "",
    ):
        self.music_dirs = music_dirs or []
        self.max_results = max_results
        self.extensions = set(extensions or set())
        self._songs = []
        self._lock = threading.RLock()

        self._indexer = MusicIndexer(extensions=self.extensions)
        self._search_engine = MusicSearchEngine()
        self._store = MusicIndexStore(index_file=os.path.abspath(index_file) if index_file else "")
        self._load_from_file()

    def has_dirs(self) -> bool:
        return len(self.music_dirs) > 0

    def index_size(self) -> int:
        with self._lock:
            return len(self._songs)

    def refresh_index(self) -> int:
        with self._lock:
            previous = self._songs[:]
        songs = self._indexer.build(self.music_dirs, previous_songs=previous)
        with self._lock:
            self._songs = songs
        self._store.save(songs)
        return len(songs)

    def find(self, keyword: str, phonetic_fallback: bool = False) -> list[str]:
        keyword_lower = normalize_keyword(keyword).lower()
        log_keyword = "[语音]" if phonetic_fallback else keyword
        if not keyword_lower:
            return []
        with self._lock:
            snapshot = self._songs[:]
        total_matches, selected = self._search_engine.search_with_count(
            snapshot,
            keyword_lower,
            self.max_results,
        )
        if total_matches == 0:
            started = time.perf_counter()
            total_matches, selected = self._search_engine.search_numbers_with_count(
                snapshot,
                keyword_lower,
                self.max_results,
            )
            if total_matches:
                logger.info(
                    "数字写法兜底: 关键词=%s 总匹配=%d 返回=%d 耗时=%.0f毫秒",
                    log_keyword,
                    total_matches,
                    len(selected),
                    (time.perf_counter() - started) * 1000,
                )
        if total_matches == 0 and phonetic_fallback:
            total_matches, selected = self._search_engine.search_phonetic_with_count(
                snapshot, keyword_lower, self.max_results,
            )
            logger.info("语音同音字兜底: 关键词=%s 总匹配=%d 返回=%d", log_keyword, total_matches, len(selected))
        logger.info(
            "内存搜索完成: 关键词=%s 总索引=%d 总匹配=%d 返回=%d 返回上限=%d",
            log_keyword,
            len(snapshot),
            total_matches,
            len(selected),
            self.max_results,
        )
        return selected

    def find_spoken_title_prefix(self, keyword: str) -> tuple[str, str] | None:
        query = normalize_keyword(keyword).lower()
        with self._lock:
            songs = self._songs[:]
        longest = ""
        paths = set()
        for song in songs:
            title = normalize_keyword(song.title_lower or os.path.splitext(song.name_lower)[0])
            if len(title) < 4 or not query.startswith(title) or len(query) == len(title):
                continue
            if len(title) > len(longest):
                longest, paths = title, set()
            if len(title) == len(longest):
                paths.add(song.path)
        if len(paths) != 1:
            return None
        tail = query[len(longest):].lstrip(" ：:，,。！？!？-·《》()（）")
        # 数字、集数、歌手或版本限定可能是指令的一部分，宁可不播也不删掉。
        if (len(tail) < 2 or not re.match(r"[\u4e00-\u9fff]", tail)
                or re.match(r"(?:第|[零〇一二三四五六七八九十百两]+(?:集|期|季|部|章|首|版)|原唱|翻唱|现场|伴奏|合唱|纯音乐|演唱|版本|版|的版本)", tail)):
            return None
        for song in songs:
            for artist in re.split(r"[,，、/&;；]", song.artist_lower):
                artist = artist.strip()
                if len(artist) >= 2 and tail.startswith(artist):
                    return None
        return paths.pop(), longest

    def random_pick(self) -> list[str]:
        with self._lock:
            snapshot = self._songs[:]
        selected = self._search_engine.random_pick(snapshot, self.max_results)
        logger.info(
            "随机选歌完成: 曲库总数=%d 返回=%d 返回上限=%d",
            len(snapshot),
            len(selected),
            self.max_results,
        )
        return selected

    def _load_from_file(self) -> None:
        songs = self._store.load()
        if not songs:
            return
        with self._lock:
            self._songs = songs
