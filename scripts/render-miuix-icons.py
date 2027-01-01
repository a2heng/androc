#!/usr/bin/env python3
"""Render Miuix Symbol icons as an H5 (SVG) contact sheet.

Why this exists:
  - Icon names in Compose are easy to confuse; inspect them visually before using.
  - It decodes the vector outlines straight from the bundled Miuix AAR, so the
    SVG paths are exact and stay crisp at any zoom (no screenshots, no PIL).

Usage:
  python3 scripts/render-miuix-icons.py
  python3 scripts/render-miuix-icons.py --icons UploadCloud,Download,ArrowUp,Refresh
  python3 scripts/render-miuix-icons.py --filter Sort --out ~/.cache/miuix-icons.html
  python3 scripts/render-miuix-icons.py --list

The output is a single self-contained HTML file using inline SVG, suitable for
opening in any browser or WebView. Default output: ~/.cache/miuix-icons.html.
"""
from __future__ import annotations

import argparse
import html
import os
import struct
import sys
import zipfile
from pathlib import Path

BASE91_ALPHABET = (
    "!#%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[]^_`"
    "abcdefghijklmnopqrstuvwxyz{|}~"
)
BASE91_INDEX = {ch: i for i, ch in enumerate(BASE91_ALPHABET)}
EM = 1330.0
ASCENT = 1040.0
VIEWBOX = 1330.0
CX = VIEWBOX / 2.0
CY = VIEWBOX / 2.0


def decode_base91(text: str) -> bytes:
    out = bytearray()
    v = -1
    b = 0
    n = 0
    for ch in text:
        d = BASE91_INDEX.get(ch, -1)
        if d < 0:
            continue
        if v < 0:
            v = d
        else:
            v += d * 91
            b |= v << n
            n += 13 if (v & 8191) > 88 else 14
            while n > 7:
                out.append(b & 0xFF)
                b >>= 8
                n -= 8
            v = -1
    if v != -1:
        out.append((b | (v << n)) & 0xFF)
    return bytes(out)


