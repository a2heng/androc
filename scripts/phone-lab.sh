#!/usr/bin/env bash
# 手机端真机调试台（debug 构建专用）。
#
# 统一走 App 内的 DebugApi（127.0.0.1:42010，仅 debug 构建监听）：
#   - 自动释放 42010 端口（其它 androc debug 包会抢同一个端口）
#   - 自动 adb forward + 等待 /health
#   - 执行命令时客户端和服务端都加超时，避免子进程管道卡死
#   - inventory：一次性列出环境、PATH、工具链、缺失项
#
# 用法：
#   scripts/phone-lab.sh doctor
#   scripts/phone-lab.sh inventory [oc|apk|ui]
#   scripts/phone-lab.sh shell <oc|apk|ui> '<命令>'
#   scripts/phone-lab.sh view [oc|apk|ui]           # 当前界面 View 树
#   scripts/phone-lab.sh shot [oc|apk|ui] [文件]     # 应用自身 View 的 PNG（非系统截屏）
#   scripts/phone-lab.sh sessions [oc|apk|ui]
#   scripts/phone-lab.sh logs [oc|apk|ui]
#   scripts/phone-lab.sh push <oc|apk|ui> <本地文件> <home 下相对路径>
#   scripts/phone-lab.sh pull <oc|apk|ui> <home 下相对路径> <本地文件>
#   scripts/phone-lab.sh install <ui|oc|apk>
#
# 环境变量：
#   ANDROC_SERIAL     设备序列号（默认取第一个在线设备）
#   PHONE_LAB_TIMEOUT 单条命令超时秒数（默认 60）
set -euo pipefail

if [ -f /opt/androc/env.sh ]; then
  export ADB_MDNS="${ADB_MDNS:-0}"
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PORT=42010
PKG_UI=com.a2heng.androc.ui.debug
PKG_OC=com.a2heng.androc.debug
PKG_APK=com.a2heng.androc.apk.debug
ACTIVITY=com.a2heng.androc.MobileFrontendActivity
SERIAL="${ANDROC_SERIAL:-}"
TIMEOUT="${PHONE_LAB_TIMEOUT:-60}"

adb_() { adb ${SERIAL:+-s "$SERIAL"} "$@"; }
die() { echo "error: $*" >&2; exit 1; }

pkg_for() {
  case "${1:-oc}" in
    ui) echo "$PKG_UI" ;;
    oc) echo "$PKG_OC" ;;
    apk) echo "$PKG_APK" ;;
    com.*) echo "$1" ;;
    *) die "未知发行版：$1（可用 ui / oc / apk）" ;;
  esac
}

pick_serial() {
  [ -n "$SERIAL" ] && return 0
  if [ -x "$ROOT/scripts/wifi-adb.sh" ]; then
    SERIAL="$("$ROOT/scripts/wifi-adb.sh" --no-scan 2>/dev/null || true)"
  fi
  [ -n "$SERIAL" ] || SERIAL="$(adb devices | awk 'NR>1 && $2=="device"{print $1; exit}')"
  [ -n "$SERIAL" ] || die "没有在线设备；运行 scripts/wifi-adb.sh 或插 USB"
}

forward_port() { adb_ forward "tcp:$PORT" "tcp:$PORT" >/dev/null; }

health() { curl -s --max-time 2 "http://127.0.0.1:$PORT/health" 2>/dev/null || true; }

wait_health() {
  local i
  for i in $(seq 1 40); do
    if health | grep -q '"ok":true'; then return 0; fi
    sleep 0.5
  done
  return 1
}

# 42010 是单进程端口：只保留目标包，避免 ui.debug/oc.debug/apk.debug 互相抢。
ensure_ready() {
  local pkg="$1" p
  for p in "$PKG_UI" "$PKG_OC" "$PKG_APK"; do
    [ "$p" = "$pkg" ] && continue
    adb_ shell am force-stop "$p" >/dev/null 2>&1 || true
  done
  if ! health | grep -q '"ok":true'; then
    adb_ shell am force-stop "$pkg" >/dev/null 2>&1 || true
    adb_ shell am start -n "$pkg/$ACTIVITY" >/dev/null 2>&1 || die "启动失败：$pkg"
    forward_port
    wait_health || die "DebugApi 未就绪（$pkg 可能没装、不是 debug、或端口被占）"
  else
    forward_port
  fi
}

json_output() {
  python3 -c 'import sys, json
raw = sys.stdin.read()
try:
    d = json.loads(raw)
    print(d.get("output", raw))
except Exception:
    print(raw)'
}

