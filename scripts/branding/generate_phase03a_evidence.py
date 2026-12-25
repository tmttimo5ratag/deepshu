#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 03A evidence renderer (deterministic).

Renders the Phase 03A evidence sheets from the canonical Phase 02 derived assets:

  * docs/branding/phase03a_before_after.png        — legacy blue whale | AFTER dark theme | AFTER light theme
  * docs/branding/phase03a_full_color_contact_sheet.png  — every full-colour asset (red padlock required)
  * docs/branding/phase03a_monochrome_contact_sheet.png  — every monochrome / silhouette asset (red not applicable)

All three sheets are ASSET-LEVEL COMPOSITES rendered with Pillow from the canonical PNG/JPEG files;
they are not application screenshots. Dark theme = the mark drawn on the brand ink background
(#0B0C0F); light theme = the same mark drawn on the ink plate that `BrandMark` paints behind it in
the light colour scheme (see sharedUi/.../MascotMark.kt).

Layout constants live here so the verifier (verify_color_fidelity_v1_1.py) can recompute
the exact tile rectangles and validate the padlock region inside each tile.

Usage: python3 scripts/branding/generate_phase03a_evidence.py
"""
from __future__ import annotations

import io
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
DERIVED = ROOT / "brand" / "v1.1" / "derived"
OUT = ROOT / "docs" / "branding"

BG = (11, 12, 15)          # ink black #0B0C0F
PAPER = (247, 246, 242)    # light-scheme bgBase #F7F6F2
INK = (232, 234, 238)
DIM = (150, 156, 168)
RED = (253, 40, 48)
AMBER = (240, 178, 60)
GREEN = (120, 220, 150)

TILE = 512
GAP = 24
PAD = 28
TITLE_H = 64
LABEL_H = 44
CAPTION_H = 40

SHEET_TILE = 300
SHEET_GAP_X = 16
SHEET_GAP_Y = 22
SHEET_LABEL_H = 54
SHEET_COLS = 5

DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]

# Full-colour assets: the red padlock is mandatory on every one of these.
FULL_COLOR_ASSETS: list[tuple[str, str]] = [
    ("logo/deepshu-logo-on-black.png", "logo/deepshu-logo-on-black.png"),
    ("logo/deepshu-logo.png", "logo/deepshu-logo.png"),
    ("ui/ic_brand_mark_color.png", "ui/ic_brand_mark_color.png"),
    ("loading/loading_mark.png", "loading/loading_mark.png"),
    ("splash/splash_icon.png", "splash/splash_icon.png"),
    ("launcher/adaptive/ic_launcher_foreground.png", "launcher/adaptive/ic_launcher_foreground.png"),
]
for _d in DENSITIES:
    FULL_COLOR_ASSETS.append((f"launcher/legacy/mipmap-{_d}/ic_launcher.png", f"launcher/legacy/mipmap-{_d}/ic_launcher.png"))
for _d in DENSITIES:
    FULL_COLOR_ASSETS.append((f"launcher/round/mipmap-{_d}/ic_launcher_round.png", f"launcher/round/mipmap-{_d}/ic_launcher_round.png"))
FULL_COLOR_ASSETS.append(("loading/previews/loading_1080x2400.png", "loading/previews/loading_1080x2400.png"))
FULL_COLOR_ASSETS.append(("loading/previews/loading_reference_layout_2048.png", "loading/previews/loading_reference_layout_2048.png"))

# Monochrome / silhouette assets: red is not applicable (Android themed icon, notification small icon,
# runtime-tinted silhouette variants defined by the Phase 02 manifest).
MONO_ASSETS: list[tuple[str, str]] = [
    ("launcher/adaptive/ic_launcher_monochrome.png", "launcher/adaptive/ic_launcher_monochrome.png"),
    ("internal/mascot_mark.png", "internal/mascot_mark.png"),
    ("ui/ic_brand_mark_white.png", "ui/ic_brand_mark_white.png"),
]
for _d in DENSITIES:
    MONO_ASSETS.append((f"notification/mipmap-{_d}/ic_notification_small.png", f"notification/mipmap-{_d}/ic_notification_small.png"))


def _font(size: int) -> ImageFont.ImageFont:
    try:
        return ImageFont.load_default(size=size)
    except TypeError:  # very old Pillow
        return ImageFont.load_default()


def _load(rel: str) -> Image.Image:
    return Image.open(DERIVED / rel).convert("RGBA")


def _is_red(r: int, g: int, b: int, a: int) -> bool:
    return a > 32 and r > 150 and g < 120 and b < 120


def _is_white(r: int, g: int, b: int, a: int) -> bool:
    return a > 32 and r > 150 and g > 150 and b > 150


def padlock_stats(img: Image.Image) -> dict:
    """Locate the red padlock and measure its colour fidelity.

    The padlock is the pair of largest connected red components (body + shackle). Detection runs on a
    <=512 px copy; the colour statistics are then taken from the full-resolution pixels inside the
    padlock bounding box, so the numbers are exact for the asset as shipped.
    """
    from collections import deque

    w, h = img.size
    scale = min(1.0, 512.0 / max(w, h))
    small = img.resize((max(1, round(w * scale)), max(1, round(h * scale))), Image.NEAREST) if scale < 1.0 else img
    sw, sh = small.size
    spx = small.load()
    mask = [[False] * sw for _ in range(sh)]
    for y in range(sh):
        for x in range(sw):
            r, g, b, a = spx[x, y]
            if _is_red(r, g, b, a):
                mask[y][x] = True
    seen = [[False] * sw for _ in range(sh)]
    comps: list[dict] = []
    for y in range(sh):
        for x in range(sw):
            if mask[y][x] and not seen[y][x]:
                q = deque([(x, y)])
                seen[y][x] = True
                xs: list[int] = []
                ys: list[int] = []
                while q:
                    cx, cy = q.popleft()
                    xs.append(cx)
                    ys.append(cy)
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = cx + dx, cy + dy
                        if 0 <= nx < sw and 0 <= ny < sh and mask[ny][nx] and not seen[ny][nx]:
                            seen[ny][nx] = True
                            q.append((nx, ny))
                comps.append({"area": len(xs), "bbox": (min(xs), min(ys), max(xs), max(ys))})
    comps.sort(key=lambda c: -c["area"])
    red_total = sum(c["area"] for c in comps)
    if not comps:
        return {"red_px": 0, "padlock_red_px": 0, "padlock_red_frac": 0.0, "padlock_mean_rgb": None,
                "padlock_bbox": None, "padlock_holes_px": 0, "components": 0, "red_total_px": 0}
    body = comps[0]
    bx0, by0, bx1, by1 = body["bbox"]
    mx, my = (bx1 - bx0) * 0.25, (by1 - by0) * 0.25
    top = [body] + [
        c for c in comps[1:]
        if c["bbox"][0] <= bx1 + mx and c["bbox"][2] >= bx0 - mx
        and c["bbox"][1] <= by1 + my and c["bbox"][3] >= by0 - my
    ]
    bx0 = min(c["bbox"][0] for c in top) / scale
    by0 = min(c["bbox"][1] for c in top) / scale
    bx1 = max(c["bbox"][2] for c in top) / scale
    by1 = max(c["bbox"][3] for c in top) / scale
    x0, y0 = max(0, int(bx0) - 2), max(0, int(by0) - 2)
    x1, y1 = min(w - 1, int(bx1) + 2), min(h - 1, int(by1) + 2)
    px = img.load()
    red_n = white_n = 0
    rsum = gsum = bsum = 0
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            r, g, b, a = px[x, y]
            if _is_red(r, g, b, a):
                red_n += 1
                rsum += r
                gsum += g
                bsum += b
            elif _is_white(r, g, b, a):
                white_n += 1
    frac = red_n / (red_n + white_n) if (red_n + white_n) else 0.0
    mean = (round(rsum / red_n), round(gsum / red_n), round(bsum / red_n)) if red_n else None
    return {
        "red_px": red_total,
        "padlock_red_px": red_n,
        "padlock_red_frac": round(frac, 4),
        "padlock_mean_rgb": mean,
        "padlock_bbox": [x0, y0, x1, y1],
        "components": len(comps),
        "red_total_px": red_total,
    }


def _plate_mark(mark: Image.Image, box: int) -> Image.Image:
    """Light-theme presentation: the canonical mark on the ink plate `BrandMark` paints (0.82 inset)."""
    tile = Image.new("RGBA", (box, box), PAPER + (255,))
    plate = Image.new("RGBA", (box, box), (0, 0, 0, 0))
    d = ImageDraw.Draw(plate)
    d.rounded_rectangle([0, 0, box - 1, box - 1], radius=round(box * 0.22), fill=BG + (255,))
    tile.alpha_composite(plate)
    inner = _fit(mark, round(box * 0.82))
    tile.alpha_composite(inner, ((box - inner.width) // 2, (box - inner.height) // 2))
    return tile


def _legacy_before() -> Image.Image:
    """Legacy (pre-branding) blue whale mark, read from the Phase 02 baseline commit."""
    res = subprocess.run(
        ["git", "show", "21183c3c:app/src/main/res/drawable-nodpi/mascot_mark.png"],
        cwd=ROOT, capture_output=True, check=True,
    )
    return Image.open(io.BytesIO(res.stdout)).convert("RGBA")


def _fit(img: Image.Image, box: int) -> Image.Image:
    """Scale to fit inside box x box (never crop, never stretch), premultiplied Lanczos."""
    w, h = img.size
    s = min(box / w, box / h)
    nw, nh = max(1, round(w * s)), max(1, round(h * s))
    return img.resize((nw, nh), Image.LANCZOS)


def _paste_center(canvas: Image.Image, img: Image.Image, rect: tuple[int, int, int, int]) -> None:
    x, y, w, h = rect
    canvas.paste(img, (x + (w - img.width) // 2, y + (h - img.height) // 2), img)


def _text(draw: ImageDraw.ImageDraw, xy: tuple[int, int], s: str, size: int, fill=INK) -> None:
    draw.text(xy, s, font=_font(size), fill=fill)


def build_before_after() -> tuple[Image.Image, list[dict]]:
    """Three panels: BEFORE legacy | AFTER dark theme | AFTER light theme (asset-level composite)."""
    width = PAD * 2 + TILE * 3 + GAP * 2
    height = TITLE_H + LABEL_H + TILE + CAPTION_H + PAD
    canvas = Image.new("RGB", (width, height), BG)
    draw = ImageDraw.Draw(canvas)
    _text(draw, (PAD, 16), "DeepSHU Branding v1.1 — Phase 03A  before / after (asset-level composite, not a screenshot)", 24, INK)

    mark = _load("ui/ic_brand_mark_color.png")

    def _dark(box: int) -> Image.Image:
        tile = Image.new("RGBA", (box, box), BG + (255,))
        inner = _fit(_load("logo/deepshu-logo-on-black.png"), box)
        tile.alpha_composite(inner, ((box - inner.width) // 2, (box - inner.height) // 2))
        return tile

    def _legacy(box: int) -> Image.Image:
        tile = Image.new("RGBA", (box, box), BG + (255,))
        inner = _fit(_legacy_before(), box)
        tile.alpha_composite(inner, ((box - inner.width) // 2, (box - inner.height) // 2))
        return tile

    panels = [
        ("BEFORE — legacy blue whale (21183c3c)", _legacy, "before_legacy",
         "legacy mark: blue whale, no padlock", DIM),
        ("AFTER — dark theme (BrandMark, untinted)", _dark, "after_dark",
         "white whale, broken chain, RED padlock on ink #0B0C0F", GREEN),
        ("AFTER — light theme (BrandMark: ink plate)", lambda box: _plate_mark(mark, box), "after_light",
         "same mark on the ink plate — padlock stays red", GREEN),
    ]
    tiles: list[dict] = []
    for i, (label, render, kind, caption, colour) in enumerate(panels):
        x = PAD + i * (TILE + GAP)
        _text(draw, (x, TITLE_H + 8), label, 19, colour)
        rect = (x, TITLE_H + LABEL_H, TILE, TILE)
        draw.rectangle([rect[0] - 1, rect[1] - 1, rect[0] + TILE, rect[1] + TILE], outline=(40, 44, 52))
        canvas.paste(render(TILE), (rect[0], rect[1]))
        _text(draw, (x, TITLE_H + LABEL_H + TILE + 10), caption, 17, DIM)
        tiles.append({"label": label, "kind": kind, "rect": list(rect)})
    return canvas, tiles


def _sheet(assets: list[tuple[str, str]], title: str, subtitle: str, kind: str,
           cols: int = SHEET_COLS) -> tuple[Image.Image, list[dict]]:
    rows = (len(assets) + cols - 1) // cols
    width = PAD * 2 + cols * SHEET_TILE + (cols - 1) * SHEET_GAP_X
    height = TITLE_H + 28 + rows * (SHEET_TILE + SHEET_LABEL_H + SHEET_GAP_Y) + CAPTION_H + PAD
    canvas = Image.new("RGB", (width, height), BG)
    draw = ImageDraw.Draw(canvas)
    _text(draw, (PAD, 14), title, 24, INK)
    _text(draw, (PAD, 44), subtitle, 16, DIM)
    tiles: list[dict] = []
    for i, (label, rel) in enumerate(assets):
        r, c = divmod(i, cols)
        x = PAD + c * (SHEET_TILE + SHEET_GAP_X)
        y = TITLE_H + 28 + r * (SHEET_TILE + SHEET_LABEL_H + SHEET_GAP_Y)
        rect = (x, y, SHEET_TILE, SHEET_TILE)
        draw.rectangle([x - 1, y - 1, x + SHEET_TILE, y + SHEET_TILE], outline=(40, 44, 52))
        _paste_center(canvas, _fit(_load(rel), SHEET_TILE), rect)
        short = label.replace("launcher/", "").replace("mipmap-", "")
        _text(draw, (x, y + SHEET_TILE + 6), short, 14, INK)
        _text(draw, (x, y + SHEET_TILE + 24), f"{_load(rel).width}px", 13, DIM)
        st = padlock_stats(_load(rel))
        if kind == "full_color":
            stat = f"padlock red {st['padlock_red_frac'] * 100:.0f}%  rgb{st['padlock_mean_rgb']}"
            stat_colour = GREEN if st["padlock_red_frac"] >= 0.8 else AMBER
        else:
            stat = f"red px {st['red_px']} (n/a)"
            stat_colour = DIM
        _text(draw, (x, y + SHEET_TILE + 40), stat, 12, stat_colour)
        tiles.append({"label": label, "kind": kind, "rect": list(rect), "asset": rel})
    return canvas, tiles


def build_full_color_contact_sheet() -> tuple[Image.Image, list[dict]]:
    return _sheet(
        FULL_COLOR_ASSETS,
        "DeepSHU Branding v1.1 — Phase 03A  FULL-COLOUR contact sheet",
        "Red padlock required on every tile (canonical asset: deepshu-logo-on-black.png). Asset-level composite (PIL), not an application screenshot.",
        "full_color",
    )


def build_monochrome_contact_sheet() -> tuple[Image.Image, list[dict]]:
    return _sheet(
        MONO_ASSETS,
        "DeepSHU Branding v1.1 — Phase 03A  MONOCHROME / SILHOUETTE contact sheet",
        "Red NOT applicable: Android themed icon, notification small icon, and the Phase 02 silhouette assets (mascot_mark, ic_brand_mark_white — unused by BrandMark after Phase 03A). Asset-level composite (PIL), not an application screenshot.",
        "monochrome",
        cols=4,
    )


def png_bytes(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=False)
    return buf.getvalue()


TARGETS = {
    "phase03a_before_after.png": build_before_after,
    "phase03a_full_color_contact_sheet.png": build_full_color_contact_sheet,
    "phase03a_monochrome_contact_sheet.png": build_monochrome_contact_sheet,
}


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    for name, fn in TARGETS.items():
        img, tiles = fn()
        data = png_bytes(img)
        (OUT / name).write_bytes(data)
        print(f"wrote docs/branding/{name}  {img.width}x{img.height}  {len(data)} bytes  tiles={len(tiles)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
