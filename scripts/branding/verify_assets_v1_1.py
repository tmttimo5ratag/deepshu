#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 02 evidence gate verifier.

Runs the 11 mandatory Phase 02 evidence gates against the generated assets and
writes docs/branding/PHASE02_GATES.json. Exit code 0 only if every gate PASSes.

Gates:
  G1  original-owner-assets-unchanged
  G2  derived-assets-complete
  G3  image-integrity
  G4  adaptive-icon-safe-zone
  G5  round-icon-clipping
  G6  monochrome-alpha-mask
  G7  loading-reference-fidelity
  G8  reproducibility
  G9  no-blue-whale
  G10 git-diff-check
  G11 scope-restriction
"""
from __future__ import annotations

import argparse
import json
import math
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import generate_assets_v1_1 as gen  # noqa: E402

ROOT = HERE.parents[1]
BRAND = ROOT / "brand" / "v1.1"
OUT_JSON = ROOT / "docs" / "branding" / "PHASE02_GATES.json"

ALLOWED_SCOPE_PREFIXES = (
    "brand/v1.1/",
    "docs/branding/",
    "docs/edbv/BRANDING_STATE.md",
    "scripts/branding/",
    ".gitignore",
)


def sha256_file(p: Path) -> str:
    return gen.sha256_file(p)


def pix(img: Image.Image):
    """Flattened pixel data (Pillow >= 12: get_flattened_data; older: getdata)."""
    if hasattr(img, "get_flattened_data"):
        return list(img.get_flattened_data())
    return list(img.getdata())


def px_data(img: Image.Image):
    return pix(img)


def check_blue(img: Image.Image):
    """Count blue-dominant pixels (blue whale signature)."""
    if img.mode == "RGBA":
        data = px_data(img.convert("RGBA"))
    else:
        data = px_data(img.convert("RGB"))
    n = 0
    for p in data:
        r, g, b = p[0], p[1], p[2]
        if b > 150 and b - r > 40 and b - g > 40:
            n += 1
    return n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-repro", action="store_true")
    args = ap.parse_args()

    manifest_path = BRAND / "branding-manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    derived = manifest["derived_assets"]
    gates = []

    def gate(gid, name, status, evidence):
        gates.append({"id": gid, "name": name, "status": status, "evidence": evidence})

    # ---- G1: original owner assets unchanged ------------------------------ #
    src_logo = BRAND / "source" / "deepshu-logo-owner-1797908627818.jpg"
    src_load = BRAND / "source" / "deepshu-loading-reference-owner.jpg"
    h_logo = sha256_file(src_logo)
    h_load = sha256_file(src_load)
    ok = h_logo == gen.SRC_LOGO_SHA and h_load == gen.SRC_LOADING_SHA
    gate("G1", "original-owner-assets-unchanged", "PASS" if ok else "FAIL", {
        "logo": {"path": str(src_logo.relative_to(ROOT)), "sha256": h_logo, "expected": gen.SRC_LOGO_SHA, "match": h_logo == gen.SRC_LOGO_SHA},
        "loading_reference": {"path": str(src_load.relative_to(ROOT)), "sha256": h_load, "expected": gen.SRC_LOADING_SHA, "match": h_load == gen.SRC_LOADING_SHA},
    })

    # ---- G2: derived assets complete -------------------------------------- #
    missing, mismatched, present = [], [], []
    for rec in derived:
        p = ROOT / rec["path"]
        if not p.exists():
            missing.append(rec["path"])
            continue
        h = sha256_file(p)
        if h != rec["sha256"]:
            mismatched.append({"path": rec["path"], "manifest": rec["sha256"], "actual": h})
        present.append(rec["id"])
    # every file under derived/ must be accounted for in the manifest
    manifest_paths = {rec["path"] for rec in derived}
    extra = []
    for p in sorted((BRAND / "derived").rglob("*")):
        if p.is_file():
            rel = p.relative_to(ROOT).as_posix()
            if rel not in manifest_paths:
                extra.append(rel)
    required_ids = {
        "logo-svg", "logo-png", "logo-on-black-png",
        "adaptive-foreground-svg", "adaptive-foreground-png", "adaptive-monochrome-svg", "adaptive-monochrome-png",
        "splash-icon", "loading-mark", "mascot-mark", "notification-svg",
        "ui-brand-mark-color", "ui-brand-mark-white",
        "preview-contact-sheet", "preview-loading-compare",
    }
    missing_ids = sorted(required_ids - set(present))
    ok = not missing and not mismatched and not extra and not missing_ids
    gate("G2", "derived-assets-complete", "PASS" if ok else "FAIL", {
        "manifest_entries": len(derived),
        "files_present": len(present),
        "missing": missing,
        "sha256_mismatches": mismatched,
        "files_not_in_manifest": extra,
        "missing_required_ids": missing_ids,
    })

    # ---- G3: image integrity ---------------------------------------------- #
    integrity = []
    bad = []
    for rec in derived:
        p = ROOT / rec["path"]
        if rec["format"] == "png":
            try:
                im = Image.open(p)
                im.verify()
                im = Image.open(p)
                rec_ok = (im.width == rec["width"] and im.height == rec["height"] and im.mode == rec["mode"]
                          and (("A" in im.mode) == bool(rec["alpha"])))
                integrity.append({"id": rec["id"], "size": [im.width, im.height], "mode": im.mode, "ok": rec_ok})
                if not rec_ok:
                    bad.append({"id": rec["id"], "reason": "dimension/mode/alpha mismatch"})
            except Exception as e:  # noqa: BLE001
                bad.append({"id": rec["id"], "reason": str(e)})
        elif rec["format"] == "svg":
            txt = p.read_text(encoding="utf-8")
            rec_ok = txt.startswith("<?xml") and "<svg" in txt and "</svg>" in txt and 'd=""' not in txt
            integrity.append({"id": rec["id"], "format": "svg", "bytes": p.stat().st_size, "ok": rec_ok})
            if not rec_ok:
                bad.append({"id": rec["id"], "reason": "malformed/empty svg path"})
    # SVG <-> PNG fidelity: rasterise each vector and compare ink masks with the
    # matching raster asset. Catches empty or mis-scaled vector output.
    svg_pairs = [
        ("derived/logo/deepshu-logo.svg", "derived/logo/deepshu-logo.png"),
        ("derived/launcher/adaptive/ic_launcher_foreground.svg", "derived/launcher/adaptive/ic_launcher_foreground.png"),
        ("derived/launcher/adaptive/ic_launcher_monochrome.svg", "derived/launcher/adaptive/ic_launcher_monochrome.png"),
        ("derived/notification/ic_notification_small.svg", "derived/notification/mipmap-xxxhdpi/ic_notification_small.png"),
    ]
    svg_fidelity = []
    for svg_rel, png_rel in svg_pairs:
        sp = BRAND / svg_rel
        pp = BRAND / png_rel
        if not sp.exists() or not pp.exists():
            svg_fidelity.append({"svg": svg_rel, "error": "missing"})
            bad.append({"id": svg_rel, "reason": "missing svg/png pair"})
            continue
        rast = gen.rasterize_svg(sp.read_text(encoding="utf-8"), 256, bg_rgb=(0, 0, 0))
        png = Image.open(pp).convert("RGBA")
        flat = Image.new("RGB", png.size, (0, 0, 0))
        flat.paste(png, mask=png.split()[3])

        def ink_crop(im):
            px_ = im.load()
            w_, h_ = im.size
            x0, y0, x1, y1 = w_, h_, -1, -1
            for yy in range(h_):
                for xx in range(w_):
                    if max(px_[xx, yy]) > 128:
                        if xx < x0:
                            x0 = xx
                        if xx > x1:
                            x1 = xx
                        if yy < y0:
                            y0 = yy
                        if yy > y1:
                            y1 = yy
            if x1 < 0:
                return None
            return im.crop((x0, y0, x1 + 1, y1 + 1)).resize((256, 256), Image.LANCZOS)

        ca, cb = ink_crop(rast), ink_crop(flat)
        if ca is None or cb is None:
            svg_fidelity.append({"svg": svg_rel, "error": "no ink"})
            bad.append({"id": svg_rel, "reason": "no ink in svg or png"})
            continue
        a = pix(ca)
        b = pix(cb)
        inter = sum(1 for p, q in zip(a, b) if max(p) > 128 and max(q) > 128)
        union = sum(1 for p, q in zip(a, b) if max(p) > 128 or max(q) > 128)
        iou = inter / union if union else 0.0
        ok = iou >= 0.85
        svg_fidelity.append({"svg": svg_rel, "png": png_rel, "ink_iou": round(iou, 4), "ok": ok})
        if not ok:
            bad.append({"id": svg_rel, "reason": f"svg/png ink IoU {iou:.3f} < 0.85"})
    gate("G3", "image-integrity", "PASS" if not bad else "FAIL", {
        "checked": len(integrity),
        "failures": bad,
        "svg_png_fidelity": svg_fidelity,
        "png_count": sum(1 for r in derived if r["format"] == "png"),
        "svg_count": sum(1 for r in derived if r["format"] == "svg"),
    })

    # ---- G4: adaptive icon safe zone -------------------------------------- #
    fg = Image.open(BRAND / "derived/launcher/adaptive/ic_launcher_foreground.png").convert("RGBA")
    sz = fg.width
    a = fg.split()[3]
    a_data = pix(a)
    max_r = 0.0
    outside_safe = 0
    outside_visible = 0
    for y in range(sz):
        for x in range(sz):
            if a_data[y * sz + x] > 16:
                dx = x + 0.5 - sz / 2
                dy = y + 0.5 - sz / 2
                r = math.hypot(dx, dy)
                if r > max_r:
                    max_r = r
                if r > sz * (66 / 108) / 2:
                    outside_safe += 1
                if r > sz * (72 / 108) / 2:
                    outside_visible += 1

    def mask_outside(mask_img):
        m = pix(mask_img)
        return sum(1 for i in range(sz * sz) if a_data[i] > 16 and m[i] == 0)

    masks = {
        "circle_72dp": gen.mask_circle(sz),
        "squircle_72dp": gen.mask_squircle(sz),
        "rounded_square_72dp": gen.mask_rounded_square(sz),
    }
    mask_stats = {}
    for k, m in masks.items():
        mask_stats[k] = mask_outside(m)
    max_r_dp = max_r * 108 / sz
    ok = max_r_dp <= 33.0 and outside_safe == 0 and outside_visible == 0 and all(v == 0 for v in mask_stats.values())
    gate("G4", "adaptive-icon-safe-zone", "PASS" if ok else "FAIL", {
        "foreground_png": "brand/v1.1/derived/launcher/adaptive/ic_launcher_foreground.png",
        "size_px": sz,
        "max_ink_radius_dp": round(max_r_dp, 3),
        "safe_zone_radius_dp": 33.0,
        "opaque_pixels_outside_66dp_safe_circle": outside_safe,
        "opaque_pixels_outside_72dp_visible_circle": outside_visible,
        "opaque_pixels_outside_masks": mask_stats,
        "margin_dp": round(33.0 - max_r_dp, 3),
    })

    # ---- G5: round icon clipping ------------------------------------------ #
    round_stats = []
    round_bad = []
    for dens, px in gen.LEGACY_DENSITIES.items():
        p = BRAND / f"derived/launcher/round/mipmap-{dens}/ic_launcher_round.png"
        im = Image.open(p).convert("RGBA")
        al = pix(im.split()[3])
        outside = 0
        for y in range(im.height):
            for x in range(im.width):
                if al[y * im.width + x] > 16:
                    if math.hypot(x + 0.5 - im.width / 2, y + 0.5 - im.height / 2) > im.width / 2:
                        outside += 1
        corners = [al[0], al[im.width - 1], al[(im.height - 1) * im.width], al[-1]]
        rec = {"density": dens, "px": px, "opaque_outside_circle": outside, "corner_alpha": corners}
        round_stats.append(rec)
        if outside != 0 or max(corners) != 0:
            round_bad.append(rec)
    gate("G5", "round-icon-clipping", "PASS" if not round_bad else "FAIL", {
        "icons": round_stats,
        "failures": round_bad,
    })

    # ---- G6: monochrome alpha mask ---------------------------------------- #
    mono = Image.open(BRAND / "derived/launcher/adaptive/ic_launcher_monochrome.png").convert("RGBA")
    m_data = pix(mono)
    nonwhite = 0
    opaque = 0
    for r, g, b, al in m_data:
        if al > 0:
            opaque += 1
            # single-colour mask: neutral grey/white only (rounding 250..255 allowed)
            if not (r == g == b and r >= 250):
                nonwhite += 1
    # alpha IoU vs foreground alpha (same geometry, silhouette = union mask)
    fg_alpha = pix(fg.split()[3])
    mono_alpha = pix(mono.split()[3])
    inter = sum(1 for i in range(sz * sz) if fg_alpha[i] > 128 and mono_alpha[i] > 128)
    union = sum(1 for i in range(sz * sz) if fg_alpha[i] > 128 or mono_alpha[i] > 128)
    iou = inter / union if union else 0.0
    svg_txt = (BRAND / "derived/launcher/adaptive/ic_launcher_monochrome.svg").read_text(encoding="utf-8")
    svg_paths = svg_txt.count("<path")
    svg_fill = 'fill="#FFFFFF"' in svg_txt
    ok = nonwhite == 0 and opaque > 0 and iou >= 0.99 and svg_paths == 1 and svg_fill
    gate("G6", "monochrome-alpha-mask", "PASS" if ok else "FAIL", {
        "monochrome_png": "brand/v1.1/derived/launcher/adaptive/ic_launcher_monochrome.png",
        "opaque_pixels": opaque,
        "non_white_opaque_pixels": nonwhite,
        "alpha_iou_vs_foreground": round(iou, 5),
        "svg_path_count": svg_paths,
        "svg_single_white_fill": svg_fill,
        "note": "monochrome and notification icons are single-colour alpha masks (white fill), never the full-colour logo",
    })

    # ---- G7: loading reference fidelity ----------------------------------- #
    ref = Image.open(src_load).convert("RGB")
    render = Image.open(BRAND / "derived/loading/previews/loading_reference_layout_2048.png").convert("RGB")

    def bands(img):
        w, h = img.size
        px = img.load()
        rows = []
        for y in range(h):
            c = 0
            for x in range(0, w, 4):
                r, g, b = px[x, y]
                if max(r, g, b) > 40:
                    c += 1
            rows.append(c)
        out = []
        inb = False
        start = 0
        for y, c in enumerate(rows):
            if c > 2 and not inb:
                inb = True
                start = y
            elif c <= 2 and inb:
                inb = False
                out.append((start, y - 1))
        if inb:
            out.append((start, h - 1))
        return [b for b in out if b[1] - b[0] > 4]

    ref_bands = bands(ref)
    ren_bands = bands(render)

    def band_close(rb, tb, tol=14):
        if len(rb) != len(tb):
            return False
        return all(abs(a0 - b0) <= tol and abs(a1 - b1) <= tol for (a0, a1), (b0, b1) in zip(rb, tb))

    # mark region MAE
    x0, y0, x1, y1 = gen.REF["mark"]
    mae_sum = 0
    mae_n = 0
    rpx = ref.load()
    npx = render.load()
    for y in range(y0, y1 + 1, 2):
        for x in range(x0, x1 + 1, 2):
            a1 = rpx[x, y]
            a2 = npx[x, y]
            mae_sum += abs(a1[0] - a2[0]) + abs(a1[1] - a2[1]) + abs(a1[2] - a2[2])
            mae_n += 3
    mark_mae = mae_sum / mae_n
    # ink-mask IoU of the mark region (structural fidelity, robust to JPEG noise)
    ink_inter = 0
    ink_union = 0
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            a1 = rpx[x, y]
            a2 = npx[x, y]
            i1 = max(a1) > 128
            i2 = max(a2) > 128
            if i1 and i2:
                ink_inter += 1
            if i1 or i2:
                ink_union += 1
    ink_iou = ink_inter / ink_union if ink_union else 0.0
    # colour presence in render
    colors = {"white": 0, "red": 0, "gray": 0}
    for y in range(0, 2048, 2):
        for x in range(0, 2048, 2):
            r, g, b = npx[x, y]
            if r > 240 and g > 240 and b > 240:
                colors["white"] += 1
            elif r > 220 and g < 90 and b < 90:
                colors["red"] += 1
            elif 120 < r < 170 and abs(r - g) < 12 and abs(g - b) < 12:
                colors["gray"] += 1
    strings_ok = (gen.LOADING_TEXT["wordmark_regular"] + gen.LOADING_TEXT["wordmark_bold"] == "DeepSHU"
                  and gen.LOADING_TEXT["line1"] == "deepseek"
                  and gen.LOADING_TEXT["line2"] == "uncensored"
                  and gen.LOADING_TEXT["tagline"] == "Your DeepSeek Harness, in your pocket.")
    ok = band_close(ref_bands, ren_bands) and mark_mae < 12.0 and ink_iou >= 0.85 and all(v > 100 for v in colors.values()) and strings_ok
    gate("G7", "loading-reference-fidelity", "PASS" if ok else "FAIL", {
        "reference_bands_y": ref_bands,
        "render_bands_y": ren_bands,
        "band_tolerance_px": 14,
        "mark_region_mae_rgb": round(mark_mae, 3),
        "mark_ink_iou": round(ink_iou, 4),
        "color_pixel_counts_sampled": colors,
        "text_strings": ["DeepSHU (Deep regular, SHU bold)", "deepseek (white)", "uncensored (red)", "Your DeepSeek Harness, in your pocket. (gray)"],
        "strings_exact": strings_ok,
        "preview_sizes": ["720x1280", "1080x1920", "1080x2400", "1440x3200"],
        "background": "#0B0C0F (app ink black; owner reference is #000000)",
    })

    # ---- G8: reproducibility ---------------------------------------------- #
    if args.skip_repro:
        gate("G8", "reproducibility", "NOT RUN", {"reason": "--skip-repro"})
    else:
        with tempfile.TemporaryDirectory(prefix="branding-repro-") as td:
            out = Path(td)
            # source assets + manifest must exist in the alternate root so the
            # regenerated SHA256SUMS covers the same file set
            (out / "source").mkdir(parents=True, exist_ok=True)
            for s in (src_logo, src_load):
                (out / "source" / s.name).write_bytes(s.read_bytes())
            (out / "branding-manifest.json").write_text(manifest_path.read_text(encoding="utf-8"), encoding="utf-8")
            r = subprocess.run([sys.executable, str(HERE / "generate_assets_v1_1.py"), "--out-root", str(out)],
                               capture_output=True, text=True)
            if r.returncode != 0:
                gate("G8", "reproducibility", "FAIL", {"reason": "regeneration failed", "stderr": r.stderr[-2000:]})
            else:
                sums_a = (BRAND / "SHA256SUMS").read_text(encoding="utf-8")
                sums_b = (out / "SHA256SUMS").read_text(encoding="utf-8")
                diffs = []
                for line in sums_b.splitlines():
                    h, rel = line.split("  ", 1)
                    p = BRAND / rel
                    if not p.exists() or sha256_file(p) != h:
                        diffs.append(rel)
                ok = sums_a == sums_b and not diffs
                gate("G8", "reproducibility", "PASS" if ok else "FAIL", {
                    "regenerated_files": len(sums_b.splitlines()),
                    "sha256sums_identical": sums_a == sums_b,
                    "file_hash_diffs": diffs,
                    "sha256sums_sha256": sha256_file(BRAND / "SHA256SUMS"),
                })

    # ---- G9: no blue whale ------------------------------------------------- #
    blue_hits = []
    for rec in derived:
        p = ROOT / rec["path"]
        if rec["format"] == "png":
            n = check_blue(Image.open(p))
            if n:
                blue_hits.append({"id": rec["id"], "blue_pixels": n})
        elif rec["format"] == "svg":
            txt = p.read_text(encoding="utf-8")
            for m in __import__("re").finditer(r'fill="(#[0-9A-Fa-f]{6})"', txt):
                rgb = gen.hex_to_rgb(m.group(1))
                if rgb[2] > 150 and rgb[2] - rgb[0] > 40 and rgb[2] - rgb[1] > 40:
                    blue_hits.append({"id": rec["id"], "blue_fill": m.group(1)})
    gate("G9", "no-blue-whale", "PASS" if not blue_hits else "FAIL", {
        "assets_checked": len(derived),
        "blue_pixel_or_fill_hits": blue_hits,
        "rule": "blue-dominant pixel: b>150 and b-r>40 and b-g>40",
    })

    # ---- G10: git diff --check -------------------------------------------- #
    r = subprocess.run(["git", "-C", str(ROOT), "diff", "--check"], capture_output=True, text=True)
    r2 = subprocess.run(["git", "-C", str(ROOT), "diff", "--cached", "--check"], capture_output=True, text=True)
    ok = r.returncode == 0 and r2.returncode == 0
    gate("G10", "git-diff-check", "PASS" if ok else "FAIL", {
        "diff_check_exit": r.returncode,
        "diff_check_output": r.stdout.strip(),
        "cached_diff_check_exit": r2.returncode,
        "cached_diff_check_output": r2.stdout.strip(),
    })

    # ---- G11: scope restriction ------------------------------------------- #
    # Scope is the whole Phase 02 change set: committed diff vs the Phase 01
    # commit plus anything still uncommitted in the worktree.
    st = subprocess.run(["git", "-C", str(ROOT), "status", "--porcelain", "-uall"], capture_output=True, text=True)
    changed = []
    for line in st.stdout.splitlines():
        if not line.strip():
            continue
        path = line[3:].strip()
        if " -> " in path:
            path = path.split(" -> ")[-1]
        changed.append(path)
    phase01 = "b6ed3f56579034712d122266e93ab8c573708eb3"
    has_phase01 = subprocess.run(["git", "-C", str(ROOT), "cat-file", "-e", phase01 + "^{commit}"],
                                 capture_output=True).returncode == 0
    if has_phase01:
        dd = subprocess.run(["git", "-C", str(ROOT), "diff", "--name-only", phase01 + "..HEAD"],
                            capture_output=True, text=True)
        for p in dd.stdout.splitlines():
            if p.strip() and p.strip() not in changed:
                changed.append(p.strip())
    changed = [p for p in changed if "__pycache__" not in p and not p.endswith(".pyc")]
    changed.sort()
    outside = [p for p in changed if not any(p == pre or p.startswith(pre) for pre in ALLOWED_SCOPE_PREFIXES)]
    # forbidden paths: app source, sharedUi, gradle, acceptance docs
    forbidden = [p for p in changed if p.startswith(("app/", "sharedUi/", "build.gradle", "gradle/"))]
    ok = not outside and not forbidden
    gate("G11", "scope-restriction", "PASS" if ok else "FAIL", {
        "changed_paths": changed,
        "allowed_prefixes": list(ALLOWED_SCOPE_PREFIXES),
        "outside_scope": outside,
        "forbidden_paths": forbidden,
    })

    # ---- write results ---------------------------------------------------- #
    verdict = "PASS" if all(g["status"] == "PASS" for g in gates) else "FAIL"
    out = {
        "schema": "deepshu-branding-phase02-gates/1",
        "branding_version": "1.1",
        "phase": "02",
        "verdict": verdict,
        "gates": gates,
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for g in gates:
        print(f"{g['status']:7s} {g['id']} {g['name']}")
    print(f"VERDICT: {verdict}")
    return 0 if verdict == "PASS" else 1


def gen_mask_circle(sz):
    from PIL import ImageDraw
    m = Image.new("L", (sz, sz), 0)
    d = ImageDraw.Draw(m)
    r = sz * (72 / 108) / 2
    d.ellipse((sz / 2 - r, sz / 2 - r, sz / 2 + r, sz / 2 + r), fill=255)
    return m


def gen_mask_squircle(sz, n=5.0):
    m = Image.new("L", (sz, sz), 0)
    px = m.load()
    a = sz * (72 / 108) / 2
    c = sz / 2
    for y in range(sz):
        for x in range(sz):
            if abs((x - c) / a) ** n + abs((y - c) / a) ** n <= 1.0:
                px[x, y] = 255
    return m


def gen_mask_rounded_square(sz):
    from PIL import ImageDraw
    m = Image.new("L", (sz, sz), 0)
    d = ImageDraw.Draw(m)
    a = sz * (72 / 108) / 2
    r = sz * (16 / 108)
    d.rounded_rectangle((sz / 2 - a, sz / 2 - a, sz / 2 + a, sz / 2 + a), radius=r, fill=255)
    return m


if __name__ == "__main__":
    raise SystemExit(main())