run_shell() {
  local pkg="$1" cmd="$2" seconds="${3:-$TIMEOUT}"
  local wrapped
  # 服务端再包一层 timeout：命令里的管道/后台进程不会把子进程永久挂住。
  wrapped="timeout $seconds /bin/sh -c $(printf '%q' "$cmd")"
  curl -s --max-time $((seconds + 15)) -G "http://127.0.0.1:$PORT/shell" \
    --data-urlencode "cmd=$wrapped" \
    --data-urlencode "timeout=$((seconds * 1000))" |
    json_output
}

TOOLS_SCRIPT="$(cat <<'EOS'
probe() {
  n="$1"; shift
  out=$(timeout 6 "$@" 2>&1); rc=$?
  first=$(printf '%s' "$out" | sed -n '1p' | tr -d '\r' | cut -c1-90)
  echo "$n|$rc|$first"
}
probe bash bash --version
probe git git --version
probe python3 python3 --version
probe pip pip --version
probe node node --version
probe npm npm --version
probe curl curl --version
probe wget wget --version
probe rg rg --version
probe fd fd --version
probe jq jq --version
probe yq yq --version
probe fzf fzf --version
probe bat bat --version
probe shellcheck shellcheck --version
probe zip zip -v
probe unzip unzip -v
probe tar tar --version
probe rsync rsync --version
probe make make --version
probe gcc gcc --version
probe g++ g++ --version
probe cmake cmake --version
probe ninja ninja --version
probe openssl openssl version
probe git-lfs git-lfs version
probe ssh ssh -V
probe top top -b -n 1
probe ps ps
probe free free -m
probe df df -h /
probe uptime uptime
probe vmstat vmstat
probe iostat iostat
probe lsof lsof -p $$
probe netstat netstat -tun
probe ss ss -ltn
probe ifconfig ifconfig
probe ip ip addr
probe ping ping -c 1 127.0.0.1
probe dmesg dmesg
probe mount mount
probe lsblk lsblk
probe blkid blkid
probe sysctl sysctl kernel.hostname
probe pgrep pgrep -x init
probe pkill pkill -0 -x init
probe strace strace -V
probe gdb gdb --version
probe tcpdump tcpdump --version
probe nproc nproc
probe lscpu lscpu
probe who who
probe w w
probe last last
EOS
)"

INVENTORY_SCRIPT="$(cat <<'EOS'
echo "## identity"
id
echo "HOME=$HOME"
echo "PATH=$PATH"
echo "SHELL=$SHELL"
echo "## system"
cat /etc/os-release 2>/dev/null | sed -n '1,4p'
uname -a
echo "## disk"
df -h / "$HOME" 2>/dev/null
echo "## tools"
for c in bash sh busybox git python3 pip pip3 node npm npx bun deno curl wget rg fd jq yq unzip zip tar xz zstd ssh scp sftp rsync make gcc g++ clang clang++ cc cmake ninja pkg-config java javac jar gradle adb aapt aapt2 apksigner zipalign openssl perl ruby go rustc cargo; do
  p=$(command -v "$c" 2>/dev/null || true)
  if [ -z "$p" ]; then
    echo "$c=MISSING"
  else
    if [ "$c" = ssh ]; then
      v=$(timeout 3 ssh -V 2>&1 | sed -n '1p' || true)
    else
      v=$(timeout 3 "$c" --version 2>&1 | sed -n '1p' || true)
    fi
    echo "$c=$p | $v"
  fi
done
echo "## /opt"
ls -la /opt 2>/dev/null
echo "## /opt/androc"
ls -la /opt/androc /opt/androc/bin /opt/androc/lib 2>/dev/null
echo "## env.sh"
cat /opt/androc/env.sh 2>/dev/null
echo "## /usr/local"
ls -la /usr/local/bin /usr/local/sbin 2>/dev/null
echo "## /usr/bin count"
ls /usr/bin 2>/dev/null | wc -l
echo "## /sdcard"
ls -ld /sdcard /storage/emulated/0 2>/dev/null
echo "## mounts"
cat /proc/mounts 2>/dev/null | grep -E " /(home|sdcard|system|opt|data) " | sed -n '1,20p'
echo "## done"
EOS
)"

cmd_doctor() {
  pick_serial
  echo "serial: $SERIAL"
  echo -n "state: "; adb_ get-state 2>/dev/null || true
  echo "packages:"
  adb_ shell pm list packages 2>/dev/null | grep 'com.a2heng.androc' | sed 's/^/  /' || true
  echo -n "overlay(op): "
  adb_ shell appops get "$PKG_OC" SYSTEM_ALERT_WINDOW 2>/dev/null | sed -n '1p' || true
  echo -n "debug api: "; health; echo
  echo "online: $(adb devices | awk 'NR>1 && $2=="device"{print $1}' | tr '\n' ' ')"
}

