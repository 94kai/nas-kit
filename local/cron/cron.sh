#!/bin/sh
# nas-kit 的定时任务工具：管当前用户的 crontab，cron.d/ 里一个文件一条任务。
#
#   cron.sh                            列出任务，标出是否已安装
#   cron.sh add <名> <时间> <命令...>      新建 cron.d/<名> 并安装
#   cron.sh rm <名>                    删除 cron.d/<名> 并安装
#   cron.sh sync [--force]             把 cron.d/ 装进 crontab；crontab 里有别的来源的条目时要加 --force
#   cron.sh log                        看最近的执行日志
#
# cron.d/ 是唯一事实来源，sync 会用它整个覆盖 crontab，所以别用 crontab -e 改。
# 时间写法同 crontab（分 时 日 月 周），时区跟 NAS；任务输出统一追加到 .local/log/cron.log。
set -eu

HERE=$(cd "$(dirname "$0")" && pwd)
D=$HERE/cron.d
LOG=$HERE/.local/log/cron.log

die() { printf '错误：%s\n' "$*" >&2; exit 1; }
installed() { crontab -l 2>/dev/null || true; }
job_line() { grep -v '^#' "$1" | grep -v '^$' | head -n 1; }

render() {
  cat <<EOF
# nas-kit/local/cron/cron.d —— 由 cron.sh sync 生成，别手改；改任务请改 cron.d/ 再 sync
SHELL=/bin/sh
PATH=/usr/local/bin:/usr/bin:/bin
LANG=C.UTF-8
MAILTO=""
EOF
  for f in "$D"/*; do
    [ -f "$f" ] || continue
    printf '\n# ---- %s ----\n' "$(basename "$f")"
    cat "$f"
  done
}

# crontab 里有 cron.d/ 之外的条目就停下，除非带 --force：sync 是整个覆盖，别误删别的来源的任务。
guard() {
  [ "${1:-}" = --force ] && return 0
  now=$(installed); want=$(render)
  [ "$now" = "$want" ] && return 0
  stray=$(mktemp) || die "mktemp 失败"
  printf '%s\n' "$want" | grep -v '^#' | grep -v '^$' > "$stray"
  if printf '%s\n' "$now" | grep -v '^#' | grep -v '^$' | grep -vxF -f "$stray" | grep .; then
    \rm -f "$stray"
    die "crontab 里有 cron.d/ 之外的条目（见上），sync 会清掉它们；确认无误就先执行 cron.sh sync --force"
  fi
  \rm -f "$stray"
}

sync() {
  guard "${1:-}"
  mkdir -p "$D" "$(dirname "$LOG")"
  printf '%s\n' "$(render)" | crontab -
  echo "已安装到 crontab（$(id -un)@$(hostname)）：$(ls "$D" | wc -l | tr -d ' ') 条任务"
}

list() {
  now=$(installed); n=0
  for f in "$D"/*; do
    [ -f "$f" ] || continue
    n=$((n + 1)); line=$(job_line "$f")
    if printf '%s\n' "$now" | grep -qxF -- "$line"; then state=已安装; else state=未安装; fi
    printf '%s  %s\n    %s\n' "$state" "$(basename "$f")" "$line"
  done
  [ "$n" -gt 0 ] || echo "cron.d/ 里还没有任务"
  if [ "$n" -gt 0 ] || [ -n "$now" ]; then
    [ "$now" = "$(render)" ] || echo "提示：crontab 与 cron.d/ 不一致，执行 cron.sh sync 对齐"
  fi
}

add() {
  [ $# -ge 3 ] || die "用法：cron.sh add <名> <时间> <命令...>"
  name=$1; schedule=$2; shift 2; cmd=$*
  case $name in ''|*[!A-Za-z0-9._-]*) die "任务名只能用字母、数字和 . _ -";; esac
  set -f; set -- $schedule; set +f   # 先关 glob，否则 * 会按当前目录展开
  [ $# -eq 5 ] || die "时间要写成 5 段：分 时 日 月 周，例如 0 20 * * 1"
  [ ! -e "$D/$name" ] || die "已有同名任务 $name，先 cron.sh rm $name"
  guard
  mkdir -p "$D"
  printf '%s %s >> "%s" 2>&1\n' "$schedule" "$cmd" "$LOG" > "$D/$name"
  sync
}

remove() {
  [ $# -eq 1 ] && [ -f "$D/$1" ] || die "用法：cron.sh rm <名>；已有任务见 cron.sh list"
  guard
  \rm -f -- "$D/$1"
  sync
}

log() {
  if [ -f "$LOG" ]; then tail -n 40 "$LOG"; else echo "还没有日志：$LOG"; fi
}

case ${1:-list} in
  list|ls) list ;;
  add) shift; add "$@" ;;
  rm|del) shift; remove "$@" ;;
  sync) shift; sync "$@" ;;
  log) log ;;
  help|-h|--help) sed -n '2,/^set -eu/p' "$0" | sed '$d; s/^# \{0,1\}//' ;;
  *) die "不认识的命令：$1。可用：list / add / rm / sync / log" ;;
esac
