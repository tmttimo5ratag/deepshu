#!/usr/bin/env python3
"""Diagnostic probe (NOT an acceptance gate) for Phase 02 visual QA.

Measures layout metrics of the generated loading-screen previews so the visual
QA document can cite numbers instead of impressions:
  - ink bands (y ranges) and their order
  - per-band horizontal centering error
  - gaps between bands (no overlap)
  - margins to screen edges
  - colour composition (white / red / gray / background)
  - mark aspect ratio vs owner source aspect ratio (no stretching)
Prints a JSON report to stdout. Exit 0 always (diagnostic).
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import generate_assets_v1_1 as gen  # noqa: E402

ROOT = HERE.parents[1]
BRAND = ROOT / "brand" / "v1.1"


def bands(img):
    w, h = img.size
    px = img.load()
    rows = []
    for y in range(h):
        c = 0
        for x in range(w):
            r, g, b = px[x, y]
            if max(r, g, b) > 40:
                c += 1
        rows.append(c)
    out = []
    start = None
    for y, c in enumerate(rows):
        if c > 2 and start is None:
            start = y
        elif c <= 2 and start is not None:
            out.append((start, y - 1))
            start = None
    if start is not None:
        out.append((start, h - 1))
    return [b for b in out if b[1] - b[0] > 3]


def band_x(img, y0, y1):
    w, h = img.size
    px = img.load()
    xmin, xmax = w, -1
    for y in range(y0, y1 + 1):
        for x in range(w):
            if max(px[x, y]) > 40:
                if x < xmin:
                    xmin = x
                if x > xmax:
                    xmax = x
    return xmin, xmax


def colours(img):
    w, h = img.size
    px = img.load()
    c = {"white": 0, "red": 0, "gray": 0, "bg": 0, "other": 0}
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            r, g, b = px[x, y]
            if r > 240 and g > 240 and b > 240:
                c["white"] += 1
            elif r > 200 and g < 90 and b < 90:
                c["red"] += 1
            elif 100 < r < 200 and abs(r - g) < 14 and abs(g - b) < 14:
                c["gray"] += 1
            elif r < 30 and g < 30 and b < 30:
                c["bg"] += 1
            else:
                c["other"] += 1
    return c


def report(path: Path):
    img = Image.open(path).convert("RGB")
    w, h = img.size
    bs = bands(img)
    rows = []
    for y0, y1 in bs:
        x0, x1 = band_x(img, y0, y1)
        rows.append({
            "y": [y0, y1],
            "height": y1 - y0 + 1,
            "x": [x0, x1],
            "center_err_px": round((x0 + x1) / 2 - w / 2, 1),
            "width_frac": round((x1 - x0 + 1) / w, 3),
        })
    gaps = []
    for i in range(len(bs) - 1):
        gaps.append(bs[i + 1][0] - bs[i][1] - 1)
    return {
        "file": path.relative_to(ROOT).as_posix(),
        "size": [w, h],
        "bands": rows,
        "gaps_px": gaps,
        "margins_px": {"top": bs[0][0] if bs else None, "bottom": h - 1 - bs[-1][1] if bs else None},
        "block_vertical_center_err_px": round(((bs[0][0] + bs[-1][1]) / 2) - h / 2, 1) if bs else None,
        "colours_sampled": colours(img),
    }


def main():
    out = {"probe": "phase02-visual-qa-layout", "note": "diagnostic probe, not an acceptance gate", "previews": []}
    targets = [
        BRAND / "derived/loading/previews/loading_reference_layout_2048.png",
        BRAND / "derived/loading/previews/loading_720x1280.png",
        BRAND / "derived/loading/previews/loading_1080x1920.png",
        BRAND / "derived/loading/previews/loading_1080x2400.png",
        BRAND / "derived/loading/previews/loading_1440x3200.png",
    ]
    for t in targets:
        if t.exists():
            out["previews"].append(report(t))
    # mark aspect check on the 2048 layout: first band should be the mark
    lay = report(targets[0])
    if lay["bands"]:
        b0 = lay["bands"][0]
        mw = b0["x"][1] - b0["x"][0] + 1
        mh = b0["y"][1] - b0["y"][0] + 1
        geom = gen.extract_mark(Image.open(BRAND / "source/deepshu-logo-owner-1797908627818.jpg").convert("RGB"))[4]
        gw = geom["bbox"][2] - geom["bbox"][0] + 1
        gh = geom["bbox"][3] - geom["bbox"][1] + 1
        out["mark_aspect"] = {
            "render_px": [mw, mh],
            "render_ratio": round(mw / mh, 4),
            "source_ratio": round(gw / gh, 4),
            "relative_error_pct": round(abs((mw / mh) - (gw / gh)) / (gw / gh) * 100, 2),
        }
    # contact-sheet tile audit: every tile must contain visible ink (no blank tile)
    layout_path = BRAND / "derived/preview/contact-sheet-layout.json"
    if layout_path.exists():
        layout = json.loads(layout_path.read_text(encoding="utf-8"))
        sheet = Image.open(BRAND / "derived/preview/contact-sheet.png").convert("RGB")
        px = sheet.load()
        tiles = []
        for t in layout["tiles"]:
            ink = 0
            tot = 0
            for yy in range(t["y"], t["y"] + t["h"]):
                for xx in range(t["x"], t["x"] + t["w"]):
                    tot += 1
                    r, g, b = px[xx, yy]
                    if max(r, g, b) > 40:
                        ink += 1
            tiles.append({"label": t["label"], "ink_frac": round(ink / tot, 4) if tot else 0.0,
                          "blank": ink == 0})
        out["contact_sheet_tiles"] = {
            "count": len(tiles),
            "blank_tiles": [t["label"] for t in tiles if t["blank"]],
            "tiles": tiles,
        }
    print(json.dumps(out, indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
