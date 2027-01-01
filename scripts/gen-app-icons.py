#!/usr/bin/env python3
"""Generate Androc launcher icons (adaptive icon safe-zone aware).

Canvas: 108x108 dp adaptive icon layer.
Visible viewport: central 72x72 dp; key content stays inside the central
66x66 dp safe zone. Background bleeds across the full 108x108 layer.

Requires fonttools and the Sarasa Fixed SC font already used by the app.
"""
import os
import sys
import math
import zlib
import struct

try:
    from fontTools.ttLib import TTFont
    from fontTools.pens.svgPathPen import SVGPathPen
    from fontTools.pens.transformPen import TransformPen
    from fontTools.pens.recordingPen import RecordingPen
except ImportError:
    if os.path.isdir('/tmp/pylib'):
        sys.path.insert(0, '/tmp/pylib')
    from fontTools.ttLib import TTFont
    from fontTools.pens.svgPathPen import SVGPathPen
    from fontTools.pens.transformPen import TransformPen
    from fontTools.pens.recordingPen import RecordingPen

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
if not os.path.isdir(os.path.join(ROOT, 'app')):
    ROOT = os.path.expanduser('~/workspace/androc')

FONT = os.environ.get(
    'ICON_FONT',
    os.path.join(ROOT, 'ui', 'src', 'main', 'assets', 'fonts', 'SarasaFixedSC-Regular.ttf'),
)
font = TTFont(FONT)
cmap = font.getBestCmap()
gs = font.getGlyphSet()
hmtx = font['hmtx']
upm = font['head'].unitsPerEm
cap = font['OS/2'].sCapHeight if hasattr(font['OS/2'], 'sCapHeight') else int(upm * 0.72)

def _default_version():
    import re
    env = os.environ.get('ICON_VERSION')
    if env:
        return env
    try:
        txt = open(os.path.join(ROOT, 'app', 'build.gradle'), encoding='utf-8').read()
        m = re.search(r'androcVersionName.*?\?\s*:\s*"([^"]+)"', txt, re.S)
        if m:
            return m.group(1).split('-')[0]
    except OSError:
        pass
    return '0.0.0'


VERSION = _default_version()

# The artwork is laid out in a 108-unit design space, then mapped into the
# central 66x66 safe zone. The background stays full-bleed 108x108.
CONTENT_SCALE = 0.67
CONTENT_TX = 17.09
CONTENT_TY = 18.87

# Gradient designed against the visible 72x72 viewport, then remapped to the
# full 108x108 layer. Bottom stays nearly black; the upper part glows gently.
VISIBLE_START = 18.0 / 108.0
VISIBLE_SPAN = 72.0 / 108.0
DESIGN_STOPS = [
    (0.00, (0x3D, 0x53, 0x70)),
    (0.09, (0x2B, 0x3B, 0x50)),
    (0.1725, (0x1A, 0x25, 0x34)),
    (0.2625, (0x0F, 0x15, 0x1E)),
    (0.36, (0x09, 0x0B, 0x0F)),
    (1.00, (0x07, 0x08, 0x0B)),
]
GRADIENT_STOPS = [(0.0, DESIGN_STOPS[0][1]), (VISIBLE_START, DESIGN_STOPS[0][1])]
GRADIENT_STOPS += [
    (VISIBLE_START + VISIBLE_SPAN * t, c) for t, c in DESIGN_STOPS[1:]
]
GRADIENT_STOPS += [(1.0, DESIGN_STOPS[-1][1])]

SIZE = 15.5
SUFFIX_SIZE = 28.0
X0 = 5.5
B1, B2, B3, B4 = 38.0, 57.5, 77.0, 96.5


def _tx(x):
    return CONTENT_SCALE * x + CONTENT_TX


def _ty(y):
    return CONTENT_SCALE * y + CONTENT_TY


def circle_path(cx, cy, r):
    cx, cy, r = _tx(cx), _ty(cy), r * CONTENT_SCALE
    return (
        f'M{cx:.2f},{cy:.2f} m-{r:.2f},0 '
        f'a{r:.2f},{r:.2f} 0 1 0 {2 * r:.2f},0 '
        f'a{r:.2f},{r:.2f} 0 1 0 -{2 * r:.2f},0'
    )


