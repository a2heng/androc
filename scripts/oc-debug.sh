#!/usr/bin/env bash
# 通过 adb forward 访问 App 内的只读调试接口（127.0.0.1:42010）。
#
# 用法：
#   scripts/oc-debug.sh [serial] state
#   scripts/oc-debug.sh [serial] view
#   scripts/oc-debug.sh [serial] screenshot [输出文件]
#   scripts/oc-debug.sh [serial] sessions
#   scripts/oc-debug.sh [serial] messages <session-id>
#   scripts/oc-debug.sh [serial] conversations
#   scripts/oc-debug.sh [serial] git <目录> <git 参数...>
#   scripts/oc-debug.sh [serial] shell <命令...>
#
# 例：
#   scripts/oc-debug.sh 192.168.0.101:43203 git \
#     /data/data/com.a2heng.androc/files/home/workspace log --oneline -5
set -euo pipefail

if [ -f /opt/androc/env.sh ]; then
  export ADB_MDNS="${ADB_MDNS:-0}"
fi

PORT=42010
case "${1:-}" in
  ""|state|health|view|screenshot|sessions|messages|conversations|git|shell)
    SERIAL=""
    ACTION="${1:-state}"
    if [ $# -gt 0 ]; then shift; fi
    ;;
  *)
    SERIAL="$1"
    ACTION="${2:-state}"
    if [ $# -gt 1 ]; then shift 2; else shift 1; fi
    ;;
esac
if [ -z "$SERIAL" ]; then
  if [ -x "$(dirname "$0")/wifi-adb.sh" ]; then
    SERIAL="$("$(dirname "$0")/wifi-adb.sh" 2>/dev/null || true)"
  fi
fi
[ -n "$SERIAL" ] || { echo "没有在线设备；运行 scripts/wifi-adb.sh" >&2; exit 1; }

adb -s "$SERIAL" forward "tcp:$PORT" "tcp:$PORT" >/dev/null
BASE="http://127.0.0.1:$PORT"

case "$ACTION" in
  state)
    curl -s "$BASE/state"
    ;;
  git)
    DIR="$1"; shift
    curl -s -G "$BASE/git" --data-urlencode "dir=$DIR" --data-urlencode "args=$*"
    ;;
  shell)
    curl -s -G "$BASE/shell" --data-urlencode "cmd=$*"
    ;;
  view)
    curl -s "$BASE/view?pretty=1"
    ;;
  screenshot)
    OUT="${1:-$HOME/.cache/androc-shot.png}"
    mkdir -p "$(dirname "$OUT")"
    curl -s -o "$OUT" "$BASE/screenshot"
    echo "$OUT"
    ;;
  sessions)
    curl -s "$BASE/sessions"
    ;;
  messages)
    curl -s "$BASE/sessions/$1/messages"
    ;;
  conversations)
    curl -s "$BASE/conversations"
    ;;
  health)
    curl -s "$BASE/health"
    ;;
  *)
    echo "usage: $0 [serial] <state|health|view|screenshot [out]|sessions|messages <id>|conversations|git <dir> <git args...>|shell <cmd...>>" >&2
    exit 2
    ;;
esac
echo
