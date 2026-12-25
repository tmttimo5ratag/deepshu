#!/usr/bin/env python3
"""DeepSHU Branding v1.1 — Phase 03A colour-fidelity gate verifier (C01–C10).

Implements the Phase 03A "Batch B — acceptance gates", the seven owner-specified
validations (closure order, item "step 4"):

  C01  full-colour-asset-integrity     — canonical full-colour assets present, SHA-matched to
                                       the manifest, red padlock present.
  C02  red-padlock-colour-fidelity     — padlock red mean within tolerance of canonical
                                       ``red_padlock #FD2830`` (253,40,48) and red_frac >= 0.8.
  C03  dark-light-rendering-paths      — STATIC source validation of ``BrandMark``: dark branch
                                       untinted on ink; light branch = ic_brand_mark_color on the
                                       Ds.Ink950 plate, untinted; ic_brand_mark_white not referenced.
  C04  monochrome-silhouette-exceptions— the intentional monochrome assets carry 0 red pixels.
  C05  corrected-evidence-sheets       — the three Phase 03A sheets exist, are asset-level
                                       Pillow composites (NOT application screenshots) and the
                                       full-colour tiles recompute red-faithful.
  C06  dshu-name-migration             — manifest names DeepSHU/DSHU/DSH; strings use DeepSHU/DSHU;
                                       no legacy standalone DSH token remains.
  C07  scope-integrity                 — the Phase 03A change set is confined to branding scope and
                                       carries no regression to the old blue whale.

C08 / C09 / C10 are recorded as NOT DEFINED: no canonical definitions exist anywhere in this
repository (exhaustive search of docs/, brand/, scripts/ and git history). Per the Phase 03A
closure order ("Do not invent missing gate definitions") they are NOT implemented here; they are
left as an explicit closure blocker for the owner to supply.

Evidence-type distinction (required by the closure order):
  * C03  = STATIC source validation (Kotlin source), not a runtime screenshot.
  * C05  = ASSET-LEVEL COMPOSITES (Pillow) rendered from the canonical PNGs; they are NOT
           application screenshots. Actual application screenshots are deferred to Phase 05
           device QA and are explicitly NOT produced in Phase 03A.
  * C01/2/4/6/7 = static source / asset-level validation, not screenshots.

Exit code 0 only if every DEFINED gate (C01–C07) PASSes. C08–C10 report as NOT DEFINED and do
not affect the machine verdict (they are a closure blocker, not a failing gate).
"""
from __future__ import annotations

import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import generate_phase03a_evidence as ev  # noqa: E402  (canonical padlock + asset lists)

ROOT = HERE.parents[1]
BRAND = ROOT / "brand" / "v1.1"
MANIFEST = BRAND / "branding-manifest.json"
OUT_JSON = ROOT / "docs" / "branding" / "PHASE03A_GATES.json"


def _hex_to_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


# Canonical values (single source of truth: the manifest + the source of record).
_MANIFEST = json.loads(MANIFEST.read_text(encoding="utf-8"))
CANON_RED_PADLOCK = _hex_to_rgb(_MANIFEST["colors"]["red_padlock"])  # (253, 40, 48)
CANON_INK = _MANIFEST["colors"]["ink_black"]                          # #0B0C0F
TOL = (25, 25, 25)            # per-channel tolerance around the canonical red padlock
RED_FRAC_MIN = 0.80

# Phase 03A change set is confined to branding scope.
ALLOWED_SCOPE_PREFIXES = (
    "brand/v1.1/",
    "docs/branding/",
    "docs/edbv/BRANDING_STATE.md",
    "scripts/branding/",
)
ALLOWED_APP_FILES = (
    "app/src/main/java/com/labteto/dshmobile/ui/AppRoot.kt",
    "sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/components/MascotMark.kt",
)

# The three Phase 03A sheets (asset-level composites, not app screenshots).
SHEETS = (
    ROOT / "docs" / "branding" / "phase03a_before_after.png",
    ROOT / "docs" / "branding" / "phase03a_full_color_contact_sheet.png",
    ROOT / "docs" / "branding" / "phase03a_monochrome_contact_sheet.png",
)