def pill_path():
    x0, x1 = _tx(40.0), _tx(68.0)
    y0, y1 = _ty(4.5), _ty(15.0)
    r = (y1 - y0) / 2.0
    return (
        f'M{x0 + r:.2f},{y0:.2f} H{x1 - r:.2f} '
        f'A{r:.2f},{r:.2f} 0 0 1 {x1 - r:.2f},{y1:.2f} '
        f'H{x0 + r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x0 + r:.2f},{y0:.2f} Z'
    )


PILL_PATH = pill_path()
LENS_PATH = circle_path(63.4, 9.75, 2.35)
GLINT_PATH = circle_path(62.75, 8.9, 0.68)
SENSOR_PATH = circle_path(44.6, 9.75, 0.95)
LENS_STROKE = 0.7 * CONTENT_SCALE

ISLAND_ANDROID = (
    f'    <path android:fillColor="#000000" android:pathData="{PILL_PATH}" />\n'
    f'    <path android:fillColor="#0A1626" android:strokeColor="#3C6A9E" android:strokeWidth="{LENS_STROKE:.2f}"\n'
    f'        android:pathData="{LENS_PATH}" />\n'
    f'    <path android:fillColor="#6EC8FF" android:pathData="{GLINT_PATH}" />\n'
    f'    <path android:fillColor="#1D2838" android:pathData="{SENSOR_PATH}" />\n'
)


def glyph_at(ch, size, x, baseline, xscale=1.0):
    scale = size / upm
    gname = cmap[ord(ch)]
    sp = SVGPathPen(gs)
    matrix = (
        CONTENT_SCALE * scale * xscale,
        0,
        0,
        -CONTENT_SCALE * scale,
        CONTENT_TX + CONTENT_SCALE * x,
        CONTENT_TY + CONTENT_SCALE * baseline,
    )
    gs[gname].draw(TransformPen(sp, matrix))
    rp = RecordingPen()
    gs[gname].draw(rp)
    adv = hmtx[gname][0] * scale * xscale
    return sp.getCommands(), (rp.value, x, baseline, scale, xscale), adv


def glyph_paths(text, size, x, baseline, xscale=1.0):
    penx = x
    svg_parts = []
    recs = []
    for ch in text:
        cmd, rec, adv = glyph_at(ch, size, penx, baseline, xscale)
        if cmd:
            svg_parts.append(cmd)
        recs.append(rec)
        penx += adv
    return ' '.join(svg_parts), penx, recs


