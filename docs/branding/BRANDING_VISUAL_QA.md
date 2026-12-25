# BRANDING VISUAL QA — DeepSHU Branding v1.1, Phase 02 (B2)

Status: **PASS**
Date: 2026-12-25 (WIB)
Evidence: `docs/branding/PHASE02_GATES.json`, `brand/v1.1/derived/preview/contact-sheet.png`,
`brand/v1.1/derived/preview/loading-reference-vs-render.png`,
`brand/v1.1/derived/preview/contact-sheet-layout.json`

## 1. What was audited

- Contact sheet: 2400×3560, 29 tiles covering every derived asset (sources,
  traced SVG, logo PNG, adaptive previews, legacy + round densities,
  monochrome, notification, splash, loading mark, mascot, UI marks, four
  loading previews, reference comparison).
- Loading reference comparison: owner reference vs Phase 02 render at the
  reference coordinates (`loading-reference-vs-render.png`, 4156×2168).
- Layout probe: `scripts/branding/qa_layout_probe_v1_1.py` (diagnostic, not a
  gate) measuring ink bands, centering, gaps, margins, colour composition and
  mark aspect.

## 2. Loading screen — reference fidelity (gate G7)

Owner reference bands (y) vs render bands (y), 2048×2048 layout:

| Band | Reference | Render | Δ |
|---|---|---|---|
| mark (whale + padlock) | 512–1128 | 512–1128 | 0 |
| `DeepSHU` | 1223–1413 | 1221–1417 | 2–4 |
| `deepseek` / `uncensored` | 1461–1667 | 1463–1666 | 1–2 |
| tagline | 1711–1761 | 1710–1760 | 1 |

- Mark region MAE 7.615 RGB, ink IoU 0.9919.
- Text strings exact: `DeepSHU` (Deep regular, SHU bold), `deepseek` white,
  `uncensored` red, `Your DeepSeek Harness, in your pocket.` gray.
- Colour composition (sampled): white 84 799 px, red 7 473 px, gray 3 900 px,
  background `#0B0C0F` 948 499 px.
- No text baked into `loading_mark.png`; Compose renders the strings (no
  duplication).

### Layout probe — 2048 reference layout

| Band | y | height | width frac | centre error |
|---|---|---|---|---|
| mark | 510–1128 | 619 | 0.455 | −0.5 px |
| DeepSHU | 1221–1417 | 197 | 0.462 | +2.0 px |
| deepseek/uncensored | 1463–1666 | 204 | 0.294 | +1.5 px |
| tagline | 1710–1760 | 51 | 0.481 | −2.5 px |

Gaps 92 / 45 / 43 px (no overlap). Margins top 510 / bottom 287 px — this
layout reproduces the owner's reference coordinates, so it is intentionally
not vertically centred. Mark aspect: render 932×619 (1.5057) vs source
1.5062 → **0.03 % relative error** (no stretching).

### Layout probe — device previews

| Preview | Bands (y) | Gaps | Margins top/bottom | Block centre error | Max band centre error |
|---|---|---|---|---|---|
| 720×1280 | 420–637, 670–738, 755–825, 842–859 | 32/16/16 | 420 / 420 | −0.5 px | 1.0 px |
| 1080×1920 | 630–955, 1006–1108, 1134–1239, 1263–1289 | 50/25/23 | 630 / 630 | −0.5 px | 1.0 px |
| 1080×2400 | 870–1195, 1246–1348, 1374–1479, 1503–1529 | 50/25/23 | 870 / 870 | −0.5 px | 1.0 px |
| 1440×3200 | 1160–1594, 1662–1797, 1831–1973, 2004–2039 | 67/33/30 | 1160 / 1160 | −0.5 px | 2.0 px |

All four previews: block vertically centred to ≤ 0.5 px, every band centred
horizontally to ≤ 2 px, all gaps positive (no overlap), no band clipped by the
screen edge (margins ≥ 420 px).

