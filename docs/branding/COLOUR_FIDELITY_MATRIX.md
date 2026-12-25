# COLOUR FIDELITY MATRIX — DeepSHU Branding v1.1 (Phase 03A)

Generated: 2026-12-25 (WIB)
Verifier: `scripts/branding/verify_color_fidelity_v1_1.py`
Canonical source: `brand/v1.1/branding-manifest.json`
Canonical red padlock: `#FD2830` = RGB (253, 40, 48)
Canonical ink plate: `#0B0C0F`

## Evidence-type distinction (required)

This matrix covers **asset-level composites** (the canonical derived PNGs) and
**static source validation** (Kotlin source). It does **not** cover actual
application screenshots: those are deferred to Phase 05 device QA and are
explicitly out of scope for Phase 03A.

## C01 — Full-colour asset integrity (PASS)

All 18 canonical full-colour assets are present, SHA-256 match the manifest, and
each contains a red padlock.

| Asset | Present | SHA match | Padlock red px | red_frac |
|---|---|---|---|---|
| `logo/deepshu-logo-on-black.png` | yes | yes | 18448 | 0.9991 |
| `logo/deepshu-logo.png` | yes | yes | 19749 | 0.9969 |
| `ui/ic_brand_mark_color.png` | yes | yes | 1377 | 0.9885 |
| `loading/loading_mark.png` | yes | yes | 5005 | 0.9958 |
| `splash/splash_icon.png` | yes | yes | 2040 | 0.9917 |
| `launcher/adaptive/ic_launcher_foreground.png` | yes | yes | 1298 | 0.9878 |
| `launcher/legacy/mipmap-mdpi/ic_launcher.png` | yes | yes | 29 | 0.9355 |
| `launcher/legacy/mipmap-hdpi/ic_launcher.png` | yes | yes | 63 | 0.9265 |
| `launcher/legacy/mipmap-xhdpi/ic_launcher.png` | yes | yes | 113 | 0.9826 |
| `launcher/legacy/mipmap-xxhdpi/ic_launcher.png` | yes | yes | 237 | 0.9834 |
| `launcher/legacy/mipmap-xxxhdpi/ic_launcher.png` | yes | yes | 438 | 0.9865 |
| `launcher/round/mipmap-mdpi/ic_launcher_round.png` | yes | yes | 25 | 0.9615 |
| `launcher/round/mipmap-hdpi/ic_launcher_round.png` | yes | yes | 49 | 0.9608 |
| `launcher/round/mipmap-xhdpi/ic_launcher_round.png` | yes | yes | 96 | 0.9505 |
| `launcher/round/mipmap-xxhdpi/ic_launcher_round.png` | yes | yes | 223 | 0.9738 |
| `launcher/round/mipmap-xxxhdpi/ic_launcher_round.png` | yes | yes | 399 | 0.9901 |
| `loading/previews/loading_1080x2400.png` | yes | yes | 4763 | 0.9915 |
| `loading/previews/loading_reference_layout_2048.png` | yes | yes | 17373 | 0.9988 |

## C02 — Red padlock colour fidelity (PASS)

Criterion: `red_frac >= 0.80` **and** red-dominant (mean R > G and R > B), i.e. the
padlock is unambiguously the brand's red and **not** a regression to the old blue
whale, not white, not grey. Per-asset mean vs canonical `#FD2830` is reported as
evidence (CIE76 deltaE); it is not the pass criterion.

| Asset | red_frac | mean RGB | CIE76 ΔE vs #FD2830 | within tol (±25/ch) | PASS |
|---|---|---|---|---|---|
| `logo/deepshu-logo-on-black.png` | 0.9991 | (248, 49, 50) | 3.68 | yes | PASS |
| `logo/deepshu-logo.png` | 0.9969 | (255, 50, 51) | 2.02 | yes | PASS |
| `ui/ic_brand_mark_color.png` | 0.9885 | (255, 53, 55) | 3.39 | yes | PASS |
| `loading/loading_mark.png` | 0.9958 | (255, 52, 53) | 2.71 | yes | PASS |
| `splash/splash_icon.png` | 0.9917 | (255, 53, 54) | 3.12 | yes | PASS |
| `launcher/adaptive/ic_launcher_foreground.png` | 0.9878 | (255, 53, 54) | 3.12 | yes | PASS |
| `launcher/legacy/mipmap-mdpi/ic_launcher.png` | 0.9355 | (210, 44, 45) | 17.75 | no* | PASS |
| `launcher/legacy/mipmap-hdpi/ic_launcher.png` | 0.9265 | (223, 46, 47) | 12.87 | no* | PASS |
| `launcher/legacy/mipmap-xhdpi/ic_launcher.png` | 0.9826 | (228, 47, 48) | 11.10 | yes | PASS |
| `launcher/legacy/mipmap-xxhdpi/ic_launcher.png` | 0.9834 | (241, 48, 49) | 6.05 | yes | PASS |
| `launcher/legacy/mipmap-xxxhdpi/ic_launcher.png` | 0.9865 | (243, 48, 49) | 5.24 | yes | PASS |
| `launcher/round/mipmap-mdpi/ic_launcher_round.png` | 0.9615 | (212, 43, 45) | 16.78 | no* | PASS |
| `launcher/round/mipmap-hdpi/ic_launcher_round.png` | 0.9608 | (232, 47, 48) | 9.41 | yes | PASS |
| `launcher/round/mipmap-xhdpi/ic_launcher_round.png` | 0.9505 | (231, 47, 48) | 9.83 | yes | PASS |
| `launcher/round/mipmap-xxhdpi/ic_launcher_round.png` | 0.9738 | (238, 47, 49) | 7.15 | yes | PASS |
| `launcher/round/mipmap-xxxhdpi/ic_launcher_round.png` | 0.9901 | (241, 48, 49) | 6.05 | yes | PASS |
| `loading/previews/loading_1080x2400.png` | 0.9915 | (248, 48, 50) | 3.51 | yes | PASS |
| `loading/previews/loading_reference_layout_2048.png` | 0.9988 | (248, 49, 50) | 3.68 | yes | PASS |

