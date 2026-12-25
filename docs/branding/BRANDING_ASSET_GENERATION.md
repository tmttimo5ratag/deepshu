# BRANDING ASSET GENERATION — DeepSHU Branding v1.1, Phase 02 (B2)

Status: **PHASE 02 PASS — READY FOR PHASE 03**
Generated: 2026-12-25 (WIB)
Branch: `feature/deepshu-branding-v1.1`
Baseline (accepted G7 SHA): `cdbbb63a1efb3522a1854b06e104e43bcb955677`
Phase 01 commit (HEAD at Phase 02 start): `b6ed3f56579034712d122266e93ab8c573708eb3`

## 1. Scope

Phase 02 produces the canonical derived asset set from the two owner-supplied
sources only. No runtime resource integration (Phase 03), no `applicationId` /
namespace change, no app logic change, no G7 acceptance change, no merge, no
push, no APK build.

## 2. Canonical sources (read-only, unchanged)

| Source | Size | SHA-256 |
|---|---|---|
| `brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg` | 2048×2048 | `83d167c68ec4bbddef6648d2ad84759a65c9867ccf27cf808f35ad7f9838259e` |
| `brand/v1.1/source/deepshu-loading-reference-owner.jpg` | 2048×2048 | `690a69a45edb120f0b8269d1e107a4ff1eb62812fa74a4952e82c8b833d5501d` |

Gate G1 re-hashes both files on every verifier run and fails on any mismatch.
The generator never writes to `brand/v1.1/source/`.

## 3. Generation method

Everything is derived from the owner pixels. Nothing is redrawn, no AI
generation, no external icon library.

1. **Mark extraction** (`extract_mark`): the owner logo is thresholded into
   white ink (whale + chain) and red ink (padlock); the mark bounding box is
   `(169, 456, 1879, 1591)` → 1711×1136 px, aspect 1.5062. A union silhouette
   mask (white ∪ red) is built for monochrome / notification / splash / mascot.
2. **Raster path**: every PNG is a premultiplied-alpha (`RGBa`) Lanczos resample
   of the owner mark crop, then flattened to the target background where the
   asset is opaque. Premultiplied resampling avoids dark fringes on the white
   whale against black.
3. **Vector path**: the mark masks are traced with marching squares on the
   half-pixel grid, simplified with Ramer–Douglas–Peucker (`eps = 0.4` px in
   source coordinates), and emitted as even-odd `<path>` fills (`#FEFEFE`
   white, `#FD2830` red padlock). The traced SVG is not hand-authored.
4. **Silhouette derivation** (monochrome, notification, mascot, white UI mark):
   single white fill with the union alpha mask — never the full-colour logo.
5. **Loading layout**: text is drawn with Liberation Sans (`Regular` for
   "Deep", `Bold` for "SHU", white `deepseek`, red `uncensored`, gray tagline)
   at the owner reference coordinates; the mark is the owner mark raster.
   No text is baked into `loading_mark.png` so Compose can render the strings
   itself (no duplication between raster and Compose).

### Tool and version

- Python 3.14.9
- Pillow 13.0.0
- Fonts: `LiberationSans-Regular.ttf`, `LiberationSans-Bold.ttf`
- Generator: `scripts/branding/generate_assets_v1_1.py`
- Verifier: `scripts/branding/verify_assets_v1_1.py`
- Visual QA probe: `scripts/branding/qa_layout_probe_v1_1.py` (diagnostic, not a gate)

Determinism: no timestamps, no randomness, sorted iteration order. Re-running
the generator reproduces byte-identical derived assets, manifest and
`SHA256SUMS` (gate G8).

## 4. Source → output mapping

