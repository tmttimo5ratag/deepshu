#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 03 asset integration.

Copies the canonical Phase 02 derived assets into the Android resource tree and
converts the traced SVGs into Android VectorDrawable XML. Deterministic: running
it twice produces byte-identical resources (no timestamps, no randomness).

Usage: python3 scripts/branding/integrate_assets_v1_1.py [--dry-run]
"""
from __future__ import annotations

import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DERIVED = ROOT / "brand" / "v1.1" / "derived"
APP_RES = ROOT / "app" / "src" / "main" / "res"
SHARED_RES = ROOT / "sharedUi" / "src" / "commonMain" / "composeResources" / "drawable"

DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]

# PNG copies: (source relative to DERIVED, destination relative to ROOT)
PNG_COPIES: list[tuple[str, str]] = []
for d in DENSITIES:
    PNG_COPIES.append((f"launcher/legacy/mipmap-{d}/ic_launcher.png", f"app/src/main/res/mipmap-{d}/ic_launcher.png"))
    PNG_COPIES.append((f"launcher/round/mipmap-{d}/ic_launcher_round.png", f"app/src/main/res/mipmap-{d}/ic_launcher_round.png"))
PNG_COPIES += [
    ("splash/splash_icon.png", "app/src/main/res/drawable-nodpi/splash_icon.png"),
    ("internal/mascot_mark.png", "app/src/main/res/drawable-nodpi/mascot_mark.png"),
    ("internal/mascot_mark.png", "sharedUi/src/commonMain/composeResources/drawable/mascot_mark.png"),
    ("loading/loading_mark.png", "sharedUi/src/commonMain/composeResources/drawable/loading_mark.png"),
    ("ui/ic_brand_mark_color.png", "sharedUi/src/commonMain/composeResources/drawable/ic_brand_mark_color.png"),
    ("ui/ic_brand_mark_white.png", "sharedUi/src/commonMain/composeResources/drawable/ic_brand_mark_white.png"),
]

# VectorDrawable conversions: (svg relative to DERIVED, dest relative to ROOT, width dp, height dp)
VECTORS: list[tuple[str, str, int, int]] = [
    ("launcher/adaptive/ic_launcher_foreground.svg", "app/src/main/res/drawable/ic_launcher_foreground.xml", 108, 108),
    ("launcher/adaptive/ic_launcher_monochrome.svg", "app/src/main/res/drawable/ic_launcher_monochrome.xml", 108, 108),
    ("notification/ic_notification_small.svg", "app/src/main/res/drawable/ic_notification_small.xml", 24, 24),
]

ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""

PATH_RE = re.compile(r'<path\s+fill="(#[0-9A-Fa-f]{6})"(?P<extra>[^>]*?)\s+d="(?P<d>[^"]+)"\s*/>')
VIEWBOX_RE = re.compile(r'viewBox="0 0 ([\d.]+) ([\d.]+)"')


def svg_to_vector_drawable(svg_text: str, width_dp: int, height_dp: int) -> str:
    m = VIEWBOX_RE.search(svg_text)
    if not m:
        raise ValueError("svg has no viewBox")
    vw, vh = m.group(1), m.group(2)
    paths = []
    for pm in PATH_RE.finditer(svg_text):
        fill = pm.group(1)
        extra = pm.group("extra")
        d = pm.group("d").strip()
        fill_type = ' android:fillType="evenOdd"' if 'evenodd' in extra else ""
        paths.append(
            f'    <path\n'
            f'        android:fillColor="{fill}"{fill_type}\n'
            f'        android:pathData="{d}" />'
        )
    if not paths:
        raise ValueError("svg has no <path> elements")
    body = "\n".join(paths)
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{width_dp}dp"\n'
        f'    android:height="{height_dp}dp"\n'
        f'    android:viewportWidth="{vw}"\n'
        f'    android:viewportHeight="{vh}">\n'
        f'{body}\n'
        '</vector>\n'
    )


def main() -> int:
    dry = "--dry-run" in sys.argv
    written: list[str] = []

    for src_rel, dst_rel in PNG_COPIES:
        src = DERIVED / src_rel
        dst = ROOT / dst_rel
        if not src.is_file():
            raise SystemExit(f"missing derived asset: {src}")
        if not dry:
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(src, dst)
        written.append(dst_rel)

    for src_rel, dst_rel, w, h in VECTORS:
        src = DERIVED / src_rel
        dst = ROOT / dst_rel
        if not src.is_file():
            raise SystemExit(f"missing derived asset: {src}")
        xml = svg_to_vector_drawable(src.read_text(encoding="utf-8"), w, h)
        if not dry:
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_text(xml, encoding="utf-8")
        written.append(dst_rel)

    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        dst = APP_RES / "mipmap-anydpi-v26" / name
        if not dry:
            dst.write_text(ADAPTIVE_XML, encoding="utf-8")
        written.append(str(dst.relative_to(ROOT)))

    for rel in written:
        print(f"integrated {rel}")
    print(f"total: {len(written)} resources")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