def line3_pieces(variant):
    indent = 2.0 * hmtx[cmap[ord('a')]][0] * SIZE / upm
    xv = X0 + indent
    right = 108.0 - 4.0
    gap = 1.2
    full_dot = hmtx[cmap[ord('.')]][0] * SIZE / upm
    min_dot = 1.2
    letter_gap = 0.3
    suffix_min_scale = 0.85
    glyf = font['glyf']

    def ink_bounds(ch):
        g = glyf[cmap[ord(ch)]]
        xmin = getattr(g, 'xMin', None)
        xmax = getattr(g, 'xMax', None)
        if xmin is None or xmax is None:
            return 0, hmtx[cmap[ord(ch)]][0]
        return xmin, xmax

    def full_width(s):
        return sum(hmtx[cmap[ord(c)]][0] * SUFFIX_SIZE / upm for c in s)

    def ink_width(s):
        return sum((ink_bounds(c)[1] - ink_bounds(c)[0]) * SUFFIX_SIZE / upm for c in s)

    def reserved_width(s):
        fw = full_width(s)
        if len(s) <= 2:
            return fw
        return suffix_min_scale * ink_width(s) + letter_gap * (len(s) - 1)

    reserved_max = max(reserved_width(s) for s in ('UI', 'OC', 'APK'))
    digit_w = sum(hmtx[cmap[ord(c)]][0] * SIZE / upm for c in VERSION if c != '.')
    nd = VERSION.count('.')
    if nd:
        avail_common = right - gap - reserved_max - xv
        if digit_w + nd * full_dot <= avail_common:
            dot_adv = full_dot
        elif digit_w + nd * min_dot <= avail_common:
            dot_adv = (avail_common - digit_w) / nd
        else:
            dot_adv = min_dot
    else:
        dot_adv = 0.0

    version_w = digit_w + nd * dot_adv
    suffix_avail = right - gap - (xv + version_w)
    full_w = full_width(variant)
    tight = full_w > suffix_avail + 1e-9
    suffix_scale = 1.0
    if tight:
        # 版本号不动；A 的左侧留白可借用进来，APK 三字母略收窄并紧凑排布。
        tight_gap = -2.0
        tight_letter_gap = 0.9
        suffix_avail = right - tight_gap - (xv + version_w)
        ink = ink_width(variant)
        suffix_scale = (suffix_avail - tight_letter_gap * (len(variant) - 1)) / max(1e-6, ink)
        suffix_scale = max(0.2, min(1.0, suffix_scale))
        suffix_w = suffix_scale * ink + tight_letter_gap * (len(variant) - 1)
    else:
        suffix_w = full_w

    row_top = B3 - SIZE * cap / upm
    s_base = row_top + SUFFIX_SIZE * cap / upm
    pieces = []
    pen = xv
    for ch in VERSION:
        if ch == '.':
            dx = min(1.0, 0.85)
            px = pen + (dot_adv - full_dot * dx) / 2.0
            pieces.append((ch, SIZE, px, B3, dx, 'ic_code_key'))
            pen += dot_adv
        else:
            w = hmtx[cmap[ord(ch)]][0] * SIZE / upm
            pieces.append((ch, SIZE, pen, B3, 1.0, 'ic_code_key'))
            pen += w

    if tight:
        cursor = right - suffix_w
        base_scale = SUFFIX_SIZE / upm
        for ch in variant:
            xmin, xmax = ink_bounds(ch)
            px = cursor - xmin * base_scale * suffix_scale
            pieces.append((ch, SUFFIX_SIZE, px, s_base, suffix_scale, 'ic_code_variant'))
            cursor += (xmax - xmin) * base_scale * suffix_scale + tight_letter_gap
    else:
        sx = right - full_w
        for ch in variant:
            pieces.append((ch, SUFFIX_SIZE, sx, s_base, 1.0, 'ic_code_variant'))
            sx += hmtx[cmap[ord(ch)]][0] * SUFFIX_SIZE / upm
    return pieces


def build_icon(variant, debug):
    size = SIZE
    x = X0
    indent = 2.0 * hmtx[cmap[ord('a')]][0] * size / upm
    grouped = {}

    def add_cmd(cmd, key):
        if not cmd:
            return
        grouped.setdefault(key, []).append(cmd)

    d, xe, _ = glyph_paths('Androc', size, x, B1)
    add_cmd(d, 'ic_code_text')
    d2, _, _ = glyph_paths('{', size, xe, B1)
    add_cmd(d2, 'ic_code_teal')
    d, _, _ = glyph_paths('a2heng', size, x + indent, B2)
    add_cmd(d, 'ic_code_value')
    for ch, sz, px, bl, xsc, key in line3_pieces(variant):
        cmd, rec, adv = glyph_at(ch, sz, px, bl, xsc)
        add_cmd(cmd, key)
    d, _, _ = glyph_paths('}', size, x + indent, B4)
    add_cmd(d, 'ic_code_teal')
    return [(' '.join(v), k) for k, v in grouped.items()]


def gradient_items_xml():
    lines = []
    last = len(GRADIENT_STOPS) - 1
    for i, (off, col) in enumerate(GRADIENT_STOPS):
        if i == 0:
            color = '@color/ic_launcher_screen_top'
        elif i == last:
            color = '@color/ic_launcher_screen_bottom'
        else:
            color = '#%02X%02X%02X' % col
        lines.append(f'                <item android:color="{color}" android:offset="{off:.4f}" />')
    return '\n'.join(lines)


def gradient_items_svg():
    return ''.join(
        f'<stop offset="{off:.4f}" stop-color="#{col[0]:02X}{col[1]:02X}{col[2]:02X}"/>'
        for off, col in GRADIENT_STOPS
    )


def background_vector():
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    xmlns:aapt="http://schemas.android.com/aapt"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n'
        '    <path android:pathData="M0,0 H108 V108 H0 Z">\n'
        '        <aapt:attr name="android:fillColor">\n'
        '            <gradient android:type="linear" android:startX="54" android:startY="0"\n'
        '                android:endX="54" android:endY="108">\n'
        f'{gradient_items_xml()}\n'
        '            </gradient>\n'
        '        </aapt:attr>\n'
        '    </path>\n'
        '</vector>\n'
    )