| Derived id | Path | Format | Size | Mode / alpha | Source | Method |
|---|---|---|---|---|---|---|
| `logo-svg` | `derived/logo/deepshu-logo.svg` | svg | 1711×1136 | vector, alpha | owner logo | marching-squares trace, even-odd |
| `logo-png` | `derived/logo/deepshu-logo.png` | png | 1024×1024 | RGBA | owner logo | premultiplied Lanczos, 32 px pad |
| `logo-on-black-png` | `derived/logo/deepshu-logo-on-black.png` | png | 1024×1024 | RGB | owner logo | flattened on `#0B0C0F` |
| `adaptive-foreground-svg` | `derived/launcher/adaptive/ic_launcher_foreground.svg` | svg | 108×108 | vector, alpha | owner logo | trace, mark scaled to 66dp safe zone |
| `adaptive-foreground-png` | `derived/launcher/adaptive/ic_launcher_foreground.png` | png | 432×432 | RGBA | owner logo | 4× of 108dp viewport |
| `adaptive-monochrome-svg` | `derived/launcher/adaptive/ic_launcher_monochrome.svg` | svg | 108×108 | vector, alpha | silhouette | single white fill |
| `adaptive-monochrome-png` | `derived/launcher/adaptive/ic_launcher_monochrome.png` | png | 432×432 | RGBA | silhouette | single white fill |
| `adaptive-preview-circle` | `derived/launcher/adaptive/preview/ic_launcher_adaptive_circle.png` | png | 432×432 | RGB | fg + bg | 72dp circle mask |
| `adaptive-preview-squircle` | `derived/launcher/adaptive/preview/ic_launcher_adaptive_squircle.png` | png | 432×432 | RGB | fg + bg | 72dp superellipse (n=5) |
| `adaptive-preview-rounded_square` | `derived/launcher/adaptive/preview/ic_launcher_adaptive_rounded_square.png` | png | 432×432 | RGB | fg + bg | 72dp rounded square r=16dp |
| `adaptive-preview-safezone` | `derived/launcher/adaptive/preview/ic_launcher_foreground_safezone.png` | png | 432×432 | RGB | fg | 66dp safe-zone + 72dp visible guides |
| `legacy-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}` | `derived/launcher/legacy/mipmap-*/ic_launcher.png` | png | 48/72/96/144/192 | RGB | logo on black | Lanczos, 8% pad |
| `round-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}` | `derived/launcher/round/mipmap-*/ic_launcher_round.png` | png | 48/72/96/144/192 | RGBA | logo on black | circle mask, transparent corners |
| `splash-icon` | `derived/splash/splash_icon.png` | png | 512×512 | RGBA | logo | mark ≤ 0.32 of canvas radius, transparent bg |
| `loading-mark` | `derived/loading/loading_mark.png` | png | 512×512 | RGBA | logo | mark only, no text |
| `mascot-mark` | `derived/internal/mascot_mark.png` | png | 512×512 | RGBA | silhouette | white silhouette |
| `ui-brand-mark-color` | `derived/ui/ic_brand_mark_color.png` | png | 256×256 | RGBA | logo | full colour, transparent bg |
| `ui-brand-mark-white` | `derived/ui/ic_brand_mark_white.png` | png | 256×256 | RGBA | silhouette | white silhouette |
| `notification-{mdpi..xxxhdpi}` | `derived/notification/mipmap-*/ic_notification_small.png` | png | 24/36/48/72/96 | RGBA | silhouette | white alpha mask, 24dp |
| `notification-svg` | `derived/notification/ic_notification_small.svg` | svg | 24×24 | vector, alpha | silhouette | single white fill |
| `loading-reference-layout` | `derived/loading/previews/loading_reference_layout_2048.png` | png | 2048×2048 | RGB | logo + reference | owner reference coordinates |
| `loading-preview-{720x1280,1080x1920,1080x2400,1440x3200}` | `derived/loading/previews/loading_*.png` | png | 4 sizes | RGB | layout | centred block, proportional scale |
| `preview-loading-compare` | `derived/preview/loading-reference-vs-render.png` | png | 4156×2168 | RGB | both | side-by-side, same scale |
| `preview-contact-sheet` | `derived/preview/contact-sheet.png` | png | 2400×3560 | RGB | all | audit sheet, 29 tiles |
| `preview-contact-sheet-layout` | `derived/preview/contact-sheet-layout.json` | json | — | — | — | tile geometry for the QA probe |