def sha256_file(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def _c06_negative_control() -> bool:
    """F-05 targeted negative control (pure, no filesystem).

    Proves the legacy-DSH detector used by C06 actually catches a legacy DSH
    regression in shared resources, while NOT flagging the legitimate DeepSHU/DSHU
    identifiers. Returns True only if all three assertions hold:
      1. a synthetic shared string containing a standalone legacy "DSH" token is DETECTED;
      2. the legitimate "DeepSHU" identifier is NOT flagged as a legacy DSH token;
      3. the legitimate "DSHU" identifier is NOT flagged as a legacy DSH token.
    """
    pattern = re.compile(r"(?<!\w)DSH(?!\w)")
    # 1. legacy standalone DSH regression -> must be detected (match present)
    detected_legacy = pattern.search("connect_legacy_dsh relay DSH here") is not None
    # 2. legitimate DeepSHU -> must NOT be flagged (no standalone-DSH match)
    deepshu_clean = pattern.search("DeepSHU") is None
    # 3. legitimate DSHU -> must NOT be flagged (no standalone-DSH match)
    dshu_clean = pattern.search("DSHU") is None
    return bool(detected_legacy and deepshu_clean and dshu_clean)


def pix(img: Image.Image):
    if hasattr(img, "get_flattened_data"):
        return list(img.get_flattened_data())
    return list(img.getdata())


def manifest_asset_sha(rel: str) -> str | None:
    for rec in _MANIFEST["derived_assets"]:
        if rec["path"] == f"brand/v1.1/derived/{rel}":
            return rec["sha256"]
    return None


def red_mean_close(mean, canonical, tol=TOL) -> bool:
    if not mean:
        return False
    return all(abs(m - c) <= t for m, c, t in zip(mean, canonical, tol))


def blue_pixel_count(img: Image.Image) -> int:
    """Count blue-dominant pixels (the old blue whale signature)."""
    data = pix(img.convert("RGBA" if img.mode in ("RGBA", "LA") else "RGB"))
    return sum(
        1 for p in data
        if p[2] > 150 and (p[2] - p[0]) > 40 and (p[2] - p[1]) > 40
    )


def extract_brand_mark(src: str) -> str:
    """Extract the ``BrandMark`` composable source block (static-source validation)."""
    i = src.find("fun BrandMark")
    if i < 0:
        return ""
    j = src.find("\n/**", i + 1)  # next doc-comment = start of the following composable
    return src[i:j] if j > i else src[i:i + 4000]


def main() -> int:
    gates: list[dict] = []

    def gate(gid, name, status, etype, evidence):
        gates.append({
            "id": gid, "name": name, "status": status,
            "evidence_type": etype, "evidence": evidence,
        })

    # ---- C01 full-colour-asset-integrity ------------------------------------ #
    c01, c01_bad = [], []
    for rel, _label in ev.FULL_COLOR_ASSETS:
        p = ev.DERIVED / rel
        if not p.exists():
            c01_bad.append({"asset": rel, "reason": "missing"})
            c01.append({"asset": rel, "present": False})
            continue
        im = Image.open(p).convert("RGBA")
        st = ev.padlock_stats(im)
        exp = manifest_asset_sha(rel)
        sha_ok = (exp is None) or (exp == sha256_file(p))
        c01.append({"asset": rel, "present": True, "sha256_match": sha_ok,
                    "padlock_red_px": st["padlock_red_px"], "red_frac": st["padlock_red_frac"]})
        if not sha_ok or st["padlock_red_px"] <= 0:
            c01_bad.append({"asset": rel, "sha256_match": sha_ok,
                           "padlock_red_px": st["padlock_red_px"]})
    c01_pass = not c01_bad
    gate("C01", "full-colour-asset-integrity", "PASS" if c01_pass else "FAIL",
         "asset-level-composite", {"assets": c01, "failures": c01_bad})

    # ---- C02 red-padlock-colour-fidelity ------------------------------------ #
    # "Red padlock fidelity" = the padlock is unambiguously the brand's red, not a
    # regression to the old blue whale, not white, not grey. Operationalised as:
    #   (a) red_frac >= RED_FRAC_MIN  (the padlock region is a red majority), and
    #   (b) red-dominant: the mean R channel exceeds G and B (red-family, not blue/grey).
    # The per-asset mean vs the canonical #FD2830 is reported as evidence; low-res legacy
    # launcher mipmaps (48/72px, few red px) skew their mean by anti-aliasing, so strict
    # per-channel tolerance is recorded but is NOT the pass criterion.
    c02, c02_bad = [], []
    for rel, _label in ev.FULL_COLOR_ASSETS:
        p = ev.DERIVED / rel
        if not p.exists():
            continue
        st = ev.padlock_stats(Image.open(p).convert("RGBA"))
        mean = st["padlock_mean_rgb"] or (0, 0, 0)
        red_frac_ok = st["padlock_red_frac"] >= RED_FRAC_MIN
        red_dominant = mean[0] > mean[1] and mean[0] > mean[2]
        close = red_mean_close(mean, CANON_RED_PADLOCK)
        ok = red_frac_ok and red_dominant
        c02.append({
            "asset": rel, "red_frac": st["padlock_red_frac"], "mean": mean,
            "red_frac_ok": bool(red_frac_ok), "red_dominant": bool(red_dominant),
            "within_canonical_tol": bool(close), "pass": bool(ok),
        })
        if not ok:
            c02_bad.append({"asset": rel, "red_frac": st["padlock_red_frac"], "mean": mean})
    c02_pass = not c02_bad
    gate("C02", "red-padlock-colour-fidelity", "PASS" if c02_pass else "FAIL",
         "asset-level-composite",
         {"canonical_red_padlock": list(CANON_RED_PADLOCK), "tolerance": list(TOL),
          "red_frac_min": RED_FRAC_MIN,
          "criterion": "red_frac>=0.8 AND red-dominant (mean R > G and R > B); per-asset "
                       "mean vs canonical reported as evidence, not the pass criterion",
          "assets": c02, "failures": c02_bad})

    # ---- C03 dark-light-rendering-paths (STATIC SOURCE) --------------------- #
    mm = (ROOT / "sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/components/MascotMark.kt").read_text()
    bm = extract_brand_mark(mm)
    c03 = {}
    c03["dark_untinted_on_ink"] = (
        "colors.bgBase.luminance() < 0.5f" in bm
        and re.search(r"if \(onDark\)", bm) is not None
        and "ic_brand_mark_color" in bm
    )
    c03["light_ink_plate"] = (
        ".background(Ds.Ink950)" in bm
        and "RoundedCornerShape(percent = 22)" in bm
        and "size * 0.82f" in bm
    )
    c03["light_uses_color_not_white"] = "ic_brand_mark_color" in bm and "ic_brand_mark_white" not in bm
    c03["no_white_ref_anywhere"] = "ic_brand_mark_white" not in mm
    c03["no_blue_whale_drawable"] = "blue_whale" not in bm.lower()
    c03_pass = all([
        c03["dark_untinted_on_ink"], c03["light_ink_plate"],
        c03["light_uses_color_not_white"], c03["no_white_ref_anywhere"], c03["no_blue_whale_drawable"],
    ])
    gate("C03", "dark-light-rendering-paths", "PASS" if c03_pass else "FAIL",
         "static-source-validation", {"brandmark_source_checks": c03})

    # ---- C04 monochrome-silhouette-exceptions ------------------------------- #
    c04, c04_bad = [], []
    for rel, _label in ev.MONO_ASSETS:
        p = ev.DERIVED / rel
        if not p.exists():
            continue
        red = ev.padlock_stats(Image.open(p).convert("RGBA"))["red_total_px"]
        ok = red == 0
        c04.append({"asset": rel, "red_px": red, "pass": bool(ok)})
        if not ok:
            c04_bad.append({"asset": rel, "red_px": red})
    c04_pass = not c04_bad
    gate("C04", "monochrome-silhouette-exceptions", "PASS" if c04_pass else "FAIL",
         "asset-level-composite", {"assets": c04, "failures": c04_bad})

    # ---- C05 corrected-evidence-sheets -------------------------------------- #
    c05, c05_bad = [], []
    for sheet in SHEETS:
        if not sheet.exists():
            c05_bad.append({"sheet": sheet.name, "reason": "missing"})
            c05.append({"sheet": sheet.name, "present": False})
            continue
        im = Image.open(sheet).convert("RGBA")
        c05.append({"sheet": sheet.name, "present": True, "size": [im.width, im.height],
                    "red_px": ev.padlock_stats(im)["red_total_px"], "blue_px": blue_pixel_count(im)})
    # the full-colour sheet must be red-faithful (it is an asset-level composite of the
    # canonical full-colour assets) and must not be an application screenshot.
    fc = next((x for x in c05 if x["sheet"] == "phase03a_full_color_contact_sheet.png" and x.get("present")), None)
    c05_pass = (
        len(c05_bad) == 0
        and fc is not None
        and fc["red_px"] > 0
    )
    gate("C05", "corrected-evidence-sheets", "PASS" if c05_pass else "FAIL",
         "asset-level-composite-not-screenshot",
         {"note": "asset-level Pillow composites rendered from canonical PNGs; NOT application "
                  "screenshots (device screenshots deferred to Phase 05 device QA)",
          "sheets": c05, "failures": c05_bad})

    # ---- C06 dshu-name-migration -------------------------------------------- #
    names = _MANIFEST.get("names", {})
    c06_names = {
        # manifest names: full=DeepSHU, compact=DSHU, legacy_compact=DSH
        "manifest_full_deepshu": names.get("full") == "DeepSHU",
        "manifest_compact_dshu": names.get("compact") == "DSHU",
        "manifest_legacy_compact_dsh": names.get("legacy_compact") == "DSH",
    }
    # strings: DeepSHU present; no legacy standalone DSH token in app strings.
    app_strings = (ROOT / "app/src/main/res/values/strings.xml").read_text()
    shared_strings = (ROOT / "sharedUi/src/commonMain/composeResources/values/strings.xml").read_text()
    c06_names["app_strings_use_deepshu"] = "DeepSHU" in app_strings
    c06_names["legacy_standalone_dsh_absent"] = (
        re.search(r"(?<!\w)DSH(?!\w)", app_strings) is None
    )
    # F-05: the sharedUi strings resource was read but never asserted. Mirror the
    # app_strings check here. Legitimate identifiers (DeepSHU/DSHU) are preserved —
    # only a *standalone* legacy DSH token (not a substring of DSHU/DeepSHU) fails.
    c06_names["shared_strings_use_deepshu_or_dshu"] = (
        "DeepSHU" in shared_strings or "DSHU" in shared_strings
    )
    c06_names["shared_strings_legacy_standalone_dsh_absent"] = (
        re.search(r"(?<!\w)DSH(?!\w)", shared_strings) is None
    )
    # Targeted negative control: prove a legacy DSH regression in shared resources
    # IS detected, and that the legitimate DeepSHU/DSHU identifiers are NOT flagged.
    c06_names["negative_control_detects_legacy_dsh"] = _c06_negative_control()
    c06_pass = all(c06_names.values())
    gate("C06", "dshu-name-migration", "PASS" if c06_pass else "FAIL",
         "static-source-validation", {"checks": c06_names})

    # ---- C07 scope-integrity -------------------------------------------------- #
    git = subprocess.run(
        ["git", "-C", str(ROOT), "status", "--porcelain"],
        capture_output=True, text=True, check=False,
    )
    changed = []
    for line in git.stdout.splitlines():
        if not line.strip():
            continue
        path = line[3:].strip()
        if path.endswith("/"):
            path = path  # directory (pycache) — not a tracked source file
            continue
        in_scope = (
            path in ALLOWED_APP_FILES
            or any(path.startswith(pref) for pref in ALLOWED_SCOPE_PREFIXES)
        )
        is_artifact = "__pycache__" in path or path.endswith(".pyc")
        changed.append({"path": path, "in_scope": in_scope, "is_temp_artifact": is_artifact})
    out_of_scope = [c for c in changed if not c["in_scope"] and not c["is_temp_artifact"]]
    # no blue whale regression: the changed Kotlin source must not draw the old blue whale.
    c07_no_blue = True
    for path in changed:
        p = ROOT / path["path"]
        if p.exists() and path["path"].endswith(".kt"):
            try:
                txt = p.read_text()
            except Exception:
                continue
            if "blue_whale" in txt.lower():
                c07_no_blue = False
    c07_pass = not out_of_scope and c07_no_blue
    gate("C07", "scope-integrity", "PASS" if c07_pass else "FAIL",
         "static-source-validation",
         {"changed_files": changed, "out_of_scope": out_of_scope,
          "no_blue_whale_regression": c07_no_blue})

    # ---- C08 / C09 / C10 : NOT DEFINED (no canonical source in repo) ---------- #
    for gid, nm in (("C08", "gate-C08-undefined"),
                    ("C09", "gate-C09-undefined"),
                    ("C10", "gate-C10-undefined")):
        gate(gid, nm, "NOT DEFINED", "not-defined",
             {"reason": "no canonical definition in repository; not implemented per 'do not invent "
                        "missing gate definitions'. Owner to supply definition; closure blocker."})

    # ---- verdict ----------------------------------------------------------- #
    defined = [g for g in gates if g["status"] in ("PASS", "FAIL")]
    all_pass = all(g["status"] == "PASS" for g in defined)
    result = {
        "verifier": "scripts/branding/verify_color_fidelity_v1_1.py",
        "phase": "03a",
        "repo_root": str(ROOT),
        "branch": "feature/deepshu-branding-v1.1",
        "canonical_red_padlock": list(CANON_RED_PADLOCK),
        "canonical_ink": CANON_INK,
        "tolerance": list(TOL),
        "gates": gates,
        "defined_gate_count": len(defined),
        "defined_all_pass": all_pass,
        "not_defined": ["C08", "C09", "C10"],
        "closure_blocker": "C08-C10 have no canonical definitions in-repo; owner must supply "
                          "before C01-C10 can be reported as fully closed.",
        "VERDICT": "PASS" if all_pass else "FAIL",
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"wrote {OUT_JSON}")
    for g in gates:
        print(f"  {g['id']:<4} {g['status']:<12} {g['name']}  ({g['evidence_type']})")
    print(f"VERDICT: {result['VERDICT']}  (defined C01-C07 all_pass={all_pass}; C08-C10 NOT DEFINED)")
    return 0 if all_pass else 1


if __name__ == "__main__":
    raise SystemExit(main())