def read_uvarint(data: bytes, pos: int) -> tuple[int, int]:
    result = 0
    shift = 0
    while True:
        b = data[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if not (b & 0x80):
            return result, pos
        shift += 7


def read_svarint(data: bytes, pos: int) -> tuple[int, int]:
    u, pos = read_uvarint(data, pos)
    return (u >> 1) ^ -(u & 1), pos


def decode_outline(encoded: str):
    data = decode_base91(encoded)
    pos = 0
    contour_count, pos = read_uvarint(data, pos)
    point_count, pos = read_uvarint(data, pos)
    contour_ends = []
    end = -1
    for _ in range(contour_count):
        d, pos = read_uvarint(data, pos)
        end += d
        contour_ends.append(end)
    bits_len = (point_count + 7) >> 3
    on_curve_bits = data[pos:pos + bits_len]
    pos += bits_len
    coords = [[0] * 6 for _ in range(point_count)]
    x = 0
    y = 0
    for i in range(point_count):
        dx, pos = read_svarint(data, pos)
        dy, pos = read_svarint(data, pos)
        x += dx
        y += dy
        coords[i][0] = x
        coords[i][1] = y
    for i in range(point_count):
        coords[i][2], pos = read_svarint(data, pos)
        coords[i][3], pos = read_svarint(data, pos)
    for i in range(point_count):
        coords[i][4], pos = read_svarint(data, pos)
        coords[i][5], pos = read_svarint(data, pos)
    if pos != len(data) and pos + 1 != len(data):
        raise ValueError(f"outline data trailing bytes: pos={pos} len={len(data)}")
    if point_count <= 0 or point_count > 20000 or contour_count <= 0:
        raise ValueError(f"bad outline counts: contours={contour_count} points={point_count}")
    if contour_ends and contour_ends[-1] != point_count - 1:
        raise ValueError(f"contour end mismatch: {contour_ends[-1]} != {point_count - 1}")
    if any(e < 0 or e >= point_count for e in contour_ends):
        raise ValueError("contour end out of range")

    def on_curve(i: int) -> bool:
        return bool(on_curve_bits[i >> 3] & (1 << (i & 7)))

    return contour_ends, coords, point_count, on_curve


def fmt(v: float) -> str:
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def outline_to_svg_path(contour_ends, coords, point_count, on_curve) -> str:
    if point_count == 0 or not contour_ends:
        return ""

    def pt(i: int) -> tuple[float, float]:
        # Default weight: coords[6i] + 0 * delta == coords[6i]; y is baseline
        # coordinates, so flip via ascent just like SymbolOutline.writeToPath().
        return float(coords[i][0]), ASCENT - float(coords[i][1])

    parts: list[str] = []
    start = 0
    for contour_end in contour_ends:
        count = contour_end - start + 1
        if count >= 2:
            first_on = on_curve(start)
            last_on = on_curve(contour_end)
            if first_on:
                sx, sy = pt(start)
                loop_start = start + 1
                loop_end = contour_end
            elif last_on:
                sx, sy = pt(contour_end)
                loop_start = start
                loop_end = contour_end - 1
            else:
                fx, fy = pt(start)
                lx, ly = pt(contour_end)
                sx, sy = (fx + lx) * 0.5, (fy + ly) * 0.5
                loop_start = start
                loop_end = contour_end
            parts.append(f"M{fmt(sx)} {fmt(sy)}")
            pending_ctrl = False
            cx = cy = 0.0
            for i in range(loop_start, loop_end + 1):
                px, py = pt(i)
                if on_curve(i):
                    if pending_ctrl:
                        parts.append(f"Q{fmt(cx)} {fmt(cy)} {fmt(px)} {fmt(py)}")
                        pending_ctrl = False
                    else:
                        parts.append(f"L{fmt(px)} {fmt(py)}")
                else:
                    if pending_ctrl:
                        mx, my = (cx + px) * 0.5, (cy + py) * 0.5
                        parts.append(f"Q{fmt(cx)} {fmt(cy)} {fmt(mx)} {fmt(my)}")
                    cx, cy = px, py
                    pending_ctrl = True
            if pending_ctrl:
                parts.append(f"Q{fmt(cx)} {fmt(cy)} {fmt(sx)} {fmt(sy)}")
            parts.append("Z")
        start = contour_end + 1
    return "".join(parts)


def class_utf8_constants(raw: bytes) -> list[str]:
    if raw[:4] != b"\xca\xfe\xba\xbe":
        return []
    count = struct.unpack_from(">H", raw, 8)[0]
    pos = 10
    out: list[str] = []
    i = 1
    while i < count:
        tag = raw[pos]
        pos += 1
        if tag == 1:
            length = struct.unpack_from(">H", raw, pos)[0]
            pos += 2
            out.append(raw[pos:pos + length].decode("utf-8", "replace"))
            pos += length
        elif tag in (3, 4):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag == 15:
            pos += 3
        else:
            break
        i += 1
    return out


def find_miuix_icons_aar() -> Path:
    candidates: list[Path] = []
    for base in (
        Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")),
        Path.home() / ".gradle",
    ):
        cache = base / "caches" / "modules-2" / "files-2.1" / "top.yukonga.miuix.kmp"
        if cache.is_dir():
            candidates.extend(cache.rglob("miuix-icons-symbol.aar"))
    if not candidates:
        raise SystemExit(
            "miuix-icons-symbol.aar not found in ~/.gradle cache; run a Gradle build first "
            "or pass --aar <path>"
        )
    return max(candidates, key=lambda p: p.stat().st_mtime)


def load_icons(aar: Path):
    icons: dict[str, str] = {}
    with zipfile.ZipFile(aar) as zf:
        with zf.open("classes.jar") as jar_file:
            import io
            with zipfile.ZipFile(io.BytesIO(jar_file.read())) as jar:
                for name in jar.namelist():
                    if not name.startswith("top/yukonga/miuix/kmp/icon/symbol/"):
                        continue
                    if not name.endswith("Kt.class") or name.endswith("AbstractKt.class"):
                        continue
                    raw = jar.read(name)
                    strings = class_utf8_constants(raw)
                    stem = Path(name).stem
                    icon_name = stem[:-2] if stem.endswith("Kt") else stem
                    d = None
                    last_err = None
                    # Class constant pools contain method descriptors that also look
                    # like base91 text; validate each candidate as an outline.
                    candidates = [
                        s for s in strings
                        if len(s) > 40 and all(ch in BASE91_INDEX for ch in s)
                    ]
                    candidates.sort(key=len, reverse=True)
                    for encoded in candidates:
                        try:
                            contours, coords, pc, oc = decode_outline(encoded)
                            d = outline_to_svg_path(contours, coords, pc, oc)
                            if d:
                                break
                        except Exception as exc:  # noqa: BLE001 - try next candidate
                            last_err = exc
                            d = None
                    if not d:
                        print(f"warn: {icon_name}: {last_err}", file=sys.stderr)
                        continue
                    icons[icon_name] = d
    return icons


def render_html(icons: dict[str, str], title: str) -> str:
    cells = []
    for name in sorted(icons, key=str.lower):
        path = icons[name]
        cells.append(
            f'<figure class="cell" data-name="{html.escape(name.lower())}">'
            f'<div class="glyph"><svg viewBox="0 0 {fmt(VIEWBOX)} {fmt(VIEWBOX)}" '
            f'role="img" aria-label="{html.escape(name)}">'
            f'<path d="{path}" fill="currentColor" fill-rule="nonzero"/></svg></div>'
            f"<figcaption>{html.escape(name)}</figcaption></figure>"
        )
    return f"""<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<style>
  :root {{ color-scheme: light dark; --bg:#f6f7f9; --fg:#15161a; --card:#fff; --line:#d9dce3; --muted:#67707d; }}
  @media (prefers-color-scheme: dark) {{
    :root {{ --bg:#101114; --fg:#eef0f4; --card:#1b1d22; --line:#2d313a; --muted:#98a1ad; }}
  }}
  * {{ box-sizing: border-box; }}
  body {{ margin:0; background:var(--bg); color:var(--fg); font:14px/1.4 system-ui,-apple-system,"Noto Sans SC",sans-serif; }}
  header {{ position:sticky; top:0; z-index:2; background:color-mix(in srgb,var(--bg) 88%,transparent); backdrop-filter:blur(10px); border-bottom:1px solid var(--line); padding:12px 16px; }}
  header h1 {{ margin:0 0 8px; font-size:16px; }}
  #q {{ width:100%; max-width:420px; padding:8px 10px; border:1px solid var(--line); border-radius:10px; background:var(--card); color:var(--fg); font:inherit; }}
  .meta {{ color:var(--muted); font-size:12px; margin-left:8px; }}
  main {{ display:grid; grid-template-columns:repeat(auto-fill,minmax(104px,1fr)); gap:10px; padding:14px; }}
  .cell {{ margin:0; background:var(--card); border:1px solid var(--line); border-radius:14px; padding:10px 8px 8px; text-align:center; }}
  .glyph {{ width:56px; height:56px; margin:0 auto 6px; color:var(--fg); }}
  .glyph svg {{ width:100%; height:100%; display:block; shape-rendering:geometricPrecision; }}
  figcaption {{ font-size:11px; color:var(--muted); overflow-wrap:anywhere; }}
  .cell[hidden] {{ display:none; }}
</style>
</head>
<body>
<header>
  <h1>{html.escape(title)} <span class="meta">{len(icons)} icons · SVG vector</span></h1>
  <input id="q" placeholder="Filter icon name…" autocomplete="off">
</header>
<main id="grid">
{''.join(cells)}
</main>
<script>
  const input = document.getElementById('q');
  const cells = [...document.querySelectorAll('.cell')];
  input.addEventListener('input', () => {{
    const q = input.value.trim().toLowerCase();
    cells.forEach(c => {{ c.hidden = q && !c.dataset.name.includes(q); }});
  }});
</script>
</body>
</html>
"""


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--icons", help="comma-separated icon names (case-insensitive)")
    parser.add_argument("--filter", help="substring filter for icon names")
    parser.add_argument("--out", default=str(Path.home() / ".cache" / "miuix-icons.html"))
    parser.add_argument("--aar", help="path to miuix-icons-symbol.aar")
    parser.add_argument("--list", action="store_true", help="list available icon names")
    args = parser.parse_args()

    aar = Path(args.aar) if args.aar else find_miuix_icons_aar()
    icons = load_icons(aar)
    if args.list:
        print("\n".join(sorted(icons, key=str.lower)))
        return 0
    if args.icons:
        wanted = {x.strip().lower() for x in args.icons.split(",") if x.strip()}
        by_lower = {k.lower(): k for k in icons}
        selected = {}
        for w in wanted:
            actual = by_lower.get(w)
            if actual:
                selected[actual] = icons[actual]
            else:
                print(f"warn: icon not found: {w}", file=sys.stderr)
        icons = selected
    if args.filter:
        needle = args.filter.lower()
        icons = {k: v for k, v in icons.items() if needle in k.lower()}
    out = Path(args.out).expanduser()
    out.parent.mkdir(parents=True, exist_ok=True)
    title = "Miuix Symbols" + (f" · {args.filter}" if args.filter else "")
    out.write_text(render_html(icons, title), encoding="utf-8")
    print(f"rendered {len(icons)} icons -> {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