cmd_inventory() {
  pick_serial
  local which="${1:-oc}" pkg
  pkg="$(pkg_for "$which")"
  ensure_ready "$pkg"
  run_shell "$pkg" "$INVENTORY_SCRIPT" "${2:-120}"
}

cmd_tools() {
  pick_serial
  local which="${1:-apk}" pkg
  pkg="$(pkg_for "$which")"
  ensure_ready "$pkg"
  echo "name|rc|first-line"
  run_shell "$pkg" "$TOOLS_SCRIPT" "${2:-300}"
}

cmd_view() {
  pick_serial
  local which="${1:-apk}" pkg
  pkg="$(pkg_for "$which")"
  ensure_ready "$pkg"
  curl -s --max-time 10 "http://127.0.0.1:$PORT/view?pretty=1"
  echo
}

cmd_shot() {
  pick_serial
  local which="${1:-apk}" pkg out="${2:-$HOME/.cache/androc-shot.png}"
  pkg="$(pkg_for "$which")"
  ensure_ready "$pkg"
  mkdir -p "$(dirname "$out")"
  curl -s --max-time 15 -o "$out" "http://127.0.0.1:$PORT/screenshot"
  echo "$out ($(wc -c < "$out") bytes)"
}

cmd_sessions() {
  pick_serial
  local which="${1:-apk}" pkg
  pkg="$(pkg_for "$which")"
  ensure_ready "$pkg"
  curl -s --max-time 30 "http://127.0.0.1:$PORT/sessions"
  echo
}

cmd_logs() {
  pick_serial
  local which="${1:-oc}" pkg
  pkg="$(pkg_for "$which")"
  adb_ logcat -d -t 800 2>/dev/null | grep -iE "$pkg|androc|AndroidRuntime|OpenCode" | tail -60
}

cmd_push() {
  pick_serial
  [ $# -ge 3 ] || die "用法：push <ui|oc|apk> <本地文件> <home 下相对路径>"
  local pkg; pkg="$(pkg_for "$1")"
  local src="$2" rel="${3#/}"
  [ -f "$src" ] || die "本地文件不存在：$src"
  adb_ shell "run-as $pkg sh -c 'mkdir -p \"\$(dirname files/home/$rel)\"'"
  adb_ shell "run-as $pkg sh -c 'cat > files/home/$rel'" < "$src"
  echo "pushed -> files/home/$rel ($(wc -c < "$src") bytes)"
}

cmd_pull() {
  pick_serial
  [ $# -ge 3 ] || die "用法：pull <ui|oc|apk> <home 下相对路径> <本地文件>"
  local pkg; pkg="$(pkg_for "$1")"
  local rel="${2#/}" dst="$3"
  adb_ shell "run-as $pkg cat files/home/$rel" > "$dst"
  echo "pulled -> $dst ($(wc -c < "$dst") bytes)"
}

cmd_install() {
  pick_serial
  local which="${1:-oc}"
  local env_home="${ANDROID_HOME:-$HOME/Android/Sdk}"
  ( cd "$ROOT" && ANDROID_HOME="$env_home" ANDROID_SDK_ROOT="$env_home" \
      ./gradlew ":app:assemble$(echo "${which:0:1}" | tr '[:lower:]' '[:upper:]')${which:1}Debug" --console=plain >/dev/null )
  local apk
  apk="$(ls -t "$ROOT"/app/build/outputs/apk/"$which"/debug/*.apk | head -1)"
  adb_ install -r "$apk" 2>&1 | tail -1
}

main() {
  local action="${1:-doctor}"; shift || true
  case "$action" in
    doctor) cmd_doctor ;;
    inventory) cmd_inventory "$@" ;;
    shell)
      pick_serial
      local which="${1:-oc}"; shift || true
      [ $# -ge 1 ] || die "用法：shell <ui|oc|apk> '<命令>'"
      local pkg; pkg="$(pkg_for "$which")"
      ensure_ready "$pkg"
      run_shell "$pkg" "$*"
      ;;
    view) cmd_view "$@" ;;
    shot|screenshot) cmd_shot "$@" ;;
    sessions) cmd_sessions "$@" ;;
    logs) cmd_logs "$@" ;;
    tools) cmd_tools "$@" ;;
    push) cmd_push "$@" ;;
    pull) cmd_pull "$@" ;;
    install) cmd_install "$@" ;;
    *) die "未知动作：$action（doctor / inventory / tools / shell / view / shot / sessions / logs / push / pull / install）" ;;
  esac
}

main "$@"
