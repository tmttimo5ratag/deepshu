# BRANDING INTEGRATION — DeepSHU Branding v1.1, Phase 03 (B3)

Status: **PHASE 03 COMPLETE — 14/14 GATES PASS** (1 item pending: visual QA)
Branch: `feature/deepshu-branding-v1.1` · worktree `/home/timo/Project AI/dshu-branding`
Baseline: `21183c3c` (Phase 02 commit) · Package `com.deepshu.mobile`, namespace `com.labteto.dshmobile` (unchanged)
Verifier: `scripts/branding/verify_integration_v1_1.py` → `docs/branding/PHASE03_GATES.json`

## 1. What was integrated

Every resource is a copy (PNG) or an exact path-data translation (SVG → Android VectorDrawable) of a
Phase 02 canonical asset under `brand/v1.1/derived/`. No asset was redrawn, re-traced or re-encoded.

| Canonical (Phase 02) | Android resource | Form |
|---|---|---|
| `launcher/adaptive/ic_launcher_foreground.svg` | `app/src/main/res/drawable/ic_launcher_foreground.xml` | vector 108dp, 2 paths (`#FEFEFE` mark + `#FD2830` padlock) |
| `launcher/adaptive/ic_launcher_monochrome.svg` | `app/src/main/res/drawable/ic_launcher_monochrome.xml` | vector 108dp, 1 path `#FFFFFF` silhouette |
| `notification/ic_notification_small.svg` | `app/src/main/res/drawable/ic_notification_small.xml` | vector 24dp, 1 path `#FFFFFF` silhouette |
| `launcher/legacy/mipmap-*/ic_launcher.png` | `app/src/main/res/mipmap-{mdpi..xxxhdpi}/ic_launcher.png` | 48/72/96/144/192 px |
| `launcher/round/mipmap-*/ic_launcher_round.png` | `app/src/main/res/mipmap-{mdpi..xxxhdpi}/ic_launcher_round.png` | 48/72/96/144/192 px |
| `splash/splash_icon.png` | `app/src/main/res/drawable-nodpi/splash_icon.png` | splash mark |
| `internal/mascot_mark.png` | `app/src/main/res/drawable-nodpi/mascot_mark.png` | internal mark |
| `internal/mascot_mark.png` | `sharedUi/src/commonMain/composeResources/drawable/mascot_mark.png` | internal mark (Compose) |
| `loading/loading_mark.png` | `sharedUi/src/commonMain/composeResources/drawable/loading_mark.png` | loading lockup mark |
| `ui/ic_brand_mark_color.png` | `sharedUi/src/commonMain/composeResources/drawable/ic_brand_mark_color.png` | full-colour UI mark (dark theme) |
| `ui/ic_brand_mark_white.png` | `sharedUi/src/commonMain/composeResources/drawable/ic_brand_mark_white.png` | white UI mark (light theme) |

Wiring changes (no canonical asset touched):

- `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`: adaptive icon with
  `background=@color/ic_launcher_background` (`#0B0C0F`), `foreground=@drawable/ic_launcher_foreground`,
  `monochrome=@drawable/ic_launcher_monochrome`.
- `AndroidManifest.xml`: `android:icon="@mipmap/ic_launcher"`, `android:roundIcon="@mipmap/ic_launcher_round"`,
  activity theme `@style/Theme.DshMobile.Starting`.
- `values/colors.xml`: `ic_launcher_background = #0B0C0F`, `splash_background = #0B0C0F`.
- `values/themes.xml`: `Theme.DshMobile.Starting` → `windowSplashScreenBackground=@color/splash_background`,
  `windowSplashScreenAnimatedIcon=@drawable/splash_icon`, `postSplashScreenTheme=@style/Theme.DshMobile`.
- `MainActivity.kt`: `installSplashScreen()` before `setContent`.
- `drawable/ic_notification_whale.xml` **deleted**; `DshNotifications.kt`, `ConnectionService.kt`,
  `HarnessRuntimeService.kt` now reference `ic_notification_small`.
- `MascotMark.kt`: `BrandMark` (dark → `ic_brand_mark_color`, untinted; light → `ic_brand_mark_white`
  tinted `labelPrimary`), `LoadingMark` (`loading_mark`), `mascotPainter` kept for legacy call sites.
  `SessionRowLead.kt` uses `BrandMark`; `AppRoot.kt` `InkSplash` uses `LoadingMark` + the measured lockup.
- Brand text: `DrawerBrandRow.kt` (`"DSHU"`), `SessionDrawer.kt` fallback `"DSHU"`,
  `connect_loopback_notice` (10 sharedUi locales that define it), `runtime_setup_intro` and
  `runtime_check_child_body_12` (12 app locales). Identifiers untouched: `applicationId com.deepshu.mobile`,
  `namespace com.labteto.dshmobile`, `@deepseek-ai/dsh`, `DshMissing`, package declarations.

## 2. Adaptive icon safe zone

- Foreground canvas 108 dp; ink max radius **32.664 dp**; safe zone radius 33.0 dp
  → **margin 0.336 dp**.
- Opaque pixels outside the 66 dp safe circle: **0**; outside the 72 dp visible circle: **0**.
- Opaque pixels outside the circle, squircle and rounded-square 72 dp masks: **0 / 0 / 0**.
- Mask previews: `brand/v1.1/derived/launcher/adaptive/preview_mask_{circle,squircle,rounded_square}.png`,
  overlay `preview_safe_zone.png`.

