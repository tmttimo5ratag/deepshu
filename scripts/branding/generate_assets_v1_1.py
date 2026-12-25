#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 02 canonical asset generator.

Deterministic: no timestamps, no randomness, no network. Re-running the script
produces byte-identical outputs (verified by scripts/branding/verify_assets_v1_1.py).

Inputs (owner assets, read-only):
  brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg
  brand/v1.1/source/deepshu-loading-reference-owner.jpg

Outputs (default brand/v1.1, overridable with --out-root for regeneration tests):
  brand/v1.1/derived/**            canonical derived assets + previews
  brand/v1.1/branding-manifest.json
  brand/v1.1/SHA256SUMS

No AI redraw, no distortion, no blue whale. Vector assets are a deterministic
marching-squares trace of the owner mark; raster assets are premultiplied
Lanczos resamples of the owner mark pixels.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
BRAND = ROOT / "brand" / "v1.1"
SRC_LOGO = BRAND / "source" / "deepshu-logo-owner-1797908627818.jpg"
SRC_LOADING = BRAND / "source" / "deepshu-loading-reference-owner.jpg"

SRC_LOGO_SHA = "83d167c68ec4bbddef6648d2ad84759a65c9867ccf27cf808f35ad7f9838259e"
SRC_LOADING_SHA = "690a69a45edb120f0b8269d1e107a4ff1eb62812fa74a4952e82c8b833d5501d"

INK_BLACK = (11, 12, 15)        # #0B0C0F app ink black
WHITE = (254, 254, 254)         # #FEFEFE sampled from owner assets
RED_PADLOCK = (253, 40, 48)     # #FD2830 sampled from owner logo padlock
RED_TEXT = (250, 52, 55)        # #FA3437 sampled from reference 'uncensored'
GRAY_TEXT = (144, 144, 145)     # #909091 sampled from reference tagline

FONT_REGULAR = "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf"
FONT_BOLD = "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"

# Adaptive icon geometry (Android): 108dp viewport, 66dp safe-zone circle (r=33dp).
ADAPTIVE_VIEWPORT_DP = 108.0
ADAPTIVE_SAFE_RADIUS_DP = 32.5   # 0.5dp margin inside the 33dp safe radius
SPLASH_SIZE = 512
SPLASH_MAX_RADIUS_FRAC = 0.32    # Android 12 splash: inner 192dp circle of 288dp canvas = 0.333
LEGACY_DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
NOTIFICATION_DENSITIES = {"mdpi": 24, "hdpi": 36, "xhdpi": 48, "xxhdpi": 72, "xxxhdpi": 96}
NOTIFICATION_VIEWPORT_DP = 24.0
NOTIFICATION_SAFE_RADIUS_DP = 10.5  # 1.5dp padding inside 24dp viewport

# Loading reference measurements (2048x2048 owner reference, measured in Phase 02).
REF = {
    "size": 2048,
    "mark": (558, 510, 1490, 1128),          # x0,y0,x1,y1 (inclusive)
    "deepshu_cap_top": 1223,
    "deepshu_baseline": 1373,
    "deepshu_cap_height": 150,                # 'D'/'S' cap height in the reference
    "deepshu_height": 188,                    # cap top -> p descender bottom
    "deepseek_top": 1461,
    "deepseek_baseline": 1564,
    "deepseek_ascender": 103,                 # 'd' ascender height in the reference
    "deepseek_height": 114,
    "uncensored_top": 1582,
    "uncensored_baseline": 1666,
    "uncensored_ascender": 84,                # 'd' ascender height in the reference
    "uncensored_height": 84,
    "tagline_top": 1711,
    "tagline_baseline": 1750,
    "tagline_cap_height": 39,
    "tagline_height": 51,
    "block_top": 510,
    "block_bottom": 1762,
}
LOADING_TEXT = {
    "wordmark_regular": "Deep",
    "wordmark_bold": "SHU",
    "line1": "deepseek",
    "line2": "uncensored",
    "tagline": "Your DeepSeek Harness, in your pocket.",
}


# --------------------------------------------------------------------------- #
# helpers
# --------------------------------------------------------------------------- #
def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def rgb_to_hex(c) -> str:
    return "#%02X%02X%02X" % c


def pixel_data(img: Image.Image):
    if hasattr(img, "get_flattened_data"):
        return list(img.get_flattened_data())
    return list(img.getdata())


# --------------------------------------------------------------------------- #
# source extraction
# --------------------------------------------------------------------------- #
def extract_mark(logo: Image.Image):
    """Return (mark RGBA, alpha mask L, white mask rows, red mask rows, geometry).

    alpha = max(r,g,b) (source is drawn on black); colour is un-premultiplied so
    compositing over black reproduces the owner pixels exactly.
    """
    w, h = logo.size
    data = pixel_data(logo)
    rgba = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out = bytearray(w * h * 4)
    alpha_rows = [bytearray(w) for _ in range(h)]
    white_rows = [bytearray(w) for _ in range(h)]
    red_rows = [bytearray(w) for _ in range(h)]
    minx, miny, maxx, maxy = w, h, -1, -1
    for y in range(h):
        row = y * w
        for x in range(w):
            r, g, b = data[row + x]
            m = max(r, g, b)
            if m < 10:
                continue
            if m > 128:
                if r > 110 and r > 1.5 * g and r > 1.5 * b:
                    red_rows[y][x] = 1
                else:
                    white_rows[y][x] = 1
            alpha_rows[y][x] = m
            if x < minx:
                minx = x
            if x > maxx:
                maxx = x
            if y < miny:
                miny = y
            if y > maxy:
                maxy = y
            # canonical two-tone colour: white (#FEFEFE) or padlock red.
            # Un-premultiply over black, then snap to the canonical palette so
            # JPEG chroma noise cannot leak into derived assets (no blue cast).
            if r > 40 and r > 1.5 * g and r > 1.5 * b:
                if m == 255:
                    ur, ug, ub = r, g, b
                else:
                    s = 255.0 / m
                    ur = min(255, int(round(r * s)))
                    ug = min(255, int(round(g * s)))
                    ub = min(255, int(round(b * s)))
            else:
                ur, ug, ub = WHITE
            i = (row + x) * 4
            out[i] = ur
            out[i + 1] = ug
            out[i + 2] = ub
            out[i + 3] = m
    rgba.frombytes(bytes(out))
    alpha = Image.frombytes("L", (w, h), bytes(b"".join(bytes(r) for r in alpha_rows)))
    geom = {"bbox": (minx, miny, maxx, maxy), "size": (w, h)}
    # radial extent from bbox centre over solid pixels (alpha > 128)
    cx = (minx + maxx) / 2.0
    cy = (miny + maxy) / 2.0
    rmax = 0.0
    for y in range(miny, maxy + 1):
        row = y * w
        for x in range(minx, maxx + 1):
            if alpha_rows[y][x] > 128:
                d = (x - cx) ** 2 + (y - cy) ** 2
                if d > rmax:
                    rmax = d
    geom["center"] = (cx, cy)
    geom["rmax"] = math.sqrt(rmax)
    return rgba, alpha, white_rows, red_rows, geom


def extract_silhouette(alpha: Image.Image) -> Image.Image:
    """White silhouette (single colour, alpha = mark alpha) for monochrome/tint use."""
    w, h = alpha.size
    rgba = Image.new("RGBA", (w, h), (WHITE[0], WHITE[1], WHITE[2], 0))
    rgba.putalpha(alpha)
    return rgba


def force_white(img: Image.Image) -> Image.Image:
    """Single-colour alpha mask: RGB is exactly WHITE wherever alpha > 0.

    Resampling/compositing rounds RGB at very low alpha; for monochrome and
    notification assets the colour channel must be a constant, so it is set
    explicitly (alpha mask is preserved bit-for-bit).
    """
    w, h = img.size
    a = img.getchannel("A")
    out = Image.new("RGBA", (w, h), (WHITE[0], WHITE[1], WHITE[2], 0))
    out.putalpha(a)
    return out


def resize_rgba(img: Image.Image, size) -> Image.Image:
    """Premultiplied-alpha Lanczos resize (avoids dark fringes)."""
    return img.convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA")


def mask_circle(sz: int, radius_frac: float = 72 / 108 / 2) -> Image.Image:
    """72dp visible-area circle mask over a 108dp viewport (used for previews/QA)."""
    m = Image.new("L", (sz, sz), 0)
    d = ImageDraw.Draw(m)
    r = sz * radius_frac
    d.ellipse((sz / 2 - r, sz / 2 - r, sz / 2 + r, sz / 2 + r), fill=255)
    return m


def mask_squircle(sz: int, n: float = 5.0, radius_frac: float = 72 / 108 / 2) -> Image.Image:
    """72dp squircle (superellipse n=5) mask over a 108dp viewport."""
    m = Image.new("L", (sz, sz), 0)
    px = m.load()
    a = sz * radius_frac
    c = sz / 2
    for y in range(sz):
        for x in range(sz):
            if abs((x - c) / a) ** n + abs((y - c) / a) ** n <= 1.0:
                px[x, y] = 255
    return m


def mask_rounded_square(sz: int, radius_frac: float = 16 / 108, radius_area_frac: float = 72 / 108 / 2) -> Image.Image:
    """72dp rounded-square mask over a 108dp viewport (r=16dp)."""
    m = Image.new("L", (sz, sz), 0)
    d = ImageDraw.Draw(m)
    a = sz * radius_area_frac
    r = sz * radius_frac
    d.rounded_rectangle((sz / 2 - a, sz / 2 - a, sz / 2 + a, sz / 2 + a), radius=r, fill=255)
    return m


def crop_mark(rgba: Image.Image, geom) -> Image.Image:
    x0, y0, x1, y1 = geom["bbox"]
    return rgba.crop((x0, y0, x1 + 1, y1 + 1))


def place_centered(canvas: Image.Image, asset: Image.Image, cx: float, cy: float):
    canvas.alpha_composite(asset, (int(round(cx - asset.width / 2.0)), int(round(cy - asset.height / 2.0))))


# --------------------------------------------------------------------------- #
# marching-squares contour tracing
# --------------------------------------------------------------------------- #
def trace_contours(mask_rows, w: int, h: int, eps: float = 0.4, min_area: float = 4.0):
    """Trace closed contours of a binary mask; returns simplified loops (source px)."""

    def at(x, y):
        return mask_rows[y][x] if 0 <= x < w and 0 <= y < h else 0

    adj = {}

    def add(p, q):
        adj.setdefault(p, []).append(q)
        adj.setdefault(q, []).append(p)

    for y in range(-1, h):
        for x in range(-1, w):
            tl = at(x, y)
            tr = at(x + 1, y)
            br = at(x + 1, y + 1)
            bl = at(x, y + 1)
            idx = tl * 8 + tr * 4 + br * 2 + bl
            if idx == 0 or idx == 15:
                continue
            T = (2 * x + 1, 2 * y)
            R = (2 * x + 2, 2 * y + 1)
            B = (2 * x + 1, 2 * y + 2)
            L = (2 * x, 2 * y + 1)
            if idx == 1:      # bl
                add(L, B)
            elif idx == 2:    # br
                add(B, R)
            elif idx == 3:    # bl+br
                add(L, R)
            elif idx == 4:    # tr
                add(T, R)
            elif idx == 5:    # tr+bl: saddle, keep both corners connected
                add(T, R)
                add(L, B)
            elif idx == 6:    # tr+br
                add(T, B)
            elif idx == 7:    # tr+br+bl
                add(L, T)
            elif idx == 8:    # tl
                add(T, L)
            elif idx == 9:    # tl+bl
                add(T, B)
            elif idx == 10:   # tl+br: saddle
                add(T, L)
                add(R, B)
            elif idx == 11:   # tl+br+bl
                add(T, R)
            elif idx == 12:   # tl+tr
                add(L, R)
            elif idx == 13:   # tl+tr+bl
                add(R, B)
            elif idx == 14:   # tl+tr+br
                add(L, B)

    visited = set()
    loops = []
    for p in sorted(adj.keys()):
        for q in sorted(adj[p]):
            e = (p, q) if p < q else (q, p)
            if e in visited:
                continue
            visited.add(e)
            loop = [p]
            prev, cur = p, q
            while cur != p:
                loop.append(cur)
                nxt = None
                for n in sorted(adj[cur]):
                    ee = (cur, n) if cur < n else (n, cur)
                    if ee not in visited:
                        nxt = n
                        break
                if nxt is None:
                    break
                ee = (cur, nxt) if cur < nxt else (nxt, cur)
                visited.add(ee)
                prev, cur = cur, nxt
            pts = [(px / 2.0, py / 2.0) for (px, py) in loop]
            if len(pts) >= 4:
                loops.append(pts)

    out = []
    for pts in loops:
        simp = simplify_loop(pts, eps)
        if len(simp) >= 3 and abs(signed_area(simp)) >= min_area:
            out.append(simp)
    out.sort(key=lambda l: (-abs(signed_area(l)), l[0]))
    return out


def signed_area(pts):
    s = 0.0
    n = len(pts)
    for i in range(n):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % n]
        s += x1 * y2 - x2 * y1
    return s / 2.0


def rdp(points, eps):
    if len(points) < 3:
        return points
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        i, j = stack.pop()
        if j <= i + 1:
            continue
        ax, ay = points[i]
        bx, by = points[j]
        dx, dy = bx - ax, by - ay
        den = dx * dx + dy * dy
        maxd = -1.0
        idx = -1
        for k in range(i + 1, j):
            px, py = points[k]
            if den == 0:
                d = (px - ax) ** 2 + (py - ay) ** 2
            else:
                t = ((px - ax) * dx + (py - ay) * dy) / den
                if t < 0.0:
                    t = 0.0
                elif t > 1.0:
                    t = 1.0
                qx, qy = ax + t * dx, ay + t * dy
                d = (px - qx) ** 2 + (py - qy) ** 2
            if d > maxd:
                maxd = d
                idx = k
        if maxd > eps * eps:
            keep[idx] = True
            stack.append((i, idx))
            stack.append((idx, j))
    return [p for p, k in zip(points, keep) if k]


def simplify_loop(pts, eps):
    if len(pts) < 4:
        return pts
    p0 = pts[0]
    far = max(range(len(pts)), key=lambda i: (pts[i][0] - p0[0]) ** 2 + (pts[i][1] - p0[1]) ** 2)
    if far == 0:
        return pts
    a = rdp(pts[: far + 1], eps)
    b = rdp(pts[far:] + [pts[0]], eps)
    return a[:-1] + b[:-1]


# --------------------------------------------------------------------------- #
# SVG writing / parsing / rasterising
# --------------------------------------------------------------------------- #
def fmt(v: float) -> str:
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return s if s not in ("-0", "") else "0"


def path_d(loops, mapfn) -> str:
    parts = []
    for loop in loops:
        pts = [mapfn(x, y) for (x, y) in loop]
        seg = ["M" + fmt(pts[0][0]) + "," + fmt(pts[0][1])]
        seg += ["L" + fmt(x) + "," + fmt(y) for (x, y) in pts[1:]]
        seg.append("Z")
        parts.append(" ".join(seg))
    return " ".join(parts)


def write_svg(path: Path, viewbox, width, height, layers):
    """layers: list of (fill_hex, d_string)."""
    lines = [
        '<?xml version="1.0" encoding="UTF-8"?>',
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{viewbox}" width="{width}" height="{height}">',
    ]
    for fill, d in layers:
        lines.append(f'  <path fill="{fill}" fill-rule="evenodd" d="{d}"/>')
    lines.append("</svg>")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def parse_svg_paths(svg_text: str):
    """Return list of (fill_hex, loops) from our own SVG format."""
    import re

    layers = []
    for m in re.finditer(r'<path fill="(#[0-9A-Fa-f]{6})" fill-rule="evenodd" d="([^"]+)"/>', svg_text):
        fill = m.group(1)
        loops = []
        for chunk in m.group(2).split("M"):
            chunk = chunk.strip()
            if not chunk:
                continue
            chunk = chunk.rstrip("Z").strip()
            pts = []
            for seg in chunk.split("L"):
                seg = seg.strip()
                if not seg:
                    continue
                xs, ys = seg.split(",")
                pts.append((float(xs), float(ys)))
            if len(pts) >= 3:
                loops.append(pts)
        layers.append((fill, loops))
    return layers


def hex_to_rgb(h: str):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def point_in_poly(px, py, poly):
    inside = False
    n = len(poly)
    j = n - 1
    for i in range(n):
        xi, yi = poly[i]
        xj, yj = poly[j]
        if ((yi > py) != (yj > py)) and (px < (xj - xi) * (py - yi) / (yj - yi) + xi):
            inside = not inside
        j = i
    return inside


def rasterize_loops(loops, size, mapfn, fill_rgb, bg_rgb=None):
    """Even-odd fill of loops into an RGB image of (size,size)."""
    img = Image.new("RGB", (size, size), bg_rgb if bg_rgb is not None else (0, 0, 0))
    d = ImageDraw.Draw(img)
    reps = []
    for loop in loops:
        if len(loop) < 2:
            reps.append(loop[0])
        else:
            reps.append(((loop[0][0] + loop[1][0]) / 2.0, (loop[0][1] + loop[1][1]) / 2.0))
    order = sorted(range(len(loops)), key=lambda i: -abs(signed_area(loops[i])))
    for i in order:
        depth = 0
        ri = reps[i]
        for j in range(len(loops)):
            if j != i and point_in_poly(ri[0], ri[1], loops[j]):
                depth += 1
        col = fill_rgb if depth % 2 == 0 else (bg_rgb if bg_rgb is not None else (0, 0, 0))
        pts = [mapfn(x, y) for (x, y) in loops[i]]
        d.polygon(pts, fill=col)
    return img


def rasterize_svg(svg_text: str, size: int, bg_rgb=None) -> Image.Image:
    import re

    layers = parse_svg_paths(svg_text)
    m = re.search(r'viewBox="([-\d.]+) ([-\d.]+) ([-\d.]+) ([-\d.]+)"', svg_text)
    if m:
        vx, vy, vw, vh = (float(v) for v in m.groups())
    else:
        vx, vy, vw, vh = 0.0, 0.0, float(size), float(size)
    scale = min(size / vw, size / vh)
    ox = (size - vw * scale) / 2.0
    oy = (size - vh * scale) / 2.0
    # 2x supersample then Lanczos-downsample: polygon fill has no AA of its own
    ss = 2
    big = size * ss
    scale *= ss
    ox *= ss
    oy *= ss
    mapfn = lambda x, y: ((x - vx) * scale + ox, (y - vy) * scale + oy)  # noqa: E731
    img = Image.new("RGB", (big, big), bg_rgb if bg_rgb is not None else (0, 0, 0))
    for fill, loops in layers:
        lay = rasterize_loops(loops, big, mapfn, hex_to_rgb(fill), bg_rgb)
        # composite non-background pixels
        px_img = img.load()
        px_lay = lay.load()
        bgc = bg_rgb if bg_rgb is not None else (0, 0, 0)
        for y in range(big):
            for x in range(big):
                p = px_lay[x, y]
                if p != bgc:
                    px_img[x, y] = p
    return img.resize((size, size), Image.LANCZOS)


# --------------------------------------------------------------------------- #
# asset builders
# --------------------------------------------------------------------------- #
class Builder:
    def __init__(self, out_root: Path):
        self.out_root = out_root
        self.derived = out_root / "derived"
        self.records = []

    def rec(self, asset_id, rel_path, source_id, target, kind, fmt_name, width, height, mode, alpha, method, notes=""):
        p = self.out_root / rel_path
        self.records.append(
            {
                "id": asset_id,
                "path": "brand/v1.1/" + rel_path,
                "source_id": source_id,
                "target_path": target,
                "kind": kind,
                "format": fmt_name,
                "width": width,
                "height": height,
                "mode": mode,
                "alpha": alpha,
                "generation_method": method,
                "tool": TOOL,
                "sha256": sha256_file(p),
                "bytes": p.stat().st_size,
                "notes": notes,
            }
        )
        return p

    def save_png(self, img: Image.Image, rel_path: str):
        p = self.out_root / rel_path
        p.parent.mkdir(parents=True, exist_ok=True)
        img.save(p, format="PNG", optimize=False)
        return p


TOOL = "python3 + Pillow (PIL) 13.0.0; pure-Python marching-squares trace + RDP; Liberation Sans for previews"


def build_all(out_root: Path):
    b = Builder(out_root)
    (out_root / "derived").mkdir(parents=True, exist_ok=True)

    logo = Image.open(SRC_LOGO).convert("RGB")
    loading_ref = Image.open(SRC_LOADING).convert("RGB")
    mark_rgba, alpha, white_rows, red_rows, geom = extract_mark(logo)
    silhouette = extract_silhouette(alpha)
    mark_crop = crop_mark(mark_rgba, geom)
    sil_crop = crop_mark(silhouette, geom)
    bw = geom["bbox"][2] - geom["bbox"][0] + 1
    bh = geom["bbox"][3] - geom["bbox"][1] + 1
    cx, cy = geom["center"]
    rmax = geom["rmax"]

    # ---- vector traces ---------------------------------------------------- #
    white_loops = trace_contours(white_rows, logo.width, logo.height)
    red_loops = trace_contours(red_rows, logo.width, logo.height)
    sil_rows = [bytearray((int.from_bytes(a, "little") | int.from_bytes(b_, "little")).to_bytes(logo.width, "little"))
                for a, b_ in zip(white_rows, red_rows)]
    sil_loops = trace_contours(sil_rows, logo.width, logo.height)

    # logo SVG (tight viewBox in source coordinates)
    x0, y0, x1, y1 = geom["bbox"]
    vb = f"{x0} {y0} {bw} {bh}"
    logo_svg = out_root / "derived/logo/deepshu-logo.svg"
    logo_svg.parent.mkdir(parents=True, exist_ok=True)
    write_svg(
        logo_svg,
        vb,
        bw,
        bh,
        [
            (rgb_to_hex(WHITE), path_d(white_loops, lambda x, y: (x, y))),
            (rgb_to_hex(RED_PADLOCK), path_d(red_loops, lambda x, y: (x, y))),
        ],
    )
    b.rec("logo-svg", "derived/logo/deepshu-logo.svg", "logo-mark", "brand/deepshu-logo.svg (Phase 03)",
          "brand logo mark vector (tight viewBox, transparent)", "svg", bw, bh, "vector", True,
          "deterministic marching-squares trace of owner mark (white + red layers), RDP eps=1.2px; no AI redraw")

    # adaptive foreground SVG (108dp viewport, safe-zone fit)
    S = ADAPTIVE_SAFE_RADIUS_DP / rmax
    map_adaptive = lambda x, y: (ADAPTIVE_VIEWPORT_DP / 2 + S * (x - cx), ADAPTIVE_VIEWPORT_DP / 2 + S * (y - cy))
    fg_svg = out_root / "derived/launcher/adaptive/ic_launcher_foreground.svg"
    fg_svg.parent.mkdir(parents=True, exist_ok=True)
    write_svg(
        fg_svg,
        "0 0 108 108",
        108,
        108,
        [
            (rgb_to_hex(WHITE), path_d(white_loops, map_adaptive)),
            (rgb_to_hex(RED_PADLOCK), path_d(red_loops, map_adaptive)),
        ],
    )
    b.rec("adaptive-foreground-svg", "derived/launcher/adaptive/ic_launcher_foreground.svg", "logo-mark",
          "app/src/main/res/drawable/ic_launcher_foreground.xml (Phase 03)",
          "adaptive icon foreground vector (108dp viewport, 66dp safe zone)", "svg", 108, 108, "vector", True,
          f"trace of owner mark mapped into 108dp viewport; max ink radius {ADAPTIVE_SAFE_RADIUS_DP}dp of 33dp safe radius (scale {S:.5f} dp/px)")

    mono_svg = out_root / "derived/launcher/adaptive/ic_launcher_monochrome.svg"
    write_svg(
        mono_svg,
        "0 0 108 108",
        108,
        108,
        [("#FFFFFF", path_d(sil_loops, map_adaptive))],
    )
    b.rec("adaptive-monochrome-svg", "derived/launcher/adaptive/ic_launcher_monochrome.svg", "logo-mark",
          "app/src/main/res/drawable/ic_launcher_monochrome.xml (Phase 03)",
          "adaptive icon monochrome vector (single alpha mask, Android 13 themed icon)", "svg", 108, 108, "vector", True,
          "silhouette trace (white+red union mask) mapped into 108dp viewport; single #FFFFFF fill, alpha mask only")

    # notification SVG (24dp viewport, 22dp content)
    Sn = NOTIFICATION_SAFE_RADIUS_DP / rmax
    map_notif = lambda x, y: (NOTIFICATION_VIEWPORT_DP / 2 + Sn * (x - cx), NOTIFICATION_VIEWPORT_DP / 2 + Sn * (y - cy))
    notif_svg = out_root / "derived/notification/ic_notification_small.svg"
    notif_svg.parent.mkdir(parents=True, exist_ok=True)
    write_svg(notif_svg, "0 0 24 24", 24, 24, [("#FFFFFF", path_d(sil_loops, map_notif))])
    b.rec("notification-svg", "derived/notification/ic_notification_small.svg", "logo-mark",
          "app/src/main/res/drawable/ic_notification_whale.xml (Phase 03)",
          "notification small icon vector (24dp, white silhouette, alpha mask)", "svg", 24, 24, "vector", True,
          "silhouette trace mapped into 24dp viewport, max ink radius 10.5dp (1.5dp padding); single #FFFFFF fill")

    # ---- raster assets ---------------------------------------------------- #
    # logo PNG 1024 (transparent) + on-black
    tw = 960
    th = int(round(bh * tw / bw))
    logo_png = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    place_centered(logo_png, resize_rgba(mark_crop, (tw, th)), 512, 512)
    b.save_png(logo_png, "derived/logo/deepshu-logo.png")
    b.rec("logo-png", "derived/logo/deepshu-logo.png", "logo-mark", "brand/deepshu-logo.png (Phase 03)",
          "brand logo mark raster (transparent background)", "png", 1024, 1024, "RGBA", True,
          "owner mark pixels (alpha=max RGB, colour un-premultiplied), premultiplied Lanczos resize to 960px wide, centred")

    onblack = Image.new("RGBA", (1024, 1024), (INK_BLACK[0], INK_BLACK[1], INK_BLACK[2], 255))
    onblack.alpha_composite(logo_png)
    b.save_png(onblack.convert("RGB"), "derived/logo/deepshu-logo-on-black.png")
    b.rec("logo-on-black-png", "derived/logo/deepshu-logo-on-black.png", "logo-mark", "brand/deepshu-logo-on-black.png (Phase 03)",
          "brand logo mark raster on ink black", "png", 1024, 1024, "RGB", False,
          "deepshu-logo.png composited over #0B0C0F ink black")

    # adaptive foreground / monochrome PNG 432x432 (4x xxxhdpi)
    size = 432
    fg_png = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    scale_px = (ADAPTIVE_SAFE_RADIUS_DP / rmax) * (size / ADAPTIVE_VIEWPORT_DP)
    tw2 = int(round(bw * scale_px))
    th2 = int(round(bh * scale_px))
    place_centered(fg_png, resize_rgba(mark_crop, (tw2, th2)), size / 2, size / 2)
    b.save_png(fg_png, "derived/launcher/adaptive/ic_launcher_foreground.png")
    b.rec("adaptive-foreground-png", "derived/launcher/adaptive/ic_launcher_foreground.png", "logo-mark",
          "app/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.png (Phase 03 fallback)",
          "adaptive icon foreground raster (432x432 = 108dp @4x)", "png", size, size, "RGBA", True,
          f"owner mark premultiplied Lanczos resize, max ink radius {ADAPTIVE_SAFE_RADIUS_DP}dp in 108dp viewport")

    mono_png = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    place_centered(mono_png, resize_rgba(sil_crop, (tw2, th2)), size / 2, size / 2)
    mono_png = force_white(mono_png)
    b.save_png(mono_png, "derived/launcher/adaptive/ic_launcher_monochrome.png")
    b.rec("adaptive-monochrome-png", "derived/launcher/adaptive/ic_launcher_monochrome.png", "logo-mark",
          "app/src/main/res/drawable-xxxhdpi/ic_launcher_monochrome.png (Phase 03 fallback)",
          "adaptive icon monochrome raster (432x432, single white fill + alpha)", "png", size, size, "RGBA", True,
          "silhouette (white+red union alpha) premultiplied Lanczos resize, same safe-zone geometry as foreground")

    # adaptive previews: masked composites + safe-zone overlay
    def composite_icon(mask):
        bg = Image.new("RGBA", (size, size), (INK_BLACK[0], INK_BLACK[1], INK_BLACK[2], 255))
        bg.alpha_composite(fg_png)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(bg, (0, 0), mask)
        return out.convert("RGB")

    for name, mask in [
        ("circle", mask_circle(size)),
        ("squircle", mask_squircle(size)),
        ("rounded_square", mask_rounded_square(size)),
    ]:
        img = composite_icon(mask)
        b.save_png(img, f"derived/launcher/adaptive/preview/ic_launcher_adaptive_{name}.png")
        b.rec(f"adaptive-preview-{name}", f"derived/launcher/adaptive/preview/ic_launcher_adaptive_{name}.png",
              "logo-mark", "preview only", f"adaptive icon preview — {name} mask (72dp visible area)", "png", size, size, "RGB", False,
              "foreground over #0B0C0F, masked to " + name + " shape (72dp visible area of 108dp viewport)")

    # safe-zone overlay preview
    sz = size
    overlay = Image.new("RGBA", (sz, sz), (INK_BLACK[0], INK_BLACK[1], INK_BLACK[2], 255))
    overlay.alpha_composite(fg_png)
    d = ImageDraw.Draw(overlay)
    # 72dp visible circle (dashed-ish thin line), 66dp safe circle, bbox of ink
    r_vis = sz * (72 / 108) / 2
    r_safe = sz * (66 / 108) / 2
    d.ellipse((sz / 2 - r_vis, sz / 2 - r_vis, sz / 2 + r_vis, sz / 2 + r_vis), outline=(90, 220, 140, 255), width=2)
    d.ellipse((sz / 2 - r_safe, sz / 2 - r_safe, sz / 2 + r_safe, sz / 2 + r_safe), outline=(255, 200, 80, 255), width=2)
    b.save_png(overlay.convert("RGB"), "derived/launcher/adaptive/preview/ic_launcher_foreground_safezone.png")
    b.rec("adaptive-preview-safezone", "derived/launcher/adaptive/preview/ic_launcher_foreground_safezone.png",
          "logo-mark", "preview only", "adaptive foreground with 72dp visible circle (green) and 66dp safe-zone circle (amber)", "png", sz, sz, "RGB", False,
          "foreground over #0B0C0F with overlay guides")

    # legacy launcher PNGs (black square + coloured mark, 78% width)
    for dens, px in LEGACY_DENSITIES.items():
        img = Image.new("RGBA", (px, px), (INK_BLACK[0], INK_BLACK[1], INK_BLACK[2], 255))
        w_ = int(round(px * 0.78))
        h_ = int(round(bh * w_ / bw))
        place_centered(img, resize_rgba(mark_crop, (w_, h_)), px / 2, px / 2)
        rel = f"derived/launcher/legacy/mipmap-{dens}/ic_launcher.png"
        b.save_png(img.convert("RGB"), rel)
        b.rec(f"legacy-{dens}", rel, "logo-mark", f"app/src/main/res/mipmap-{dens}/ic_launcher.png (Phase 03)",
              f"legacy launcher icon {px}px ({dens})", "png", px, px, "RGB", False,
              f"#0B0C0F square + owner mark at 78% width, premultiplied Lanczos resize")

    # round launcher PNGs (black circle + mark, max radius 0.40*size)
    for dens, px in LEGACY_DENSITIES.items():
        img = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.ellipse((0, 0, px - 1, px - 1), fill=(INK_BLACK[0], INK_BLACK[1], INK_BLACK[2], 255))
        sc = (0.40 * px) / rmax
        w_ = int(round(bw * sc))
        h_ = int(round(bh * sc))
        place_centered(img, resize_rgba(mark_crop, (w_, h_)), px / 2, px / 2)
        rel = f"derived/launcher/round/mipmap-{dens}/ic_launcher_round.png"
        b.save_png(img, rel)
        b.rec(f"round-{dens}", rel, "logo-mark", f"app/src/main/res/mipmap-{dens}/ic_launcher_round.png (Phase 03)",
              f"round launcher icon {px}px ({dens})", "png", px, px, "RGBA", True,
              f"#0B0C0F circle + owner mark, max ink radius 0.40*{px}px, premultiplied Lanczos resize")

    # splash icon 512 (transparent, max radius 0.32*size)
    splash = Image.new("RGBA", (SPLASH_SIZE, SPLASH_SIZE), (0, 0, 0, 0))
    sc = (SPLASH_MAX_RADIUS_FRAC * SPLASH_SIZE) / rmax
    w_ = int(round(bw * sc))
    h_ = int(round(bh * sc))
    place_centered(splash, resize_rgba(mark_crop, (w_, h_)), SPLASH_SIZE / 2, SPLASH_SIZE / 2)
    b.save_png(splash, "derived/splash/splash_icon.png")
    b.rec("splash-icon", "derived/splash/splash_icon.png", "logo-mark",
          "app/src/main/res/drawable-nodpi/splash_icon.png (Phase 03)",
          "native splash icon (Android 12+ splash screen)", "png", SPLASH_SIZE, SPLASH_SIZE, "RGBA", True,
          f"owner mark premultiplied Lanczos resize, max ink radius {SPLASH_MAX_RADIUS_FRAC}*{SPLASH_SIZE}px (fits 192dp inner circle of 288dp splash canvas)")

    # loading mark 512 (transparent, mark only — no text; Compose draws text)
    lmark = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    w_ = 480
    h_ = int(round(bh * w_ / bw))
    place_centered(lmark, resize_rgba(mark_crop, (w_, h_)), 256, 256)
    b.save_png(lmark, "derived/loading/loading_mark.png")
    b.rec("loading-mark", "derived/loading/loading_mark.png", "logo-mark",
          "sharedUi/src/commonMain/composeResources/drawable/loading_mark.png (Phase 03)",
          "Compose loading screen mark (no text; text is drawn by Compose)", "png", 512, 512, "RGBA", True,
          "owner mark premultiplied Lanczos resize to 480px wide, transparent background, no text")

    # internal mascot mark 512 (silhouette, tinted at runtime by MascotMark)
    mascot = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    w_ = 504
    h_ = int(round(bh * w_ / bw))
    place_centered(mascot, resize_rgba(sil_crop, (w_, h_)), 256, 256)
    mascot = force_white(mascot)
    b.save_png(mascot, "derived/internal/mascot_mark.png")
    b.rec("mascot-mark", "derived/internal/mascot_mark.png", "logo-mark",
          "app/src/main/res/drawable-nodpi/mascot_mark.png + sharedUi/src/commonMain/composeResources/drawable/mascot_mark.png (Phase 03)",
          "internal mascot mark silhouette (tinted by MascotMark ColorFilter)", "png", 512, 512, "RGBA", True,
          "silhouette (white+red union alpha) premultiplied Lanczos resize to 504px wide; single white fill, alpha mask")

    # UI state marks (256px): colour mark for empty/error/connect/About,
    # white silhouette for drawer/nav/header/settings/diagnostics.
    ui_color = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    w_ = 248
    h_ = int(round(bh * w_ / bw))
    place_centered(ui_color, resize_rgba(mark_crop, (w_, h_)), 128, 128)
    b.save_png(ui_color, "derived/ui/ic_brand_mark_color.png")
    b.rec("ui-brand-mark-color", "derived/ui/ic_brand_mark_color.png", "logo-mark",
          "sharedUi composeResources drawable/ic_brand_mark_color.png (Phase 03: connect/reconnect, empty state, error state, About)",
          "UI state mark, full colour (white whale, red padlock, broken chain), transparent background",
          "png", 256, 256, "RGBA", True,
          "owner mark premultiplied Lanczos resize to 248px wide, transparent background, no text")

    ui_white = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    place_centered(ui_white, resize_rgba(sil_crop, (w_, h_)), 128, 128)
    ui_white = force_white(ui_white)
    b.save_png(ui_white, "derived/ui/ic_brand_mark_white.png")
    b.rec("ui-brand-mark-white", "derived/ui/ic_brand_mark_white.png", "logo-mark",
          "sharedUi composeResources drawable/ic_brand_mark_white.png (Phase 03: drawer, navigation, header, Settings, Diagnostics)",
          "UI state mark, white silhouette (tinted at runtime), transparent background",
          "png", 256, 256, "RGBA", True,
          "silhouette (white+red union alpha) premultiplied Lanczos resize to 248px wide; single white fill, alpha mask")

    # notification small icon PNGs (24dp at densities, white silhouette)
    for dens, px in NOTIFICATION_DENSITIES.items():
        img = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        sc = (NOTIFICATION_SAFE_RADIUS_DP / rmax) * (px / NOTIFICATION_VIEWPORT_DP)
        w_ = max(1, int(round(bw * sc)))
        h_ = max(1, int(round(bh * sc)))
        place_centered(img, resize_rgba(sil_crop, (w_, h_)), px / 2, px / 2)
        img = force_white(img)
        rel = f"derived/notification/mipmap-{dens}/ic_notification_small.png"
        b.save_png(img, rel)
        b.rec(f"notification-{dens}", rel, "logo-mark",
              f"app/src/main/res/mipmap-{dens}/ic_notification_small.png (Phase 03 fallback)",
              f"notification small icon {px}px ({dens}) — white silhouette on transparent", "png", px, px, "RGBA", True,
              "silhouette premultiplied Lanczos resize, max ink radius 10.5dp in 24dp viewport")

    # ---- loading previews ------------------------------------------------- #
    build_loading_previews(b, mark_crop, bw, bh, loading_ref)

    # ---- contact sheet ---------------------------------------------------- #
    build_contact_sheet(b, logo, loading_ref, fg_png, mono_png, mark_crop, sil_crop, bw, bh)

    return b, geom


# --------------------------------------------------------------------------- #
# loading screen previews
# --------------------------------------------------------------------------- #
def fit_font_size(text, target_h, font_path, lo=6, hi=600):
    best = lo
    for _ in range(40):
        mid = (lo + hi) // 2
        f = ImageFont.truetype(font_path, mid)
        bb = f.getbbox(text)
        h = bb[3] - bb[1]
        if h < target_h:
            lo = mid
            best = mid
        else:
            hi = mid
    return best


def fit_metric_size(probe, target_h, font_path, lo=6, hi=600):
    """Fit font size so the rendered height of a single reference glyph matches."""
    best = lo
    for _ in range(40):
        mid = (lo + hi) // 2
        f = ImageFont.truetype(font_path, mid)
        bb = f.getbbox(probe)
        h = bb[3] - bb[1]
        if h < target_h:
            lo = mid
            best = mid
        else:
            hi = mid
    return best


def measure_mixed(reg_path, bold_path, size, t1, t2):
    f1 = ImageFont.truetype(reg_path, size)
    f2 = ImageFont.truetype(bold_path, size)
    w1 = f1.getlength(t1)
    w2 = f2.getlength(t2)
    bb1 = f1.getbbox(t1)
    bb2 = f2.getbbox(t2)
    return w1 + w2, max(bb1[3], bb2[3]) - min(bb1[1], bb2[1])


def render_loading(width, height, scale, offset, mark_crop, bw, bh, bg=INK_BLACK):
    """Render loading screen using reference layout scaled by `scale` and shifted by `offset`."""
    img = Image.new("RGB", (width, height), bg)
    # mark
    mw = int(round((REF["mark"][2] - REF["mark"][0] + 1) * scale))
    mh = int(round((REF["mark"][3] - REF["mark"][1] + 1) * scale))
    mark = resize_rgba(mark_crop, (mw, mh))
    mx = int(round((REF["mark"][0] + REF["mark"][2] + 1) / 2 * scale - mw / 2))
    my = int(round(REF["mark"][1] * scale + offset))
    img.paste(mark, (mx, my), mark)

    d = ImageDraw.Draw(img)
    # DeepSHU: Deep regular + SHU bold, same baseline; size fitted to the
    # reference cap height ('D'/'S').
    size_ds = fit_metric_size("D", int(round(REF["deepshu_cap_height"] * scale)), FONT_REGULAR)
    w_ds, _ = measure_mixed(FONT_REGULAR, FONT_BOLD, size_ds, LOADING_TEXT["wordmark_regular"], LOADING_TEXT["wordmark_bold"])
    f_reg = ImageFont.truetype(FONT_REGULAR, size_ds)
    f_bold = ImageFont.truetype(FONT_BOLD, size_ds)
    x = (width - w_ds) / 2.0
    y = REF["deepshu_baseline"] * scale + offset
    d.text((x, y), LOADING_TEXT["wordmark_regular"], font=f_reg, fill=WHITE, anchor="ls")
    d.text((x + f_reg.getlength(LOADING_TEXT["wordmark_regular"]), y), LOADING_TEXT["wordmark_bold"], font=f_bold, fill=WHITE, anchor="ls")

    # deepseek / uncensored: each line fitted to its own reference ascender
    # height ('d'), because the owner reference uses two different sizes.
    size_l1 = fit_metric_size("d", int(round(REF["deepseek_ascender"] * scale)), FONT_REGULAR)
    f2 = ImageFont.truetype(FONT_REGULAR, size_l1)
    d.text((width / 2.0, REF["deepseek_baseline"] * scale + offset), LOADING_TEXT["line1"], font=f2, fill=WHITE, anchor="ms")
    size_l2 = fit_metric_size("d", int(round(REF["uncensored_ascender"] * scale)), FONT_REGULAR)
    f2b = ImageFont.truetype(FONT_REGULAR, size_l2)
    d.text((width / 2.0, REF["uncensored_baseline"] * scale + offset), LOADING_TEXT["line2"], font=f2b, fill=RED_TEXT, anchor="ms")

    # tagline: fitted to reference cap height ('Y')
    size_tg = fit_metric_size("Y", int(round(REF["tagline_cap_height"] * scale)), FONT_REGULAR)
    f3 = ImageFont.truetype(FONT_REGULAR, size_tg)
    d.text((width / 2.0, REF["tagline_baseline"] * scale + offset), LOADING_TEXT["tagline"], font=f3, fill=GRAY_TEXT, anchor="ms")
    return img


def build_loading_previews(b: Builder, mark_crop, bw, bh, loading_ref):
    # 2048x2048 render at exact reference coordinates (fidelity comparison)
    ref_render = render_loading(2048, 2048, 1.0, 0.0, mark_crop, bw, bh)
    b.save_png(ref_render, "derived/loading/previews/loading_reference_layout_2048.png")
    b.rec("loading-reference-layout", "derived/loading/previews/loading_reference_layout_2048.png", "loading-reference",
          "preview only", "loading screen rendered at owner reference coordinates (2048x2048)", "png", 2048, 2048, "RGB", False,
          "owner layout fractions, Liberation Sans, exact owner text/colors, #0B0C0F background")

    # side-by-side reference vs render
    sheet = Image.new("RGB", (2048 * 2 + 60, 2048 + 120), (24, 24, 28))
    sheet.paste(loading_ref, (20, 80))
    sheet.paste(ref_render, (2048 + 40, 80))
    d = ImageDraw.Draw(sheet)
    f = ImageFont.truetype(FONT_BOLD, 44)
    d.text((20, 18), "OWNER REFERENCE (2048x2048)", font=f, fill=(230, 230, 230))
    d.text((2048 + 40, 18), "PHASE 02 RENDER (2048x2048, reference layout)", font=f, fill=(230, 230, 230))
    b.save_png(sheet, "derived/preview/loading-reference-vs-render.png")
    b.rec("preview-loading-compare", "derived/preview/loading-reference-vs-render.png", "loading-reference",
          "preview only", "side-by-side owner reference vs Phase 02 render", "png", sheet.width, sheet.height, "RGB", False,
          "reference and render side by side")

    # phone previews (width-scaled, block vertically centred)
    for w, h in [(720, 1280), (1080, 1920), (1080, 2400), (1440, 3200)]:
        scale = w / 2048.0
        block_h = (REF["block_bottom"] - REF["block_top"]) * scale
        offset = (h - block_h) / 2.0 - REF["block_top"] * scale
        img = render_loading(w, h, scale, offset, mark_crop, bw, bh)
        rel = f"derived/loading/previews/loading_{w}x{h}.png"
        b.save_png(img, rel)
        b.rec(f"loading-preview-{w}x{h}", rel, "loading-reference", "preview only",
              f"loading screen preview {w}x{h}", "png", w, h, "RGB", False,
              "reference layout width-scaled, block vertically centred, Liberation Sans, owner text/colors")


# --------------------------------------------------------------------------- #
# contact sheet
# --------------------------------------------------------------------------- #
def build_contact_sheet(b: Builder, logo, loading_ref, fg_png, mono_png, mark_crop, sil_crop, bw, bh):
    W, H = 2400, 3560
    sheet = Image.new("RGB", (W, H), (16, 17, 20))
    d = ImageDraw.Draw(sheet)
    f_title = ImageFont.truetype(FONT_BOLD, 54)
    f_sec = ImageFont.truetype(FONT_BOLD, 34)
    f_lbl = ImageFont.truetype(FONT_REGULAR, 24)
    f_small = ImageFont.truetype(FONT_REGULAR, 20)
    y = 30
    d.text((40, y), "DeepSHU Branding v1.1 — Phase 02 canonical derived assets", font=f_title, fill=(240, 240, 240))
    y += 80

    def section(title):
        nonlocal y
        d.text((40, y), title, font=f_sec, fill=(255, 200, 80))
        y += 52

    tile_rects = []

    def tile(img, x, ty, box_w, box_h, label, sub=""):
        im = img.copy()
        im.thumbnail((box_w, box_h), Image.LANCZOS)
        # checker-ish dark tile
        tx = x + (box_w - im.width) // 2
        tyy = ty + (box_h - im.height) // 2
        if im.mode == "RGBA":
            sheet.paste(im, (tx, tyy), im)
        else:
            sheet.paste(im, (tx, tyy))
        d.text((x, ty + box_h + 8), label, font=f_lbl, fill=(220, 220, 220))
        if sub:
            d.text((x, ty + box_h + 38), sub, font=f_small, fill=(150, 150, 155))
        tile_rects.append({"label": label, "sub": sub, "x": tx, "y": tyy, "w": im.width, "h": im.height})

    # --- row 1: sources + logo ---
    section("1. Source assets (owner, read-only) and canonical logo")
    ty = y
    tile(logo.resize((512, 512), Image.LANCZOS), 40, ty, 520, 520, "source logo (2048²)", "sha 83d167c6…259e")
    tile(loading_ref.resize((512, 512), Image.LANCZOS), 600, ty, 520, 520, "source loading reference", "sha 690a69a4…501d")
    logo_svg_img = rasterize_svg((b.out_root / "derived/logo/deepshu-logo.svg").read_text(), 512, bg_rgb=(16, 17, 20))
    tile(logo_svg_img, 1160, ty, 520, 520, "deepshu-logo.svg (traced)", "vector, tight viewBox")
    logo_png = Image.open(b.out_root / "derived/logo/deepshu-logo-on-black.png")
    tile(logo_png.resize((512, 512), Image.LANCZOS), 1720, ty, 520, 520, "deepshu-logo-on-black.png", "1024², #0B0C0F")
    y += 520 + 80

    # --- row 2: adaptive ---
    section("2. Adaptive launcher (108dp viewport, 66dp safe zone, 72dp visible mask)")
    ty = y
    tile(Image.open(b.out_root / "derived/launcher/adaptive/preview/ic_launcher_foreground_safezone.png"),
         40, ty, 432, 432, "foreground + guides", "green 72dp visible, amber 66dp safe")
    tile(Image.open(b.out_root / "derived/launcher/adaptive/preview/ic_launcher_adaptive_circle.png"),
         510, ty, 432, 432, "circle mask", "72dp")
    tile(Image.open(b.out_root / "derived/launcher/adaptive/preview/ic_launcher_adaptive_squircle.png"),
         980, ty, 432, 432, "squircle mask", "superellipse n=5")
    tile(Image.open(b.out_root / "derived/launcher/adaptive/preview/ic_launcher_adaptive_rounded_square.png"),
         1450, ty, 432, 432, "rounded-square mask", "r=16dp")
    tile(mono_png, 1920, ty, 432, 432, "monochrome (silhouette)", "alpha mask, 432²")
    y += 432 + 80

    # --- row 3: legacy + round + notification ---
    section("3. Legacy launcher (48–192px), round icon, notification small icon")
    ty = y
    x = 40
    for dens, px in LEGACY_DENSITIES.items():
        im = Image.open(b.out_root / f"derived/launcher/legacy/mipmap-{dens}/ic_launcher.png")
        tile(im, x, ty, 180, 180, f"{dens} {px}px", "legacy")
        x += 200
    for dens in ["mdpi", "xxxhdpi"]:
        im = Image.open(b.out_root / f"derived/launcher/round/mipmap-{dens}/ic_launcher_round.png")
        tile(im, x, ty, 180, 180, f"round {dens}", f"{LEGACY_DENSITIES[dens]}px")
        x += 200
    x += 20
    for dens in ["mdpi", "xxxhdpi"]:
        im = Image.open(b.out_root / f"derived/notification/mipmap-{dens}/ic_notification_small.png")
        # show on dark tile, scaled up
        tile(im, x, ty, 180, 180, f"notif {dens}", f"{NOTIFICATION_DENSITIES[dens]}px")
        x += 200
    y += 180 + 80

    # --- row 4: splash / loading mark / mascot / UI marks ---
    section("4. Splash icon, loading mark, mascot silhouette, UI state marks")
    ty = y
    tile(Image.open(b.out_root / "derived/splash/splash_icon.png"), 40, ty, 300, 300, "splash_icon.png", "512², max r 0.32")
    tile(Image.open(b.out_root / "derived/loading/loading_mark.png"), 400, ty, 300, 300, "loading_mark.png", "512², no text")
    tile(Image.open(b.out_root / "derived/internal/mascot_mark.png"), 760, ty, 300, 300, "mascot_mark.png", "512² silhouette")
    tile(Image.open(b.out_root / "derived/launcher/adaptive/ic_launcher_foreground.png"), 1120, ty, 300, 300,
         "ic_launcher_foreground.png", "432² RGBA")
    tile(Image.open(b.out_root / "derived/ui/ic_brand_mark_color.png"), 1480, ty, 300, 300,
         "ic_brand_mark_color.png", "256² UI state")
    tile(Image.open(b.out_root / "derived/ui/ic_brand_mark_white.png"), 1840, ty, 300, 300,
         "ic_brand_mark_white.png", "256² UI silhouette")
    y += 300 + 80

    # --- row 5: loading previews ---
    section("5. Loading screen previews (reference layout, width-scaled, block centred)")
    ty = y
    x = 40
    for w, h in [(720, 1280), (1080, 1920), (1080, 2400), (1440, 3200)]:
        im = Image.open(b.out_root / f"derived/loading/previews/loading_{w}x{h}.png")
        tile(im, x, ty, 400, 620, f"{w}×{h}", "preview")
        x += 430
    y += 620 + 80

    # --- row 6: reference vs render ---
    section("6. Loading reference fidelity — owner reference vs Phase 02 render")
    ty = y
    cmp_img = Image.open(b.out_root / "derived/preview/loading-reference-vs-render.png")
    tile(cmp_img, 40, ty, 2320, 560, "loading-reference-vs-render.png", "left: owner reference; right: Phase 02 render at reference coordinates")

    sheet.save(b.out_root / "derived/preview/contact-sheet.png", format="PNG", optimize=False)
    (b.out_root / "derived/preview/contact-sheet-layout.json").write_text(
        json.dumps({"sheet": [sheet.width, sheet.height], "tiles": tile_rects}, indent=2) + "\n",
        encoding="utf-8")
    b.rec("preview-contact-sheet", "derived/preview/contact-sheet.png", "logo-mark", "preview only",
          "contact sheet of all Phase 02 derived assets", "png", sheet.width, sheet.height, "RGB", False,
          "composed from generated assets; Liberation Sans labels")
    b.rec("preview-contact-sheet-layout", "derived/preview/contact-sheet-layout.json", "logo-mark", "preview only",
          "tile geometry of the contact sheet (used by the visual QA probe)", "json", 0, 0, "json", False,
          "written by the generator alongside the contact sheet")


# --------------------------------------------------------------------------- #
# manifest + checksums
# --------------------------------------------------------------------------- #
def update_manifest(out_root: Path, records, geom):
    manifest_path = out_root / "branding-manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.exists() else {}
    # preserve Phase 01 fields, update statuses and add derived records
    manifest["schema"] = "deepshu-branding-manifest/1"
    manifest["branding_version"] = "1.1"
    manifest["phase"] = "02"
    manifest.setdefault("created_utc", "2026-12-25T05:45:00Z")
    manifest["updated_utc"] = "2026-12-25T09:00:00Z"
    manifest["colors"] = {
        "ink_black": rgb_to_hex(INK_BLACK),
        "white": rgb_to_hex(WHITE),
        "red_padlock": rgb_to_hex(RED_PADLOCK),
        "red_text": rgb_to_hex(RED_TEXT),
        "tagline_gray": rgb_to_hex(GRAY_TEXT),
    }
    manifest["reference"]["measurements_2048"] = {
        "mark_bbox": list(REF["mark"]),
        "mark_width_fraction": round((REF["mark"][2] - REF["mark"][0] + 1) / 2048.0, 4),
        "deepshu_cap_top": REF["deepshu_cap_top"],
        "deepshu_baseline": REF["deepshu_baseline"],
        "deepseek_top": REF["deepseek_top"],
        "deepseek_baseline": REF["deepseek_baseline"],
        "uncensored_top": REF["uncensored_top"],
        "uncensored_baseline": REF["uncensored_baseline"],
        "tagline_top": REF["tagline_top"],
        "tagline_baseline": REF["tagline_baseline"],
        "background": "#000000 (reference) / #0B0C0F (app ink black used in previews)",
        "text_top_to_bottom": ["DeepSHU (Deep regular, SHU bold)", "deepseek (white)", "uncensored (red)", "tagline (gray)"],
    }
    # mark derived entries in source assets as generated
    for asset in manifest.get("assets", []):
        for d in asset.get("derived", []):
            d["status"] = "generated-phase-02"
    manifest["source_geometry"] = {
        "bbox": list(geom["bbox"]),
        "center": [geom["center"][0], geom["center"][1]],
        "rmax_px": round(geom["rmax"], 2),
        "source_size": list(geom["size"]),
    }
    manifest["generation"] = {
        "script": "scripts/branding/generate_assets_v1_1.py",
        "verifier": "scripts/branding/verify_assets_v1_1.py",
        "python": sys.version.split()[0],
        "pillow": Image.__version__,
        "preview_fonts": ["LiberationSans-Regular.ttf", "LiberationSans-Bold.ttf"],
        "deterministic": True,
        "notes": "no timestamps or randomness; re-running produces byte-identical derived assets, manifest and SHA256SUMS",
    }
    manifest["derived_assets"] = records
    text = json.dumps(manifest, indent=2, ensure_ascii=False, sort_keys=False) + "\n"
    manifest_path.write_text(text, encoding="utf-8")
    return manifest_path


def write_checksums(out_root: Path):
    entries = []
    for p in sorted(out_root.rglob("*")):
        if not p.is_file():
            continue
        rel = p.relative_to(out_root).as_posix()
        if rel == "SHA256SUMS":
            continue
        if rel.startswith("derived/") or rel.startswith("source/") or rel == "branding-manifest.json":
            entries.append((rel, sha256_file(p)))
    lines = [f"{h}  {rel}" for rel, h in entries]
    (out_root / "SHA256SUMS").write_text("\n".join(lines) + "\n", encoding="utf-8")
    return len(entries)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out-root", default=str(BRAND), help="output root (default brand/v1.1)")
    args = ap.parse_args()
    out_root = Path(args.out_root)

    # source integrity guard: refuse to run if owner assets changed
    if sha256_file(SRC_LOGO) != SRC_LOGO_SHA:
        raise SystemExit("ABORT: owner logo sha256 mismatch (source asset must stay unchanged)")
    if sha256_file(SRC_LOADING) != SRC_LOADING_SHA:
        raise SystemExit("ABORT: owner loading reference sha256 mismatch (source asset must stay unchanged)")

    b, geom = build_all(out_root)
    manifest_path = update_manifest(out_root, b.records, geom)
    n = write_checksums(out_root)
    print(f"generated {len(b.records)} derived assets -> {out_root}")
    print(f"manifest: {manifest_path} ({manifest_path.stat().st_size} bytes)")
    print(f"checksums: {n} entries")


if __name__ == "__main__":
    main()