## 3. Adaptive launcher — safe zone and mask clipping (gate G4)

- Foreground 432×432 (4× of the 108dp viewport).
- Max ink radius **32.664 dp** vs 33.0 dp safe-zone radius (66dp circle) →
  margin 0.336 dp.
- Opaque pixels outside the 66dp safe circle: **0**.
- Opaque pixels outside the 72dp visible circle: **0**.
- Opaque pixels outside each mask: circle 0, squircle 0, rounded square 0.
- Visual previews for the three masks are in
  `derived/launcher/adaptive/preview/`.

## 4. Round icon clipping (gate G5)

| Density | px | Opaque outside circle | Corner alpha |
|---|---|---|---|
| mdpi | 48 | 0 | 0,0,0,0 |
| hdpi | 72 | 0 | 0,0,0,0 |
| xhdpi | 96 | 0 | 0,0,0,0 |
| xxhdpi | 144 | 0 | 0,0,0,0 |
| xxxhdpi | 192 | 0 | 0,0,0,0 |

## 5. Monochrome / notification alpha mask (gate G6)

- `ic_launcher_monochrome.png`: 22 003 opaque px, **0 non-white** opaque px,
  alpha IoU vs foreground **1.0**, SVG has 1 path with a single white fill.
- `ic_notification_small.svg` + 5 density PNGs: single white silhouette,
  24dp baseline, alpha mask only.
- No full-colour logo is used in any monochrome or notification resource.

## 6. Image integrity (gate G3)

- 39 image assets verified (PNG open/verify, dimensions, mode, alpha flag
  match the manifest).
- Vector↔raster fidelity (ink IoU, ink-bbox normalised):

| SVG | PNG | Ink IoU |
|---|---|---|
| `deepshu-logo.svg` | `deepshu-logo.png` | 0.9758 |
| `ic_launcher_foreground.svg` | `ic_launcher_foreground.png` | 0.9404 |
| `ic_launcher_monochrome.svg` | `ic_launcher_monochrome.png` | 0.9404 |
| `ic_notification_small.svg` | `ic_notification_small.png` | 0.9643 |

The SVG↔PNG check was added after the first audit found empty `<path d="">`
output (marching-squares case table and viewBox handling were wrong). The
generator was fixed and the gate now fails on any empty/malformed SVG or a
fidelity drop below 0.85.

## 7. Contact sheet tile audit

29 tiles, **0 blank**. Ink fraction per tile ranges 0.049 (tall device
previews, mostly black background) to 0.337 (traced SVG). Full per-tile
numbers are produced by `qa_layout_probe_v1_1.py` → `contact_sheet_tiles`.

| Tile group | Ink fraction |
|---|---|
| source logo / loading reference | 0.236 / 0.106 |
| traced SVG / logo-on-black | 0.337 / 0.297 |
| adaptive previews (4) | 0.125 / 0.107 / 0.107 / 0.107 |
| monochrome | 0.108 |
| legacy densities | 0.216–0.248 |
| round icons | 0.198–0.231 |
| notification | 0.249–0.304 |
| splash / loading mark / mascot | 0.124 / 0.303 / 0.334 |
| UI marks | 0.325 / 0.325 |
| device previews | 0.049–0.060 |
| reference comparison | 0.101 |

## 8. Identity checks

- White whale, black background, broken chain, red padlock preserved; the
  blue whale is not reused (gate G9: 40 assets, 0 blue-dominant pixels/fills).
- No AI redraw: every raster is a resample of the owner mark; every vector is
  a trace of the owner mark masks.
- Owner originals untouched (gate G1).

## 9. Limitations

- `vision_analyze` timed out repeatedly during this audit (provider-side);
  one successful pass flagged the blank traced-SVG tile, which was then fixed
  and re-verified numerically. The owner should still eyeball the contact
  sheet — it is included in the evidence ZIP.
- Physical-device rendering of the adaptive icon masks is a Phase 03/04 item;
  Phase 02 validates geometry on the generated pixels only.
