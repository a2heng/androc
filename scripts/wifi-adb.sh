#!/usr/bin/env bash
# Discover, verify and connect to the phone's wireless ADB endpoint (prints serial).
# Prefers 127.0.0.1:<port> so the connection does not depend on Wi-Fi power save.
# Usage: scripts/wifi-adb.sh [--no-scan] [--no-keep-awake] [ip:port]
set -euo pipefail

unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy NO_PROXY no_proxy
export ADB_MDNS=0
CACHE="$HOME/.cache/androc-wifi-adb"
SCAN=1
KEEP_AWAKE="${ANDROC_ADB_KEEP_AWAKE:-1}"
EXPLICIT=""
for arg in "$@"; do
  case "$arg" in
    --no-scan) SCAN=0 ;;
    --scan) SCAN=1 ;;
    --no-keep-awake) KEEP_AWAKE=0 ;;
    -h|--help) sed -n '2,5p' "$0"; exit 0 ;;
    -*) echo "unknown option: $arg" >&2; exit 2 ;;
    *) EXPLICIT="$arg" ;;
  esac
done

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }

adb_probe() {
  local s="$1" state out
  [ -n "$s" ] || return 1
  state="$(timeout 2 adb devices 2>/dev/null | awk -v s="$s" 'NR>1 && $1==s {print $2; exit}' || true)"
  [ "$state" = "device" ] || return 1
  out="$(timeout 2 adb -s "$s" shell 'echo __ANDROC_ADB_OK__' 2>/dev/null | tr -d '\r' || true)"
  [[ "$out" == *__ANDROC_ADB_OK__* ]]
}

port_open() {
  python3 - "$1" <<'PY' 2>/dev/null
import socket, sys
s = sys.argv[1]
host, _, port = s.rpartition(':')
if not host or not port.isdigit():
    sys.exit(1)
try:
    c = socket.create_connection((host.strip('[]'), int(port)), timeout=0.5)
    c.close()
except Exception:
    sys.exit(1)
PY
}

remember() {
  mkdir -p "$(dirname "$CACHE")"
  printf '%s\n' "$1" > "$CACHE"
}

keep_awake() {
  [ "$KEEP_AWAKE" = "1" ] || return 0
  timeout 3 adb -s "$1" shell 'settings put system screen_off_timeout 2147483647 >/dev/null 2>&1; svc power stayon true >/dev/null 2>&1; true' >/dev/null 2>&1 || true
}

try_serial() {
  local s="$1"
  [ -n "$s" ] || return 1
  if adb_probe "$s"; then
    keep_awake "$s"
    return 0
  fi
  port_open "$s" || return 1
  timeout 2 adb disconnect "$s" >/dev/null 2>&1 || true
  for _ in 1 2; do
    timeout 3 adb connect "$s" >/dev/null 2>&1 || true
    for _ in 1 2 3 4 5 6; do
      if adb_probe "$s"; then
        keep_awake "$s"
        return 0
      fi
      sleep 0.25
    done
  done
  return 1
}

HOST="${ANDROC_ADB_HOST:-}"
if [ -z "$HOST" ]; then
  HOST="$(ifconfig wlan0 2>/dev/null | awk '/inet addr:/{sub(/^.*inet addr:/,""); sub(/ .*/,""); print; exit}' || true)"
fi
HOST="${HOST:-192.168.1.15}"

# 1) Fast path: an existing serial that actually answers a shell ping.
for s in $(timeout 2 adb devices 2>/dev/null | awk 'NR>1 && $2=="device"{print $1}' || true); do
  if adb_probe "$s"; then
    keep_awake "$s"
    remember "$s"
    echo "$s"
    exit 0
  fi
done

# 2) Clean server (drops stale/offline transports and bad ADB_MDNS env from earlier runs).
if [ "${ANDROC_ADB_RESTART:-1}" = "1" ]; then
  timeout 3 adb kill-server >/dev/null 2>&1 || true
  sleep 0.3
fi
timeout 4 adb start-server >/dev/null 2>&1 || true

raw_candidates=()
[ -n "$EXPLICIT" ] && raw_candidates+=("$EXPLICIT")
[ -n "${ANDROC_ADB_SERIAL:-}" ] && raw_candidates+=("$ANDROC_ADB_SERIAL")
if [ -f "$CACHE" ]; then
  while IFS= read -r line; do [ -n "$line" ] && raw_candidates+=("$line"); done < "$CACHE"
fi
raw_candidates+=("127.0.0.1:34673" "192.168.1.15:34673" "$HOST:5555")

add_candidate() {
  local c="$1" host port
  [ -n "$c" ] || return 0
  host="${c%:*}"; port="${c##*:}"
  if [[ "$port" =~ ^[0-9]+$ ]] && [ "$host" != "127.0.0.1" ]; then
    for d in "${dedup[@]:-}"; do [ "$d" = "127.0.0.1:$port" ] && return 0; done
    dedup+=("127.0.0.1:$port")
  fi
  for d in "${dedup[@]:-}"; do [ "$d" = "$c" ] && return 0; done
  dedup+=("$c")
}
dedup=()