\* The three low-resolution legacy launcher mipmaps (mdpi 48 px, hdpi 72 px, and the
round mdpi) carry only 25–63 red padlock pixels; anti-aliasing pulls their mean
downward (ΔE 12.87–17.75) even though the padlock is still red-dominant and
clearly the brand's red. This is a resolution artifact, **not** a colour
regression — every asset passes the red-dominance + red_frac ≥ 0.80 criterion.
The full-resolution canonical marks (logo, brand mark, loading, splash, adaptive
foreground, reference layout) are all within ΔE 2.02–3.68 of `#FD2830`.

## C03 — Dark / light rendering paths (PASS, static source validation)

`sharedUi/.../components/MascotMark.kt` `BrandMark` composable:

- Dark surface (`bgBase.luminance() < 0.5f`): draws `ic_brand_mark_color` **untinted**
  on the dark ink surface.
- Light surface: draws `ic_brand_mark_color` at `size * 0.82f` inset over a
  `Ds.Ink950` (`#0B0C0F`) plate, `RoundedCornerShape(percent = 22)`, **untinted**.
- `ic_brand_mark_white` is **no longer referenced** by `BrandMark` (0 references).
- No `blue_whale` drawable on either path.

This is **static source validation**, not a runtime screenshot.

## C04 — Monochrome silhouette exceptions (PASS)

The intentional monochrome assets carry **0** red pixels (correct silhouette
behaviour — the red padlock is deliberately removed for notification / adaptive
monochrome / internal mascot / white brand-mark use):

| Asset | red px |
|---|---|
| `launcher/adaptive/ic_launcher_monochrome.png` | 0 |
| `internal/mascot_mark.png` | 0 |
| `ui/ic_brand_mark_white.png` | 0 |
| `notification/mipmap-mdpi/ic_notification_small.png` | 0 |
| `notification/mipmap-hdpi/ic_notification_small.png` | 0 |
| `notification/mipmap-xhdpi/ic_notification_small.png` | 0 |
| `notification/mipmap-xxhdpi/ic_notification_small.png` | 0 |
| `notification/mipmap-xxxhdpi/ic_notification_small.png` | 0 |

## C05 — Corrected evidence sheets (PASS, asset-level composites)

The three Phase 03A sheets exist. They are **asset-level Pillow composites**
rendered from the canonical PNGs — **not application screenshots** (device
screenshots are Phase 05).

| Sheet | Size | red px | blue px |
|---|---|---|---|
| `phase03a_before_after.png` | 1640×688 | 776 | 97275 |
| `phase03a_full_color_contact_sheet.png` | 1620×1664 | 1705 | 0 |
| `phase03a_monochrome_contact_sheet.png` | 1304×912 | 0 | 0 |

The `before_after` sheet's "before" panel is the legacy blue whale (hence high
blue px); the "after" panels are the corrected red-padlock marks (hence red px > 0).
The full-colour sheet is red-faithful (1705 red px, 0 blue px). The monochrome
sheet has 0 red and 0 blue px (silhouettes only).

## C06 — DSHU name migration (PASS, static source validation)

- Manifest `names`: `full` = `DeepSHU`, `compact` = `DSHU`, `legacy_compact` = `DSH`.
- App strings (`app/src/main/res/values/strings.xml`) use `DeepSHU`.
- No legacy standalone `DSH` token remains in the app strings.

## C07 — Scope integrity (PASS, static source validation)

Every changed file is confined to branding scope; no change outside it; no
`blue_whale` regression in any changed Kotlin source.

Changed files (working tree vs HEAD `5f6f5858`):

| Path | In scope | Temp artifact |
|---|---|---|
| `app/src/main/java/com/labteto/dshmobile/ui/AppRoot.kt` | yes | no |
| `docs/branding/PHASE03_GATES.json` | yes | no |
| `docs/edbv/BRANDING_STATE.md` | yes | no |
| `scripts/branding/verify_integration_v1_1.py` | yes | no |
| `sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/components/MascotMark.kt` | yes | no |
| `docs/branding/PHASE03A_GATES.json` (new) | yes | no |
| `docs/branding/phase03a_before_after.png` (new) | yes | no |
| `docs/branding/phase03a_full_color_contact_sheet.png` (new) | yes | no |
| `docs/branding/phase03a_monochrome_contact_sheet.png` (new) | yes | no |
| `scripts/branding/generate_phase03a_evidence.py` (new) | yes | no |
| `scripts/branding/verify_color_fidelity_v1_1.py` (new) | yes | no |

## C08 / C09 / C10 — NOT DEFINED (closure blocker)

No canonical definitions for gates C08, C09, or C10 exist anywhere in this
repository (exhaustive search of `docs/`, `brand/`, `scripts/`, and git history).
Per the Phase 03A closure order ("Do not invent missing gate definitions"), they
are **not** implemented here. They are recorded as an explicit closure blocker:
the owner must supply canonical definitions before C01–C10 can be reported as
fully closed. Their absence does not affect the machine-verifiable verdict on the
seven defined gates.