Full per-asset SHA-256, dimensions, mode, alpha flag, description, target and
method are in `brand/v1.1/branding-manifest.json` → `derived_assets` (40 records).
`brand/v1.1/SHA256SUMS` lists 43 files (40 derived + 2 sources + manifest).

## 5. Android resource rules applied

- **Adaptive icon**: foreground is a 108dp viewport; the mark is scaled so its
  largest ink radius is 32.664 dp — inside the 66dp safe-zone circle (radius
  33 dp) and inside the 72dp visible circle. Background is the flat `#0B0C0F`
  ink black (no gradient, no blue).
- **Monochrome / themed icon**: single white fill + union alpha mask, 1 path.
  Never the full-colour logo. `alpha_iou_vs_foreground = 1.0`.
- **Notification small icon**: single white silhouette, 24dp baseline with
  per-density PNGs + vector; alpha mask only, no colour.
- **Round icon**: circle mask with transparent corners (corner alpha `0,0,0,0`
  at every density), 0 opaque pixels outside the circle.
- **Splash**: `splash_icon.png` on `#0B0C0F` (the light-mode paper splash is a
  Phase 03 runtime fix; the asset itself is dark-background safe).

## 6. Reproducibility

Commands (from the worktree root):

```
python3 scripts/branding/generate_assets_v1_1.py
python3 scripts/branding/verify_assets_v1_1.py
python3 scripts/branding/qa_layout_probe_v1_1.py
```

Regeneration test (gate G8): the generator is run into a scratch output root
and every file hash is compared against the committed tree — 43/43 identical,
`SHA256SUMS` sha256 `4781b5ee473a54dfbab0a8811788dc906f40ed80884d9b110f23a7355a29043d`.

## 7. Evidence gates

Machine-readable evidence: `docs/branding/PHASE02_GATES.json`.
Verdict: **PASS (11/11)**.

| Gate | Result | Key evidence |
|---|---|---|
| G1 original-owner-assets-unchanged | PASS | both source hashes match Phase 01 |
| G2 derived-assets-complete | PASS | 40 manifest entries = 40 files, 0 missing, 0 hash mismatch, 0 unlisted |
| G3 image-integrity | PASS | 39 image assets verified; SVG↔PNG ink IoU 0.976 / 0.940 / 0.940 / 0.964 |
| G4 adaptive-icon-safe-zone | PASS | max ink radius 32.664 dp ≤ 33 dp; 0 opaque px outside circle/squircle/rounded masks |
| G5 round-icon-clipping | PASS | 0 opaque px outside circle at all 5 densities |
| G6 monochrome-alpha-mask | PASS | 22003 opaque px, 0 non-white, alpha IoU 1.0 vs foreground, 1 path |
| G7 loading-reference-fidelity | PASS | bands within 14 px of reference, mark IoU 0.9919, strings exact |
| G8 reproducibility | PASS | 43 files byte-identical on regeneration |
| G9 no-blue-whale | PASS | 40 assets scanned, 0 blue-dominant pixels/fills |
| G10 git-diff-check | PASS | `git diff --check` clean (worktree + index) |
| G11 scope-restriction | PASS | only `brand/v1.1/**`, `docs/branding/**`, `docs/edbv/BRANDING_STATE.md`, `scripts/branding/**` |

## 8. Known notes

- Owner loading reference background is `#000000`; the derived loading previews
  use the app ink black `#0B0C0F` per the brand palette. This is recorded in
  G7 evidence and is intentional (Phase 03 Compose background must use
  `#0B0C0F`).
- `loading_reference_layout_2048.png` reproduces the owner's reference
  coordinates (mark top at y=512, not vertically centred); the four device
  previews are vertically centred blocks with equal top/bottom margins.
- The traced SVG is generated from the 2048 px source; it is a faithful
  outline trace, not a hand-drawn vector. IoU vs the raster is 0.94–0.98.
- `vision_analyze` was unavailable during part of the audit (provider
  timeouts); visual QA therefore relies on the layout probe + contact-sheet
  tile ink audit, both recorded in `BRANDING_VISUAL_QA.md`.
