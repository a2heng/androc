#!/usr/bin/env bash
# Discover and connect to the phone's wireless ADB endpoint, then print the serial.
#
# Why a script:
#   - Android Wireless debugging picks a random port each time it is re-enabled.
#   - On this device `ADB_MDNS=1` crashes the bundled adb server (fdsan); keep
#     ADB_MDNS=0 and discover the port ourselves (cached / mDNS / TCP scan).
#   - HTTP(S) proxy variables must not affect loopback / LAN ADB connections.
#
# Usage:
#   scripts/wifi-adb.sh              # print an online serial (discover if needed)
#   scripts/wifi-adb.sh --no-scan    # only cached/env endpoints + mDNS
#   scripts/wifi-adb.sh 192.168.1.15:41234
#
# Optional env:
#   ANDROC_ADB_SERIAL   preferred serial / ip:port
#   ANDROC_ADB_HOST     LAN IP to scan (default: wlan0 inet addr or 192.168.1.15)
set -euo pipefail

unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy NO_PROXY no_proxy
export ADB_MDNS=0
CACHE="$HOME/.cache/androc-wifi-adb"
SCAN=1
EXPLICIT=""
for arg in "$@"; do
  case "$arg" in
    --no-scan) SCAN=0 ;;
    --scan) SCAN=1 ;;
    -h|--help) sed -n '2,18p' "$0"; exit 0 ;;
    -*) echo "unknown option: $arg" >&2; exit 2 ;;
    *) EXPLICIT="$arg" ;;
  esac
done

command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }

online_device() {
  adb devices 2>/dev/null | awk 'NR>1 && $2=="device"{print $1; exit}'
}

port_open() {
  python3 - "$1" <<'PY' 2>/dev/null
import socket, sys
s = sys.argv[1]
host, _, port = s.rpartition(':')
if not host or not port.isdigit():
    sys.exit(1)
try:
    c = socket.create_connection((host.strip('[]'), int(port)), timeout=0.6)
    c.close()
except Exception:
    sys.exit(1)
PY
}

try_serial() {
  local s="$1"
  [ -n "$s" ] || return 1
  if adb devices 2>/dev/null | awk -v s="$s" 'NR>1 && $1==s && $2=="device"{found=1} END{exit !found}'; then
    return 0
  fi
  # 不先做 TCP 探测就直接 adb connect，被丢弃的端口会卡 4-5 秒。
  port_open "$s" || return 1
  timeout 3 adb connect "$s" >/dev/null 2>&1 || true
  sleep 0.3
  adb devices 2>/dev/null | awk -v s="$s" 'NR>1 && $1==s && $2=="device"{found=1} END{exit !found}'
}

# Fast path: something is already online.
existing="$(online_device || true)"
if [ -n "$existing" ]; then
  mkdir -p "$(dirname "$CACHE")"
  printf '%s\n' "$existing" > "$CACHE"
  echo "$existing"
  exit 0
fi

adb start-server >/dev/null 2>&1 || true

# Candidate order: explicit -> env -> cache -> common historical endpoints.
candidates=()
[ -n "$EXPLICIT" ] && candidates+=("$EXPLICIT")
[ -n "${ANDROC_ADB_SERIAL:-}" ] && candidates+=("$ANDROC_ADB_SERIAL")
if [ -f "$CACHE" ]; then
  while IFS= read -r line; do [ -n "$line" ] && candidates+=("$line"); done < "$CACHE"
fi
candidates+=("127.0.0.1:34673" "192.168.1.15:34673")

HOST="${ANDROC_ADB_HOST:-}"
if [ -z "$HOST" ]; then
  HOST="$(ifconfig wlan0 2>/dev/null | awk '/inet addr:/{sub(/^.*inet addr:/,""); sub(/ .*/,""); print; exit}')"
fi
HOST="${HOST:-192.168.1.15}"
candidates+=("$HOST:5555")

# 去重，避免缓存 + 默认值重复探测。
dedup=()
for c in "${candidates[@]}"; do
  [ -n "$c" ] || continue
  seen=0
  for d in "${dedup[@]}"; do [ "$d" = "$c" ] && seen=1 && break; done
  [ "$seen" = "0" ] && dedup+=("$c")
done
candidates=("${dedup[@]}")

for c in "${candidates[@]}"; do
  if try_serial "$c"; then
    mkdir -p "$(dirname "$CACHE")"
    printf '%s\n' "$c" > "$CACHE"
    echo "$c"
    exit 0
  fi
done

