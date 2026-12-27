#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 03 integration verifier.

Checks that the Phase 02 canonical assets were integrated into the Android resource tree
correctly: valid VectorDrawables, byte-parity with the canonical derived files, adaptive icon
layout, splash theme, no legacy blue whale, brand text migration, untinted UI mark, the loading
lockup geometry, resource resolution, an AAPT2 compile, and scope isolation.

Writes docs/branding/PHASE03_GATES.json and exits non-zero when any gate fails.

Usage: python3 scripts/branding/verify_integration_v1_1.py
"""
from __future__ import annotations

import hashlib
import json
import math
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import generate_assets_v1_1 as gen  # noqa: E402
import integrate_assets_v1_1 as integ  # noqa: E402

ROOT = HERE.parents[1]
BRAND = ROOT / "brand" / "v1.1"
DERIVED = BRAND / "derived"
APP = ROOT / "app" / "src" / "main"
APP_RES = APP / "res"
APP_JAVA = APP / "java" / "com" / "labteto" / "dshmobile"
SHARED = ROOT / "sharedUi" / "src" / "commonMain"
SHARED_RES = SHARED / "composeResources"
OUT_JSON = ROOT / "docs" / "branding" / "PHASE03_GATES.json"

BASELINE = "21183c3c"
AAPT2 = Path("/home/timo/tools/android-sdk/build-tools/35.0.0/aapt2")
SCRATCH = Path("/home/timo/.hermes/profiles/infra-ai/cache/scratch/aapt2out")

ANDROID = "{http://schemas.android.com/apk/res/android}"
VECTOR_FILES = [
    "app/src/main/res/drawable/ic_launcher_foreground.xml",
    "app/src/main/res/drawable/ic_launcher_monochrome.xml",
    "app/src/main/res/drawable/ic_notification_small.xml",
]

ALLOWED_SCOPE_PREFIXES = (
    "app/src/main/res/",
    "app/src/main/AndroidManifest.xml",
    "app/src/main/java/",
    "app/src/github/java/",
    "sharedUi/src/commonMain/",
    "scripts/branding/",
    "docs/branding/",
    "docs/edbv/BRANDING_STATE.md",
    "brand/v1.1/",
    # F05-R.1.1 (BATCH B) — exact-file authorization for the two owner-approved
    # androidTest files only. These are FULL file paths, NOT a directory prefix:
    # startswith() on a full path matches only that file (and no sibling), so no
    # unrelated androidTest file is whitelisted and no wildcard is introduced.
    #
    #  (1) DrawerBrandRowTest.kt — F05-R: the existing R5 acceptance test that
    #      was amended to cover the amended DrawerBrandRow branding surface.
    #      Authorized reason: owner-approved androidTest correction to the
    #      DrawerBrandRow acceptance test.
    "app/src/androidTest/java/com/labteto/dshmobile/ui/screens/main/DrawerBrandRowTest.kt",
    #  (2) BrandVisualEvidenceTest.kt — F05-R.1: the new C08 visual-evidence
    #      capture test (mascot/drawer component + OS-surface best-effort).
    #      Evidence capture only; never fails the acceptance run; the 274-test
    #      unit-test contract (app/src/test/) is untouched and stays FORBIDDEN.
    #      Authorized reason: owner-approved C08 screenshot-evidence test.
    "app/src/androidTest/java/com/labteto/dshmobile/ui/screens/main/BrandVisualEvidenceTest.kt",
    # (3) android-instrumented-tests.sh — F05-R.1.1 (BATCH C): the instrumentation
    #     evidence-collection script. F05-R.1.1 adds a post-full-suite block here
    #     so the C08 files/sheets/ PNGs (written by BrandVisualEvidenceTest during
    #     the full suite) are actually collected: the pre-suite run-as loop runs
    #     before those PNGs exist, and the managed-device additional_output path is
    #     a no-op on the CI KVM emulator. Exact full file path — no .github/
    #     wildcard, so no other workflow or script is whitelisted.
    #     Authorized reason: owner-approved C08 post-suite screenshot-evidence
    #     collection; the suite exit code is preserved (collection never fails the
    #     job and never masks a failing full suite).
    ".github/scripts/android-instrumented-tests.sh",
)
FORBIDDEN_SCOPE_PREFIXES = (
    "app/build.gradle.kts",
    "sharedUi/build.gradle.kts",
    "build.gradle.kts",
    "gradle/",
    "app/src/test/",
    "sharedUi/src/commonTest/",
)


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def pix(img: Image.Image):
    if hasattr(img, "get_flattened_data"):
        return list(img.get_flattened_data())
    return list(img.getdata())


def px_data(img: Image.Image):
    return pix(img)


# --------------------------------------------------------------------------- #
# VectorDrawable validation (shared with the regression test)
# --------------------------------------------------------------------------- #
def validate_vector_drawable(source: str | Path) -> tuple[bool, dict]:
    """Validate an Android VectorDrawable.

    Element tags in a VectorDrawable are NOT namespaced (`<vector>`, `<path>`); only attributes
    such as android:pathData and android:fillColor carry the android namespace. Looking up
    `.//{android}path` therefore always finds zero elements — the lookup must be `.//path`.
    """
    info: dict = {"errors": []}
    try:
        text = source.read_text(encoding="utf-8") if isinstance(source, Path) else source
        root = ET.fromstring(text)
    except (ET.ParseError, OSError) as exc:
        info["errors"].append(f"malformed XML: {exc}")
        return False, info

    info["root_tag"] = root.tag
    if root.tag != "vector":
        info["errors"].append(f"root tag is {root.tag!r}, expected 'vector'")
        return False, info

    for attr in ("width", "height", "viewportWidth", "viewportHeight"):
        if not root.get(ANDROID + attr):
            info["errors"].append(f"missing android:{attr}")
    if info["errors"]:
        return False, info

    paths = root.findall(".//path")
    info["path_count"] = len(paths)
    if not paths:
        info["errors"].append("no <path> elements")
        return False, info

    fills = []
    empty = []
    oversize = []
    max_path_chars = 32000
    for i, p in enumerate(paths):
        data = (p.get(ANDROID + "pathData") or "").strip()
        if not data:
            empty.append(i)
        elif len(data) >= max_path_chars:
            oversize.append((i, len(data)))
        fill = p.get(ANDROID + "fillColor")
        if not fill:
            info["errors"].append(f"path {i} has no android:fillColor")
        else:
            fills.append(fill)
    if empty:
        info["errors"].append(f"empty android:pathData at path index {empty}")
    if oversize:
        info["errors"].append(f"oversize android:pathData (>= {max_path_chars} chars, risks AAPT2 STRING_TOO_LARGE) at {oversize}")

    info["fills"] = sorted(set(fills))
    info["max_path_data_chars"] = max(len((p.get(ANDROID + "pathData") or "")) for p in paths)
    info["total_path_data_chars"] = sum(len((p.get(ANDROID + "pathData") or "")) for p in paths)
    info["width"] = root.get(ANDROID + "width")
    info["height"] = root.get(ANDROID + "height")
    return not info["errors"], info


def check_blue(img: Image.Image) -> int:
    data = px_data(img.convert("RGB"))
    n = 0
    for p in data:
        r, g, b = p[0], p[1], p[2]
        if b > 150 and b - r > 40 and b - g > 40:
            n += 1
    return n


def bands(img: Image.Image):
    """Vertical ink bands of an RGB image (rows with more than 2 lit pixels)."""
    w, h = img.size
    px = img.load()
    rows = []
    for y in range(h):
        c = 0
        for x in range(w):
            if max(px[x, y]) > 40:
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


def band_x(img: Image.Image, y0: int, y1: int):
    w, _ = img.size
    px = img.load()
    xmin, xmax = w, -1
    for y in range(y0, y1 + 1):
        for x in range(w):
            if max(px[x, y]) > 40:
                xmin = min(xmin, x)
                xmax = max(xmax, x)
    return xmin, xmax


def kotlin_constants(path: Path) -> dict[str, float]:
    out = {}
    for m in re.finditer(r"private const val (\w+)\s*=\s*([\d.]+)f", path.read_text(encoding="utf-8")):
        out[m.group(1)] = float(m.group(2))
    return out


def _colour_class(r: int, g: int, b: int) -> str | None:
    if r > 200 and g > 200 and b > 200:
        return "white"
    if r > 180 and g < 100 and b < 100:
        return "red"
    if 90 < r < 210 and abs(r - g) < 16 and abs(g - b) < 16:
        return "gray"
    return None


def row_counts(img: Image.Image, kind: str) -> list[int]:
    w, h = img.size
    px = img.load()
    counts = [0] * h
    for y in range(h):
        n = 0
        for x in range(w):
            if _colour_class(*px[x, y]) == kind:
                n += 1
        counts[y] = n
    return counts


def color_bands(img: Image.Image, kind: str, min_px: int = 3):
    counts = row_counts(img, kind)
    out, start = [], None
    for y, c in enumerate(counts):
        if c >= min_px and start is None:
            start = y
        elif c < min_px and start is not None:
            out.append((start, y - 1))
            start = None
    if start is not None:
        out.append((start, len(counts) - 1))
    return [b for b in out if b[1] - b[0] > 3]


def main() -> int:
    gates: list[dict] = []
    pending: list[dict] = []

    def gate(gid, name, status, evidence):
        gates.append({"id": gid, "name": name, "status": status, "evidence": evidence})

    # ---- G1: VectorDrawables are valid + validator regression suite ------ #
    vectors = {}
    ok = True
    for rel in VECTOR_FILES:
        good, info = validate_vector_drawable(ROOT / rel)
        vectors[rel] = {"ok": good, **info}
        ok = ok and good
    reg = subprocess.run(
        [sys.executable, "-m", "unittest", "-v", "test_vector_drawable_validator"],
        cwd=HERE, capture_output=True, text=True,
    )
    reg_ok = reg.returncode == 0
    ran = re.search(r"Ran (\d+) tests?", reg.stderr + reg.stdout)
    gate("G1", "vector-drawable-valid", "PASS" if ok and reg_ok else "FAIL", {
        "command": f"python3 scripts/branding/verify_integration_v1_1.py (G1) + python3 -m unittest test_vector_drawable_validator",
        "vectors": vectors,
        "validator_regression": {
            "exit_code": reg.returncode,
            "tests_ran": int(ran.group(1)) if ran else None,
            "tail": (reg.stderr or reg.stdout).strip().splitlines()[-3:],
        },
    })

    # ---- G2: integrated resources are byte-identical to canonical Phase 02 - #
    parity = []
    ok = True
    for src_rel, dst_rel in integ.PNG_COPIES:
        src, dst = DERIVED / src_rel, ROOT / dst_rel
        a, b = sha256_file(src), sha256_file(dst)
        good = a == b
        ok = ok and good
        parity.append({"resource": dst_rel, "canonical": f"brand/v1.1/derived/{src_rel}", "sha256": b, "match": good})
    for src_rel, dst_rel, w, h in integ.VECTORS:
        svg_text = (DERIVED / src_rel).read_text(encoding="utf-8")
        svg_paths = [(m.group(1), m.group("d").strip()) for m in integ.PATH_RE.finditer(svg_text)]
        root = ET.parse(ROOT / dst_rel).getroot()
        xml_paths = [(p.get(ANDROID + "fillColor"), (p.get(ANDROID + "pathData") or "").strip()) for p in root.findall(".//path")]
        good = svg_paths == xml_paths and root.get(ANDROID + "width") == f"{w}dp"
        ok = ok and good
        parity.append({"resource": dst_rel, "canonical": f"brand/v1.1/derived/{src_rel}", "paths": len(xml_paths), "path_data_identical": svg_paths == xml_paths, "match": good})
    gate("G2", "canonical-asset-parity", "PASS" if ok else "FAIL", {
        "resources_checked": len(parity),
        "mismatches": [p for p in parity if not p["match"]],
        "resources": parity,
    })

    # ---- G3: launcher resources, densities, manifest ---------------------- #
    adaptive = {}
    ok = True
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        p = APP_RES / "mipmap-anydpi-v26" / name
        root = ET.parse(p).getroot()
        items = {c.tag: c.get(ANDROID + "drawable") for c in root}
        good = (
            root.tag == "adaptive-icon"
            and items.get("background") == "@color/ic_launcher_background"
            and items.get("foreground") == "@drawable/ic_launcher_foreground"
            and items.get("monochrome") == "@drawable/ic_launcher_monochrome"
        )
        adaptive[name] = {"tag": root.tag, "items": items, "ok": good}
        ok = ok and good
    colors = (APP_RES / "values" / "colors.xml").read_text(encoding="utf-8")
    bg = re.search(r'name="ic_launcher_background">([^<]+)<', colors)
    bg_ok = bool(bg) and bg.group(1).strip().upper() == "#0B0C0F"
    manifest = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
    icon_ok = 'android:icon="@mipmap/ic_launcher"' in manifest and 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest
    manifest_rec = {r["id"]: r for r in json.loads((BRAND / "branding-manifest.json").read_text(encoding="utf-8"))["derived_assets"]}
    densities = {}
    for d in integ.DENSITIES:
        entry = {}
        for kind, aid in (("ic_launcher", "legacy"), ("ic_launcher_round", "round")):
            p = APP_RES / f"mipmap-{d}" / f"{kind}.png"
            exp = manifest_rec.get(f"{aid}-{d}", {})
            if not p.is_file():
                entry[kind] = {"exists": False}
                ok = False
                continue
            with Image.open(p) as im:
                w, h = im.size
            good = w == h == exp.get("width")
            entry[kind] = {"exists": True, "px": [w, h], "expected_px": exp.get("width"), "ok": good}
            ok = ok and good
        densities[f"mipmap-{d}"] = entry
    ok = ok and bg_ok and icon_ok
    gate("G3", "launcher-resources", "PASS" if ok else "FAIL", {
        "adaptive_xml": adaptive,
        "ic_launcher_background": bg.group(1) if bg else None,
        "manifest_icon": 'android:icon="@mipmap/ic_launcher"' in manifest,
        "manifest_round_icon": 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest,
        "densities": densities,
    })

    # ---- G4: adaptive icon safe zone (0.336 dp margin) -------------------- #
    fg = Image.open(DERIVED / "launcher/adaptive/ic_launcher_foreground.png").convert("RGBA")
    sz = fg.width
    a = fg.split()[3]
    a_data = pix(a)
    max_r = 0.0
    outside_safe = 0
    outside_visible = 0
    for y in range(sz):
        for x in range(sz):
            if a_data[y * sz + x] > 16:
                r = math.hypot(x + 0.5 - sz / 2, y + 0.5 - sz / 2)
                max_r = max(max_r, r)
                if r > sz * (66 / 108) / 2:
                    outside_safe += 1
                if r > sz * (72 / 108) / 2:
                    outside_visible += 1
    masks = {
        "circle_72dp": gen.mask_circle(sz),
        "squircle_72dp": gen.mask_squircle(sz),
        "rounded_square_72dp": gen.mask_rounded_square(sz),
    }
    mask_stats = {
        k: sum(1 for i in range(sz * sz) if a_data[i] > 16 and m_data[i] == 0)
        for k, m in masks.items()
        for m_data in [pix(m)]
    }
    max_r_dp = max_r * 108 / sz
    margin_dp = round(33.0 - max_r_dp, 3)
    doc_ok = any(
        "0.336" in p.read_text(encoding="utf-8")
        for p in [ROOT / "docs/branding/BRANDING_INTEGRATION.md", ROOT / "docs/edbv/BRANDING_STATE.md"]
        if p.is_file()
    )
    ok = max_r_dp <= 33.0 and outside_safe == 0 and outside_visible == 0 and all(v == 0 for v in mask_stats.values()) and abs(margin_dp - 0.336) <= 0.001 and doc_ok
    gate("G4", "adaptive-icon-safe-zone", "PASS" if ok else "FAIL", {
        "foreground_png": "brand/v1.1/derived/launcher/adaptive/ic_launcher_foreground.png",
        "size_px": sz,
        "max_ink_radius_dp": round(max_r_dp, 3),
        "safe_zone_radius_dp": 33.0,
        "margin_dp": margin_dp,
        "margin_documented_for_device_qa": doc_ok,
        "opaque_pixels_outside_66dp_safe_circle": outside_safe,
        "opaque_pixels_outside_72dp_visible_circle": outside_visible,
        "opaque_pixels_outside_masks": mask_stats,
    })

    # ---- G5: monochrome + notification are white-alpha silhouettes -------- #
    mono_ok, mono = validate_vector_drawable(ROOT / VECTOR_FILES[1])
    notif_ok, notif = validate_vector_drawable(ROOT / VECTOR_FILES[2])
    mono_sil = mono_ok and mono.get("path_count") == 1 and mono.get("fills") == ["#FFFFFF"]
    notif_sil = notif_ok and notif.get("path_count") == 1 and notif.get("fills") == ["#FFFFFF"] and notif.get("width") == "24dp"
    mono_png = Image.open(DERIVED / "launcher/adaptive/ic_launcher_monochrome.png").convert("RGBA")
    opaque = sum(1 for v in pix(mono_png.split()[3]) if v > 0)
    gate("G5", "monochrome-and-notification-silhouette", "PASS" if mono_sil and notif_sil and opaque > 0 else "FAIL", {
        "monochrome_vector": {"paths": mono.get("path_count"), "fills": mono.get("fills"), "width": mono.get("width"), "silhouette": mono_sil},
        "notification_vector": {"paths": notif.get("path_count"), "fills": notif.get("fills"), "width": notif.get("width"), "silhouette": notif_sil},
        "monochrome_png_opaque_pixels": opaque,
    })

    # ---- G6: splash theme wiring ------------------------------------------ #
    themes = (APP_RES / "values" / "themes.xml").read_text(encoding="utf-8")
    starting = re.search(r'<style name="Theme\.DshMobile\.Starting"[^>]*>(.*?)</style>', themes, re.S)
    items = dict(re.findall(r'<item name="([^"]+)">([^<]+)</item>', starting.group(1))) if starting else {}
    splash_png = APP_RES / "drawable-nodpi" / "splash_icon.png"
    splash_sha = sha256_file(splash_png) if splash_png.is_file() else None
    canonical_sha = sha256_file(DERIVED / "splash/splash_icon.png")
    main_activity = (APP_JAVA / "MainActivity.kt").read_text(encoding="utf-8")
    ok = (
        items.get("windowSplashScreenBackground") == "@color/splash_background"
        and items.get("windowSplashScreenAnimatedIcon") == "@drawable/splash_icon"
        and items.get("postSplashScreenTheme") == "@style/Theme.DshMobile"
        and 'android:theme="@style/Theme.DshMobile.Starting"' in manifest
        and splash_sha == canonical_sha
        and "installSplashScreen" in main_activity
    )
    gate("G6", "splash-theme", "PASS" if ok else "FAIL", {
        "starting_theme_items": items,
        "manifest_activity_theme_splash": 'android:theme="@style/Theme.DshMobile.Starting"' in manifest,
        "splash_icon_sha256": splash_sha,
        "canonical_splash_icon_sha256": canonical_sha,
        "splash_icon_matches_canonical": splash_sha == canonical_sha,
        "main_activity_installs_splash": "installSplashScreen" in main_activity,
    })

    # ---- G7: no legacy blue whale anywhere -------------------------------- #
    legacy_refs = []
    for base in (ROOT / "app/src", ROOT / "sharedUi/src"):
        for p in base.rglob("*"):
            if p.suffix in (".kt", ".xml", ".kts") and p.is_file():
                t = p.read_text(encoding="utf-8", errors="ignore")
                if "ic_notification_whale" in t:
                    legacy_refs.append(str(p.relative_to(ROOT)))
    legacy_file = (APP_RES / "drawable" / "ic_notification_whale.xml").exists()
    blue = {}
    for p in list(APP_RES.rglob("*.png")) + list(SHARED_RES.rglob("*.png")):
        with Image.open(p) as im:
            blue[str(p.relative_to(ROOT))] = check_blue(im)
    blue_vectors = {}
    for p in APP_RES.rglob("*.xml"):
        if p.parent.name.startswith("drawable"):
            t = p.read_text(encoding="utf-8", errors="ignore")
            n = sum(1 for m in re.finditer(r'fillColor="(#[0-9A-Fa-f]{6})"', t) if check_blue(Image.new("RGB", (1, 1), m.group(1))) > 0)
            if n:
                blue_vectors[str(p.relative_to(ROOT))] = n
    ok = not legacy_refs and not legacy_file and all(v == 0 for v in blue.values()) and not blue_vectors
    gate("G7", "no-legacy-blue-whale", "PASS" if ok else "FAIL", {
        "ic_notification_whale_references": legacy_refs,
        "ic_notification_whale_file_exists": legacy_file,
        "pngs_checked": len(blue),
        "blue_pixels_by_png": {k: v for k, v in blue.items() if v},
        "blue_fill_vectors": blue_vectors,
        "total_blue_pixels": sum(blue.values()),
    })

    # ---- G8: brand text migration, identifiers untouched ------------------ #
    drawer = (SHARED / "kotlin/com/labteto/dshmobile/ui/screens/main/DrawerBrandRow.kt").read_text(encoding="utf-8")
    session_drawer = (SHARED / "kotlin/com/labteto/dshmobile/ui/screens/main/SessionDrawer.kt").read_text(encoding="utf-8")
    bare_dsh = re.compile(r'"DSH"')
    drawer_ok = '"DSHU"' in drawer and not bare_dsh.search(drawer)
    session_ok = '"DSHU"' in session_drawer and not bare_dsh.search(session_drawer)
    shared_locales = sorted((SHARED_RES).glob("values*/strings.xml"))
    notice = {}
    for f in shared_locales:
        m = re.search(r'name="connect_loopback_notice"[^>]*>([^<]*)<', f.read_text(encoding="utf-8"))
        if m:
            notice[f.parent.name] = "DSHU" in m.group(1)
    app_locales = sorted(p for p in (APP_RES).glob("values*/strings*.xml"))
    app_locale_dirs = sorted({p.parent.name for p in app_locales})
    runtime_keys = {}
    for key in ("runtime_setup_intro", "runtime_check_child_body_12"):
        hits = {}
        for f in app_locales:
            for line in f.read_text(encoding="utf-8").splitlines():
                if f'name="{key}"' in line:
                    hits[f.parent.name] = "DSHU" in line
        runtime_keys[key] = hits
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    ident_ok = 'namespace = "com.labteto.dshmobile"' in gradle and 'applicationId = "com.deepshu.mobile"' in gradle
    pkg_ok = True
    for p in list((ROOT / "app/src").rglob("*.kt")) + list((ROOT / "sharedUi/src").rglob("*.kt")):
        for line in p.read_text(encoding="utf-8", errors="ignore").splitlines():
            if line.startswith("package "):
                if not (line.strip().startswith("package com.labteto.dshmobile") or line.strip().startswith("package com.deepshu")):
                    pkg_ok = False
    ok = (
        drawer_ok and session_ok and notice.get("values") is True and all(notice.values())
        and all(all(v.values()) and len(v) == len(app_locale_dirs) for v in runtime_keys.values())
        and ident_ok and pkg_ok
    )
    gate("G8", "brand-text-migration", "PASS" if ok else "FAIL", {
        "drawer_brand_row": {"has_DSHU": '"DSHU"' in drawer, "bare_DSH_literal": bool(bare_dsh.search(drawer))},
        "session_drawer": {"has_DSHU": '"DSHU"' in session_drawer, "bare_DSH_literal": bool(bare_dsh.search(session_drawer))},
        "connect_loopback_notice_by_locale": notice,
        "runtime_strings_by_locale": runtime_keys,
        "application_id": "com.deepshu.mobile",
        "namespace": "com.labteto.dshmobile",
        "identifiers_unchanged": ident_ok and pkg_ok,
        "package_declarations_ok": pkg_ok,
    })

    # ---- G9: UI mark untinted, loading mark wired ------------------------- #
    mascot = (SHARED / "kotlin/com/labteto/dshmobile/ui/components/MascotMark.kt").read_text(encoding="utf-8")
    row_lead = (SHARED / "kotlin/com/labteto/dshmobile/ui/screens/main/SessionRowLead.kt").read_text(encoding="utf-8")
    app_root = (APP_JAVA / "ui" / "AppRoot.kt").read_text(encoding="utf-8")
    dark_branch = re.search(r"if \(onDark\)\s*\{(.*?)\}\s*else\s*\{", mascot, re.S)
    dark_untinted = bool(dark_branch) and "ic_brand_mark_color" in dark_branch.group(1) and "tint(" not in dark_branch.group(1)
    brand_mark_body = mascot.split("fun BrandMark(", 1)[1].split("\n}\n", 1)[0] if "fun BrandMark(" in mascot else ""
    light_untinted = (
        "ic_brand_mark_color" in brand_mark_body
        and "tint(" not in brand_mark_body
        and "ic_brand_mark_white" not in brand_mark_body
    )
    ok = (
        "ic_brand_mark_color" in mascot
        and dark_untinted
        and light_untinted
        and "BrandMark(" in row_lead and "mascotPainter(" not in row_lead
        and "LoadingMark(" in app_root and "MascotMark(" not in app_root
    )
    gate("G9", "ui-brand-mark-untinted", "PASS" if ok else "FAIL", {
        "brand_mark_color_dark_branch": dark_untinted,
        "brand_mark_color_light_branch_untinted": light_untinted,
        "brand_mark_uses_white_silhouette": "ic_brand_mark_white" in brand_mark_body,
        "session_row_uses_brand_mark": "BrandMark(" in row_lead,
        "session_row_uses_mascot_painter": "mascotPainter(" in row_lead,
        "app_root_uses_loading_mark": "LoadingMark(" in app_root,
        "app_root_uses_mascot_mark": "MascotMark(" in app_root,
    })

    # ---- G10: loading lockup geometry matches the owner reference --------- #
    ref = Image.open(BRAND / "source/deepshu-loading-reference-owner.jpg").convert("RGB")
    rb = bands(ref)
    kc = kotlin_constants(APP_JAVA / "ui" / "AppRoot.kt")
    # The reference JPEG merges text lines through descenders, so the anchors compared here are
    # the sharp band tops plus the mark's ink box; heights come from the rendered layout.
    ref_white = color_bands(ref, "white")
    ref_red = color_bands(ref, "red")
    ref_gray = color_bands(ref, "gray")
    anchors = {}
    if len(rb) >= 4 and ref_white and ref_red and ref_gray:
        mark = rb[0]
        mx0, mx1 = band_x(ref, mark[0], mark[1])
        cap_band = ref_white[1]
        ds_band = ref_white[2]
        unc_band = [b for b in ref_red if b[0] > ds_band[0]][0]
        tag_band = [b for b in ref_gray if b[0] > unc_band[0]][-1]
        anchors = {
            "MarkInkTopPx": mark[0],
            "MarkInkLeftPx": mx0,
            "MarkInkWidthPx": mx1 - mx0 + 1,
            "MarkInkHeightPx": mark[1] - mark[0] + 1,
            "BrandCapTopPx": cap_band[0],
            "DeepseekTopPx": ds_band[0],
            "UncensoredTopPx": unc_band[0],
            "TaglineTopPx": tag_band[0],
        }
    render = Image.open(DERIVED / "loading/previews/loading_reference_layout_2048.png").convert("RGB")
    r_white = color_bands(render, "white")
    cap_h = None
    if len(r_white) >= 2:
        cap_band = r_white[1]
        prof = row_counts(render, "white")[cap_band[0]:cap_band[1] + 1]
        mx = max(prof)
        base = max(i for i, v in enumerate(prof) if v >= 0.35 * mx)
        cap_h = base + 1
    deltas = {name: {"reference": val, "kotlin": kc.get(name), "delta": None if name not in kc else abs(kc[name] - val)} for name, val in anchors.items()}
    if cap_h is not None:
        deltas["BrandCapHeightPx"] = {"reference": cap_h, "kotlin": kc.get("BrandCapHeightPx"), "delta": abs(kc.get("BrandCapHeightPx", 0) - cap_h)}
    ok = len(anchors) >= 8 and cap_h is not None and all(d["delta"] is not None and d["delta"] <= 3 for d in deltas.values())
    gate("G10", "loading-lockup-geometry", "PASS" if ok else "FAIL", {
        "reference_bands_px": rb,
        "reference_width_px": ref.width,
        "anchors_vs_reference": deltas,
        "tolerance_px": 3,
    })

    # ---- G11: resource resolution ----------------------------------------- #
    defined_drawable = set()
    for d in APP_RES.iterdir():
        if d.is_dir() and (d.name.startswith("drawable") or d.name.startswith("mipmap")):
            for f in d.iterdir():
                defined_drawable.add(f.stem)
    defined_colors, defined_strings, defined_styles = set(), set(), set()
    for f in APP_RES.glob("values*/*.xml"):
        t = f.read_text(encoding="utf-8")
        defined_colors |= set(re.findall(r'<color name="([^"]+)"', t))
        defined_strings |= set(re.findall(r'<string name="([^"]+)"', t))
        defined_styles |= set(re.findall(r'<style name="([^"]+)"', t))
    shared_drawable = {p.stem for p in (SHARED_RES / "drawable").iterdir()}
    shared_strings = set()
    for f in SHARED_RES.glob("values*/strings.xml"):
        shared_strings |= set(re.findall(r'<string name="([^"]+)"', f.read_text(encoding="utf-8")))

    unresolved = []

    def check_refs(text: str, where: str):
        for kind, name in re.findall(r"@(drawable|mipmap|color|string|style)/([A-Za-z0-9_.]+)", text):
            pool = {"drawable": defined_drawable, "mipmap": defined_drawable, "color": defined_colors,
                    "string": defined_strings | shared_strings, "style": defined_styles}[kind]
            if name not in pool:
                unresolved.append({"where": where, "ref": f"@{kind}/{name}"})

    check_refs(manifest, "AndroidManifest.xml")
    for f in APP_RES.rglob("*.xml"):
        if f.parent.name.startswith("values") or f.parent.name.startswith("mipmap-anydpi"):
            check_refs(f.read_text(encoding="utf-8"), str(f.relative_to(ROOT)))

    kotlin_unresolved = []
    scan_dirs = [ROOT / "app/src", SHARED / "kotlin", ROOT / "sharedUi/src/androidMain"]
    kt_files = [p for d in scan_dirs if d.is_dir() for p in d.rglob("*.kt")]
    for p in kt_files:
        t = p.read_text(encoding="utf-8", errors="ignore")
        for kind, name in re.findall(r"\bR\.(drawable|mipmap|string|color|style)\.([A-Za-z0-9_]+)", t):
            pool = {"drawable": defined_drawable, "mipmap": defined_drawable, "string": defined_strings,
                    "color": defined_colors, "style": defined_styles}[kind]
            if name not in pool:
                kotlin_unresolved.append({"where": str(p.relative_to(ROOT)), "ref": f"R.{kind}.{name}"})
        for name in re.findall(r"\bRes\.drawable\.([A-Za-z0-9_]+)", t):
            if name not in shared_drawable:
                kotlin_unresolved.append({"where": str(p.relative_to(ROOT)), "ref": f"Res.drawable.{name}"})
        for name in re.findall(r"\bRes\.string\.([A-Za-z0-9_]+)", t):
            if name not in shared_strings:
                kotlin_unresolved.append({"where": str(p.relative_to(ROOT)), "ref": f"Res.string.{name}"})
    ok = not unresolved and not kotlin_unresolved
    gate("G11", "resource-resolution", "PASS" if ok else "FAIL", {
        "xml_unresolved": unresolved,
        "kotlin_unresolved": kotlin_unresolved,
        "defined": {"drawables": len(defined_drawable), "colors": len(defined_colors), "strings": len(defined_strings), "styles": len(defined_styles), "shared_drawables": len(shared_drawable)},
    })

    # ---- G12: AAPT2 compile of the app resource tree ---------------------- #
    SCRATCH.mkdir(parents=True, exist_ok=True)
    out_zip = SCRATCH / "res.zip"
    if out_zip.exists():
        out_zip.unlink()
    ver = subprocess.run([str(AAPT2), "version"], capture_output=True, text=True)
    comp = subprocess.run([str(AAPT2), "compile", "--dir", str(APP_RES), "-o", str(out_zip)], capture_output=True, text=True)
    ok = comp.returncode == 0 and out_zip.is_file() and out_zip.stat().st_size > 0
    gate("G12", "aapt2-compile", "PASS" if ok else "FAIL", {
        "command": f"{AAPT2} compile --dir app/src/main/res -o {out_zip}",
        "aapt2_version": (ver.stdout or ver.stderr).strip(),
        "exit_code": comp.returncode,
        "stderr": comp.stderr.strip()[:2000],
        "output_bytes": out_zip.stat().st_size if out_zip.is_file() else 0,
    })

    # ---- G13: scope gate (committed diff vs Phase 02 baseline + worktree) - #
    st = subprocess.run(["git", "status", "--porcelain", "-uall"], cwd=ROOT, capture_output=True, text=True)
    wt = [line[3:].strip() for line in st.stdout.splitlines() if line.strip()]
    df = subprocess.run(["git", "diff", "--name-only", f"{BASELINE}..HEAD"], cwd=ROOT, capture_output=True, text=True)
    committed = [l.strip() for l in df.stdout.splitlines() if l.strip()]
    changed = sorted(set(wt) | set(committed))
    outside = [p for p in changed if not p.startswith(ALLOWED_SCOPE_PREFIXES)]
    forbidden = [p for p in changed if p.startswith(FORBIDDEN_SCOPE_PREFIXES)]
    ok = not outside and not forbidden
    gate("G13", "scope-restriction", "PASS" if ok else "FAIL", {
        "baseline": BASELINE,
        "changed_paths": changed,
        "allowed_prefixes": list(ALLOWED_SCOPE_PREFIXES),
        "outside_scope": outside,
        "forbidden_paths": forbidden,
    })

    # ---- G14: XML well-formed + locale parity ----------------------------- #
    bad_xml = []
    for base in (APP_RES, SHARED_RES):
        for f in base.rglob("*.xml"):
            try:
                ET.parse(f)
            except ET.ParseError as exc:
                bad_xml.append({"file": str(f.relative_to(ROOT)), "error": str(exc)})
    parity_issues = []
    for f in shared_locales:
        t = f.read_text(encoding="utf-8")
        m = re.search(r'name="connect_loopback_notice"[^>]*>([^<]*)<', t)
        if m and "DSHU" not in m.group(1):
            parity_issues.append(str(f.relative_to(ROOT)))
    for key, hits in runtime_keys.items():
        if len(hits) != len(app_locale_dirs) or not all(hits.values()):
            parity_issues.append(f"{key}: {hits}")
    ok = not bad_xml and not parity_issues
    gate("G14", "xml-wellformed-and-locale-parity", "PASS" if ok else "FAIL", {
        "xml_files_checked": sum(1 for base in (APP_RES, SHARED_RES) for _ in base.rglob("*.xml")),
        "malformed": bad_xml,
        "locale_parity_issues": parity_issues,
        "shared_locales": [f.parent.name for f in shared_locales],
    })

    # ---- pending: visual QA ----------------------------------------------- #
    pending.append({
        "id": "V1",
        "name": "visual-qa-contact-sheet",
        "status": "PENDING",
        "reason": "vision_analyze unavailable in this session (repeated 'Request timed out'); not claimed as PASS",
    })

    verdict = "PASS" if all(g["status"] == "PASS" for g in gates) else "FAIL"
    out = {
        "schema": "deepshu-branding-phase03-gates/1",
        "branding_version": "1.1",
        "phase": "03",
        "baseline": BASELINE,
        "verdict": verdict,
        "gates": gates,
        "pending": pending,
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for g in gates:
        print(f"{g['status']:7s} {g['id']} {g['name']}")
    for p in pending:
        print(f"{p['status']:7s} {p['id']} {p['name']}")
    print(f"VERDICT: {verdict}")
    return 0 if verdict == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