## 3. Loading screen geometry (Compose, from the owner reference)

`AppRoot.kt` `InkSplash` + `LoadingMark` reproduce the owner reference layout at 2048 px reference width:
mark top 510 px, ink box 558×932×618 px, `DeepSHU` cap top 1223 px (cap height 150 px),
`deepseek` top 1461 px, `uncensored` top 1582 px (red), tagline top 1711 px.
Gate G10 re-measures these anchors from `brand/v1.1/source/deepshu-loading-reference-owner.jpg`
and compares with the Kotlin constants (tolerance 3 px). No text is baked into the raster mark, so
there is no duplicate text between raster and Compose. Screen-size previews:
`brand/v1.1/derived/loading/previews/loading_1080x2400.png`, `loading_1080x1920.png`,
`loading_720x1600.png`, `loading_reference_layout_2048.png`.

## 4. VectorDrawable validator — root cause fixed

The first verifier draft looked up paths as `.//{http://schemas.android.com/apk/res/android}path`
and found zero elements. Root cause: in a VectorDrawable the **element tags are unnamespaced**
(`<vector>`, `<path>`); only attributes (`android:pathData`, `android:fillColor`) carry the android
namespace. The lookup is `.//path`. Proven by inspecting `root.tag` / child tags:
`root.tag='vector'`, child tags `{'path'}`, namespaced lookup 0, plain lookup 2/1/1.

`validate_vector_drawable()` in `verify_integration_v1_1.py` now requires: well-formed XML,
`root.tag == 'vector'`, `android:width/height/viewportWidth/viewportHeight`, at least one `<path>`,
non-empty `android:pathData` on every path, and `android:fillColor` on every path. Any violation
makes the gate FAIL and the verifier exits non-zero.

Regression tests: `scripts/branding/test_vector_drawable_validator.py` (7 tests, `unittest`):
valid vector → PASS; no `<path>` → FAIL; empty `pathData` → FAIL; whitespace `pathData` → FAIL;
malformed XML → FAIL; wrong root tag → FAIL; unnamespaced lookup finds paths → PASS.
Run: `cd scripts/branding && python3 -m unittest -v test_vector_drawable_validator`.

## 5. Gates (this run)

| Gate | Check | Result |
|---|---|---|
| G1 | VectorDrawables valid (2/1/1 paths, fills, non-empty pathData, `#FFFFFF` silhouettes) + 7/7 validator regression tests | PASS |
| G2 | 16 resources byte-identical / path-data-identical to Phase 02 canonical assets | PASS |
| G3 | Adaptive XMLs, `#0B0C0F` background, manifest icon + roundIcon, 5 densities × 2 | PASS |
| G4 | Safe zone: max radius 32.664 dp, margin 0.336 dp, 0 px outside masks | PASS |
| G5 | Monochrome + notification are single-path `#FFFFFF` silhouettes; 22 003 opaque px | PASS |
| G6 | Splash theme wiring, `splash_icon.png` sha256 = canonical, `installSplashScreen` | PASS |
| G7 | No `ic_notification_whale` reference/file; 0 blue pixels in all app/sharedUi PNGs | PASS |
| G8 | `DSHU` in drawer/session strings + 12 locales; identifiers unchanged | PASS |
| G9 | `BrandMark` dark branch untinted; `SessionRowLead`/`AppRoot` wired | PASS |
| G10 | Loading lockup anchors vs owner reference within 3 px | PASS |
| G11 | Every `@drawable/@mipmap/@color/@string/@style`, `R.*`, `Res.*` reference resolves | PASS |
| G12 | `aapt2 compile --dir app/src/main/res` exit 0 (aapt2 2.19-11948202, 2 402 330 B) | PASS |
| G13 | Changed paths within allowed scope; no build.gradle/test/gradle changes | PASS |
| G14 | All XML well-formed; locale parity for migrated keys | PASS |

Machine-readable evidence: `docs/branding/PHASE03_GATES.json` (verdict PASS, 14 gates).

### Pending (not claimed as PASS)

- **V1 visual QA** — `vision_analyze` unavailable in this session (repeated `Request timed out`);
  the rendered screenshots/contact sheet were not visually inspected. Recorded as PENDING in
  `PHASE03_GATES.json`.
- Physical-device QA: NOT RUN (Phase 05).
- Gradle assemble / Kotlin compile: NOT RUN (out of scope: no APK build or publish in this phase);
  resource validity is covered by AAPT2 compile (G12) and reference resolution (G11).

## 6. Reproduce

```bash
cd "/home/timo/Project AI/dshu-branding"
python3 scripts/branding/integrate_assets_v1_1.py     # idempotent: re-copies canonical assets
python3 scripts/branding/verify_integration_v1_1.py   # 14 gates, exit 0 on PASS
cd scripts/branding && python3 -m unittest -v test_vector_drawable_validator
```

## 7. Before / after

`docs/branding/phase03_before_after.png` — legacy blue whale mark at `21183c3c` (left) beside the
DeepSHU v1.1 white whale mark (right), both at 512 px.

## 8. Scope note

No change to `app/build.gradle.kts`, `sharedUi/build.gradle.kts`, `gradle/`, `app/src/test/`,
`sharedUi/src/commonTest/`. Phase 02 canonical assets under `brand/v1.1/` are unchanged
(`brand/v1.1/SHA256SUMS` still verifies). No commit, merge, push or release was performed by the verifier.
