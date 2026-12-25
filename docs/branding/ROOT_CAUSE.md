# ROOT CAUSE — DeepSHU Branding v1.1 (Phase 03A colour-fidelity correction)

Generated: 2026-12-25 (WIB)
Branch: `feature/deepshu-branding-v1.1`
Checkpoint HEAD: `5f6f58589835eef0f0fd82c76a5d2aed1f4ebc7a`

## Summary

Phase 03A corrected two distinct colour-fidelity defects. The canonical Phase 02
assets were correct and are unchanged; the defects were (1) an evidence-composition
artifact that made the before/after sheet unable to show the red padlock, and
(2) an in-app rendering path that tinted the full-colour brand mark into a grey
silhouette. Both are now fixed and machine-verified (C01–C07 PASS).

## Defect 1 — Evidence composition artifact (owner-visible FAIL)

**Symptom.** `docs/branding/phase03_before_after.png` (Phase 03) was composed with
`brand/v1.1/derived/internal/mascot_mark.png` as the "after" panel. That asset is a
silhouette: measured `red_total 0`, `padlock_white 5571`, `red_frac 0.0`. The sheet
therefore could not show a red padlock by construction.

**Root cause.** The evidence generator selected the wrong asset for the "after"
panel — the monochrome `mascot_mark.png` silhouette instead of a full-colour asset
such as `ui/ic_brand_mark_color.png`. This is a composition bug, not an asset bug.

**Fix.** `scripts/branding/generate_phase03a_evidence.py` composes the before/after
sheet and the two contact sheets from the correct canonical full-colour assets.
Corrected sheet measured: `phase03a_before_after.png` 776 red px (after panels now
show the red padlock); `phase03a_full_color_contact_sheet.png` 1705 red px, 0 blue px.

## Defect 2 — In-app full-colour mark tinted grey

**Symptom.** The app rendered the brand mark as a grey silhouette instead of the
white whale with the red padlock.

**Root cause (two call sites).**

1. `ArchivedSessions.kt` `StaticMascot` drew the silhouette through
   `mascotPainter()` with `ColorFilter.tint(colors.labelDimmed)`, which turned the
   red padlock grey. This was the last remaining `mascotPainter()` call site.
   Fixed in commit `84d80e4a` — `StaticMascot` now calls the untinted
   `BrandMark(modifier, size)` (red padlock preserved). `mascotPainter()` now has 0
   call sites (definition only at `MascotMark.kt:211`).

2. The light-theme branch of `BrandMark` in `MascotMark.kt` had used the
   `ic_brand_mark_white` silhouette plus a `labelPrimary` tint. On a light surface
   this could read as a tinted/monochrome mark rather than the sanctioned
   full-colour mark. Fixed in the current working tree: the light branch now draws
   `ic_brand_mark_color` (untinted) at `size * 0.82f` inset over a `Ds.Ink950`
   (`#0B0C0F`) plate with `RoundedCornerShape(percent = 22)`. `ic_brand_mark_white`
   is no longer referenced by `BrandMark`.

## Defect 3 — `AppRoot.kt` `lockupTop` Dp/Float type mismatch (compile failure)

**Symptom.** `./gradlew :app:compileGithubDebugKotlin --offline` failed with 5
Kotlin errors in `AppRoot.kt` (`:369:65, :380:65, :391:67, :402:64` Float passed
where Dp expected; `:410:41` no applicable `TextStyle` candidate).

**Root cause.** `lockupTop(glyphTopPx: Float, scale: Float, emDp: Dp, glyphEm:
Float): Dp` mixed `Float` arithmetic (`(glyphTopPx - MarkInkTopPx) * scale`) with
`Dp` arithmetic (`emDp * (…)`) in its body, and the 4 call sites passed the Float
`*Em` vars into the `Dp` parameter.

**Fix (Batch A, geometry-preserving).** Parameter `emDp: Dp` → `emDp: Float`, and
the whole body is wrapped in a single trailing `.dp`, matching the file's existing
`sp(x.dp)` convention. No change to `sp()` / `lockupStyle` / `TextStyle`.

**Result.** `./gradlew :app:compileGithubDebugKotlin --offline` → **exit 0, BUILD
SUCCESSFUL (3m 8s), 0 errors** (JDK `/home/timo/tools/jdk-17.0.21.1+2`,
`ANDROID_HOME=/home/timo/tools/android-sdk`). Only pre-existing warnings elsewhere
(deprecated `LocalClipboardManager`, `!!`, annotation targets) — none in `AppRoot.kt`.

## Canonical assets — verified correct and unchanged

The canonical Phase 02 assets are correct and were **not** modified:

- `logo/deepshu-logo-on-black.png`: padlock `red_frac 0.9991`, mean (248, 49, 50), ΔE 3.68.
- `ui/ic_brand_mark_color.png`: `red_frac 0.9885`, mean (255, 53, 55), ΔE 3.39.
- `ic_brand_mark_white.png` / `mascot_mark.png`: red 0 (silhouettes, by design).

## What is NOT a root cause

- The three low-resolution legacy launcher mipmaps (mdpi/hdpi) show elevated ΔE
  (12.87–17.75) because they carry only 25–63 red pixels and anti-aliasing skews
  their mean. This is a **resolution artifact**, not a colour regression; every
  asset is still red-dominant and passes C02.