for c in "${raw_candidates[@]}"; do add_candidate "$c"; done

# 3) Try cached/historical endpoints (loopback preferred).
for c in "${dedup[@]}"; do
  if try_serial "$c"; then remember "$c"; echo "$c"; exit 0; fi
done

# 4) mDNS discovery on the LAN interface.
discover_mdns() {
  python3 - "$HOST" <<'PY' 2>/dev/null || true
import socket, struct, random, time, select, sys
host = sys.argv[1]

def enc_name(name):
    out = b''
    for part in name.strip('.').split('.'):
        out += bytes([len(part)]) + part.encode()
    return out + b'\0'

def read_name(data, off):
    labels, jumped, end, pending = [], False, off, 0
    while off < len(data):
        ln = data[off]
        if ln == 0:
            off += 1; break
        if ln & 0xC0 == 0xC0:
            if off + 1 >= len(data): break
            ptr = ((ln & 0x3F) << 8) | data[off + 1]
            if not jumped: end = off + 2; jumped = True
            off = ptr; pending += 1
            if pending > 20: break
            continue
        off += 1
        labels.append(data[off:off + ln].decode('utf-8', 'replace'))
        off += ln
    return '.'.join(labels), (end if jumped else off)

sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
try: sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEPORT, 1)
except Exception: pass
try: sock.bind(('', 5353))
except Exception: sock.bind(('', 0))
try: sock.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, socket.inet_aton('224.0.0.251') + socket.inet_aton(host))
except Exception: pass
try: sock.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_IF, socket.inet_aton(host))
except Exception: pass
try: sock.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_TTL, 255)
except Exception: pass

q = struct.pack('>HHHHHH', random.randint(0, 65535), 0, 1, 0, 0, 0)
q += enc_name('_adb-tls-connect._tcp.local') + struct.pack('>HH', 12, 1)
try: sock.sendto(q, ('224.0.0.251', 5353))
except Exception: sys.exit(0)

ports = []
seen = set()
def parse(data):
    if len(data) < 12: return
    tid, flags, qd, an, ns, ar = struct.unpack_from('>HHHHHH', data, 0)
    off = 12
    for _ in range(qd):
        _, off = read_name(data, off); off += 4
    srv = []
    for _ in range(an + ns + ar):
        name, off = read_name(data, off)
        if off + 10 > len(data): break
        typ, cls, ttl, rdlen = struct.unpack_from('>HHIH', data, off)
        off += 10
        if typ == 33 and rdlen >= 6:
            port = struct.unpack_from('>H', data, off + 4)[0]
            srv.append(port)
        off += rdlen
    for port in srv:
        if port not in seen:
            seen.add(port); ports.append(port)

end = time.time() + 2.0
while time.time() < end:
    r, _, _ = select.select([sock], [], [], 0.25)
    if not r: continue
    try: data, _ = sock.recvfrom(9000)
    except Exception: continue
    parse(data)
for port in ports:
    print(f'127.0.0.1:{port}')
    print(f'{host}:{port}')
PY
}
mdns_serials="$(discover_mdns || true)"
while IFS= read -r cand; do
  [ -n "$cand" ] || continue
  if try_serial "$cand"; then remember "$cand"; echo "$cand"; exit 0; fi
done <<< "$mdns_serials"

# 5) TCP scan fallback: loopback first, then LAN address.
if [ "$SCAN" = "1" ]; then
  scan_host() {
    echo "searching wireless ADB port on $1 (30000-65535)..." >&2
    python3 - "$1" <<'PY'
import asyncio, sys
host = sys.argv[1]
found = []
sem = asyncio.Semaphore(1500)
async def check(p):
    async with sem:
        try:
            r, w = await asyncio.wait_for(asyncio.open_connection(host, p), timeout=0.12)
            found.append(p)
            w.close()
            try: await w.wait_closed()
            except Exception: pass
        except Exception: pass
async def main():
    await asyncio.gather(*(check(p) for p in range(30000, 65536)))
asyncio.run(main())
for p in sorted(found):
    print(f'{host}:{p}')
PY
  }
  for h in 127.0.0.1 "$HOST"; do
    scanned="$(scan_host "$h" || true)"
    while IFS= read -r cand; do
      [ -n "$cand" ] || continue
      add_candidate "$cand"
      # For loopback scan result, try it directly; LAN result expands to loopback first.
      if [ "${cand%%:*}" = "127.0.0.1" ]; then
        list=("$cand")
      else
        list=("127.0.0.1:${cand##*:}" "$cand")
      fi
      for c in "${list[@]}"; do
        if try_serial "$c"; then remember "$c"; echo "$c"; exit 0; fi
      done
    done <<< "$scanned"
  done
fi

echo "no online wireless ADB device found (check Wireless debugging is enabled)" >&2
exit 1