def android_vector(paths, variant_color='@color/ic_code_variant'):
    parts = [
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n',
        ISLAND_ANDROID,
    ]
    for d, key in paths:
        color = variant_color if key == 'ic_code_variant' else '@color/' + key
        parts.append(f'    <path android:fillColor="{color}" android:pathData="{d}" />\n')
    parts.append('</vector>\n')
    return ''.join(parts)


def mono_vector(paths):
    parts = [
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n',
        f'    <path android:fillColor="#FFFFFFFF" android:pathData="{PILL_PATH}" />\n',
    ]
    for d, key in paths:
        parts.append(f'    <path android:fillColor="#FFFFFFFF" android:pathData="{d}" />\n')
    parts.append('</vector>\n')
    return ''.join(parts)


def svg_icon(paths, variant, debug):
    var_col = '#FF453A' if debug else '#7CF7E3'
    s = (
        '<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">\n'
        f'<defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">{gradient_items_svg()}</linearGradient></defs>\n'
        '<path d="M0,0 H108 V108 H0 Z" fill="url(#bg)"/>\n'
        f'<path d="{PILL_PATH}" fill="#000000"/>\n'
        f'<path d="{LENS_PATH}" fill="#0A1626" stroke="#3C6A9E" stroke-width="{LENS_STROKE:.2f}"/>\n'
        f'<path d="{GLINT_PATH}" fill="#6EC8FF"/>\n'
        f'<path d="{SENSOR_PATH}" fill="#1D2838"/>\n'
    )
    cols = {
        'ic_code_text': '#8FD3FF',
        'ic_code_value': '#FFD27D',
        'ic_code_key': '#B7A6FF',
        'ic_code_teal': '#7CF7E3',
        'ic_code_variant': var_col,
    }
    for d, k in paths:
        s += f'<path d="{d}" fill="{cols[k]}"/>\n'
    s += '</svg>\n'
    return s


# ---------- preview rasterizer (pure Python, no external deps) ----------

def flatten_recs(recs, scale_factor):
    polys = []
    for rec, penx, baseline, scale, xscale in recs:
        cur = None
        poly = None

        def tx(p):
            oldx = penx + p[0] * scale * xscale
            oldy = baseline - p[1] * scale
            return (_tx(oldx) * scale_factor, _ty(oldy) * scale_factor)

        for op, args in rec:
            if op == 'moveTo':
                if poly and len(poly) > 2:
                    polys.append(poly)
                cur = args[0]
                poly = [tx(cur)]
            elif op == 'lineTo':
                cur = args[0]
                poly.append(tx(cur))
            elif op == 'qCurveTo':
                pts = list(args)
                if pts[-1] is None:
                    pts = pts[:-1]
                p0 = cur
                offs = pts[:-1]
                end = pts[-1]
                for i, c in enumerate(offs):
                    if i == len(offs) - 1:
                        p1 = end
                    else:
                        nxt = offs[i + 1]
                        p1 = ((c[0] + nxt[0]) / 2.0, (c[1] + nxt[1]) / 2.0)
                    for k in range(1, 9):
                        t = k / 8.0
                        x = (1 - t) * (1 - t) * p0[0] + 2 * (1 - t) * t * c[0] + t * t * p1[0]
                        y = (1 - t) * (1 - t) * p0[1] + 2 * (1 - t) * t * c[1] + t * t * p1[1]
                        poly.append(tx((x, y)))
                    p0 = p1
                cur = end
            elif op == 'curveTo':
                p0 = cur
                c1, c2, end = args
                for k in range(1, 13):
                    t = k / 12.0
                    mt = 1 - t
                    x = mt ** 3 * p0[0] + 3 * mt * mt * t * c1[0] + 3 * mt * t * t * c2[0] + t ** 3 * end[0]
                    y = mt ** 3 * p0[1] + 3 * mt * mt * t * c1[1] + 3 * mt * t * t * c2[1] + t ** 3 * end[1]
                    poly.append(tx((x, y)))
                cur = end
            elif op == 'closePath':
                if poly and len(poly) > 2:
                    polys.append(poly)
                poly = None
        if poly and len(poly) > 2:
            polys.append(poly)
    return polys