# mDNS discovery: ask _adb-tls-connect._tcp.local via multicast DNS (best effort).
discover_mdns() {
  python3 - "$HOST" <<'PY' 2>/dev/null || true
import socket, struct, random, time, select, sys
host_fallback = sys.argv[1]

def enc_name(name):
    out = b''
    for part in name.strip('.').split('.'):
        out += bytes([len(part)]) + part.encode()
    return out + b'\0'

def read_name(data, off):
    labels = []
    jumped = False
    end = off
    pending = 0
    while off < len(data):
        ln = data[off]
        if ln == 0:
            off += 1
            break
        if ln & 0xC0 == 0xC0:
            if off + 1 >= len(data):
                break
            ptr = ((ln & 0x3F) << 8) | data[off + 1]
            if not jumped:
                end = off + 2
                jumped = True
            off = ptr
            pending += 1
            if pending > 20:
                break
            continue
        off += 1
        labels.append(data[off:off + ln].decode('utf-8', 'replace'))
        off += ln
    return '.'.join(labels), (end if jumped else off)

def parse_packet(data):
    out = []
    if len(data) < 12:
        return out
    tid, flags, qd, an, ns, ar = struct.unpack_from('>HHHHHH', data, 0)
    off = 12
    for _ in range(qd):
        _, off = read_name(data, off)
        off += 4
    records = []
    for _ in range(an + ns + ar):
        name, off = read_name(data, off)
        if off + 10 > len(data):
            break
        typ, cls, ttl, rdlen = struct.unpack_from('>HHIH', data, off)
        off += 10
        rdata_off = off
        rdata = data[off:off + rdlen]
        off += rdlen
        records.append((name, typ, rdata_off, rdata, data))
    targets = {}
    a_map = {}
    srv = []
    for name, typ, rdata_off, rdata, full in records:
        if typ == 1 and len(rdata) == 4:
            a_map[name.rstrip('.')] = '.'.join(str(b) for b in rdata)
        elif typ == 33 and len(rdata) >= 6:
            port = struct.unpack_from('>H', rdata, 4)[0]
            target, _ = read_name(full, rdata_off + 6)
            srv.append((target.rstrip('.'), port))
    for target, port in srv:
        ip = a_map.get(target, host_fallback)
        out.append(f'{ip}:{port}')
    return out

sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
try:
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEPORT, 1)
except Exception:
    pass
try:
    sock.bind(('', 5353))
except Exception:
    sock.bind(('', 0))
try:
    mreq = socket.inet_aton('224.0.0.251') + socket.inet_aton('0.0.0.0')
    sock.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, mreq)
except Exception:
    pass
try:
    sock.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_TTL, 255)
except Exception:
    pass
tid = random.randint(0, 65535)
query = struct.pack('>HHHHHH', tid, 0, 1, 0, 0, 0)
query += enc_name('_adb-tls-connect._tcp.local') + struct.pack('>HH', 12, 1)
try:
    sock.sendto(query, ('224.0.0.251', 5353))
except Exception:
    sys.exit(0)
end = time.time() + 1.5
seen = set()
while time.time() < end:
    r, _, _ = select.select([sock], [], [], 0.25)
    if not r:
        continue
    try:
        data, _ = sock.recvfrom(9000)
    except Exception:
        continue
    for cand in parse_packet(data):
        if cand not in seen:
            seen.add(cand)
            print(cand)
PY
}

mdns_ports="$(discover_mdns || true)"
while IFS= read -r cand; do
  [ -n "$cand" ] || continue
  if try_serial "$cand"; then
    mkdir -p "$(dirname "$CACHE")"
    printf '%s\n' "$cand" > "$CACHE"
    echo "$cand"
    exit 0
  fi
done <<< "$mdns_ports"

if [ "$SCAN" = "1" ]; then
  echo "searching for wireless ADB port on 127.0.0.1 and $HOST (30000-65535)..." >&2
  scanned="$(python3 - "$HOST" <<'PY'
import asyncio, sys
hosts = ['127.0.0.1', sys.argv[1]]
found = []
sem = asyncio.Semaphore(1500)
async def check(host, port):
    async with sem:
        try:
            r, w = await asyncio.wait_for(asyncio.open_connection(host, port), timeout=0.12)
            found.append(f'{host}:{port}')
            w.close()
            try:
                await w.wait_closed()
            except Exception:
                pass
        except Exception:
            pass
async def main():
    await asyncio.gather(*(check(h, p) for h in hosts for p in range(30000, 65536)))
asyncio.run(main())
print('\n'.join(found))
PY
)"
  while IFS= read -r cand; do
    [ -n "$cand" ] || continue
    if try_serial "$cand"; then
      mkdir -p "$(dirname "$CACHE")"
      printf '%s\n' "$cand" > "$CACHE"
      echo "$cand"
      exit 0
    fi
  done <<< "$scanned"
fi

echo "no online wireless ADB device found (check Wireless debugging is enabled)" >&2
exit 1