def fill_polys(img, W, H, polys, color):
    for y in range(H):
        yc = y + 0.5
        xs = []
        for poly in polys:
            n = len(poly)
            for i in range(n):
                x0, y0 = poly[i]
                x1, y1 = poly[(i + 1) % n]
                if (y0 <= yc < y1) or (y1 <= yc < y0):
                    xs.append(x0 + (x1 - x0) * (yc - y0) / (y1 - y0))
        xs.sort()
        for i in range(0, len(xs) - 1, 2):
            a = max(0, int(math.ceil(xs[i] - 0.5)))
            b = min(W - 1, int(math.floor(xs[i + 1] - 0.5)))
            if b >= a:
                row = img[y]
                for x in range(a, b + 1):
                    row[x] = color


def gradient_color(t):
    stops = GRADIENT_STOPS
    if t <= stops[0][0]:
        return stops[0][1]
    for i in range(len(stops) - 1):
        o0, c0 = stops[i]
        o1, c1 = stops[i + 1]
        if o0 <= t <= o1:
            if o1 == o0:
                return c1
            u = (t - o0) / (o1 - o0)
            return tuple(int(round(c0[k] * (1 - u) + c1[k] * u)) for k in range(3))
    return stops[-1][1]


def render_preview(variant, debug, W=432):
    unit = W / 108.0
    img = []
    for y in range(W):
        col = gradient_color(y / (W - 1))
        img.append([col] * W)

    def fill_round_rect(ox, oy, ow, oh, ocolor):
        x0, y0 = _tx(ox), _ty(oy)
        w, h, r = ow * CONTENT_SCALE, oh * CONTENT_SCALE, (oh * CONTENT_SCALE) / 2.0
        for yy in range(max(0, int(y0 * unit) - 2), min(W, int((y0 + h) * unit) + 2)):
            yc = (yy + 0.5) / unit
            for xx in range(max(0, int(x0 * unit) - 2), min(W, int((x0 + w) * unit) + 2)):
                xc = (xx + 0.5) / unit
                cx = min(max(xc, x0 + r), x0 + w - r)
                cy = min(max(yc, y0 + r), y0 + h - r)
                if (xc - cx) ** 2 + (yc - cy) ** 2 <= r * r:
                    img[yy][xx] = ocolor

    def ring(cx, cy, rad, thick, col):
        cx = _tx(cx) * unit
        cy = _ty(cy) * unit
        rad = rad * CONTENT_SCALE * unit
        thick = max(1.0, thick * CONTENT_SCALE * unit)
        for yy in range(max(0, int(cy - rad - 2)), min(W, int(cy + rad + 2))):
            for xx in range(max(0, int(cx - rad - 2)), min(W, int(cx + rad + 2))):
                d = math.hypot(xx + 0.5 - cx, yy + 0.5 - cy)
                if rad - thick <= d <= rad:
                    img[yy][xx] = col

    def disc(cx, cy, rad, col):
        cx = _tx(cx) * unit
        cy = _ty(cy) * unit
        rad = rad * CONTENT_SCALE * unit
        for yy in range(max(0, int(cy - rad - 2)), min(W, int(cy + rad + 2))):
            for xx in range(max(0, int(cx - rad - 2)), min(W, int(cx + rad + 2))):
                if math.hypot(xx + 0.5 - cx, yy + 0.5 - cy) <= rad:
                    img[yy][xx] = col

    # Island: pure black pill (no outline), lens, glint, sensor.
    fill_round_rect(40.0, 4.5, 28.0, 10.5, (0, 0, 0))
    disc(63.4, 9.75, 2.35, (0x0A, 0x16, 0x26))
    ring(63.4, 9.75, 2.35, 0.7, (0x3C, 0x6A, 0x9E))
    disc(62.75, 8.9, 0.68, (0x6E, 0xC8, 0xFF))
    disc(44.6, 9.75, 0.95, (0x1D, 0x28, 0x38))

    varcol = (255, 69, 58) if debug else (124, 247, 227)
    cols = {
        'ic_code_text': (143, 211, 255),
        'ic_code_value': (255, 210, 125),
        'ic_code_key': (183, 166, 255),
        'ic_code_teal': (124, 247, 227),
        'ic_code_variant': varcol,
    }
    size = SIZE
    x = X0
    indent = 2.0 * hmtx[cmap[ord('a')]][0] * size / upm
    all_layers = []

    def add(text, sz, xx, bl, key, xsc=1.0):
        d, xe, recs = glyph_paths(text, sz, xx, bl, xsc)
        all_layers.append((recs, cols[key]))
        return xe

    xe = add('Androc', size, x, B1, 'ic_code_text')
    add('{', size, xe, B1, 'ic_code_teal')
    add('a2heng', size, x + indent, B2, 'ic_code_value')
    for ch, sz, px, bl, xsc, key in line3_pieces(variant):
        cmd, rec, adv = glyph_at(ch, sz, px, bl, xsc)
        all_layers.append(([rec], cols[key]))
    add('}', size, x + indent, B4, 'ic_code_teal')
    for recs, col in all_layers:
        polys = flatten_recs(recs, unit)
        fill_polys(img, W, W, polys, col)
    return img


def save_png(path, img):
    H = len(img)
    W = len(img[0])
    raw = bytearray()
    for row in img:
        raw.append(0)
        for r, g, b in row:
            raw.extend((r, g, b))

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xFFFFFFFF)

    out = (
        b'\x89PNG\r\n\x1a\n'
        + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 2, 0, 0, 0))
        + chunk(b'IDAT', zlib.compress(bytes(raw), 9))
        + chunk(b'IEND', b'')
    )
    open(path, 'wb').write(out)


def render_contact_sheet():
    names = [('UI', False), ('OC', False), ('APK', False), ('UI', True), ('OC', True), ('APK', True)]
    W = 432
    unit = W / 108.0
    crop_px = int(round(72 * unit))
    start_px = int(round(18 * unit))
    cell = crop_px
    gap = 18
    cols, rows = 3, 2
    sheet_w = cols * cell + (cols + 1) * gap
    sheet_h = rows * cell + (rows + 1) * gap
    sheet = [[(255, 255, 255)] * sheet_w for _ in range(sheet_h)]
    radius = 17.0 * unit
    for idx, (variant, debug) in enumerate(names):
        img = render_preview(variant, debug, W)
        ox = gap + (idx % cols) * (cell + gap)
        oy = gap + (idx // cols) * (cell + gap)
        for yy in range(cell):
            for xx in range(cell):
                px, py = xx + 0.5, yy + 0.5
                cx = min(max(px, radius), cell - radius)
                cy = min(max(py, radius), cell - radius)
                if (px - cx) ** 2 + (py - cy) ** 2 <= radius * radius:
                    sheet[oy + yy][ox + xx] = img[start_px + yy][start_px + xx]
    save_png('/tmp/icon-preview.png', sheet)


def write_all(root):
    preview_only = os.environ.get('ICON_PREVIEW_ONLY') == '1'
    if not preview_only:
        icons_dir = os.path.join(root, 'docs', 'icons')
        os.makedirs(icons_dir, exist_ok=True)
        variants = {'UI': 'ui', 'OC': 'oc', 'APK': 'apk'}
        for variant, folder in variants.items():
            for debug in (False, True):
                paths = build_icon(variant, debug)
                svg = svg_icon(paths, variant, debug)
                name = f'androc-{folder}' + ('-debug' if debug else '') + '.svg'
                open(os.path.join(icons_dir, name), 'w', encoding='utf-8').write(svg)
            paths = build_icon(variant, False)
            vec = android_vector(paths)
            mono = mono_vector(paths)
            out_dir = os.path.join(root, 'app', 'src', folder, 'res', 'drawable')
            os.makedirs(out_dir, exist_ok=True)
            open(os.path.join(out_dir, 'ic_launcher_foreground.xml'), 'w', encoding='utf-8').write(vec)
            open(os.path.join(out_dir, 'ic_launcher_monochrome.xml'), 'w', encoding='utf-8').write(mono)
            if variant == 'UI':
                main_dir = os.path.join(root, 'app', 'src', 'main', 'res', 'drawable')
                os.makedirs(main_dir, exist_ok=True)
                open(os.path.join(main_dir, 'ic_launcher_foreground.xml'), 'w', encoding='utf-8').write(vec)
                open(os.path.join(main_dir, 'ic_launcher_monochrome.xml'), 'w', encoding='utf-8').write(mono)
        bg_path = os.path.join(root, 'app', 'src', 'main', 'res', 'drawable', 'ic_launcher_background.xml')
        open(bg_path, 'w', encoding='utf-8').write(background_vector())
    render_contact_sheet()


if __name__ == '__main__':
    write_all(ROOT)
    print('icons generated')
