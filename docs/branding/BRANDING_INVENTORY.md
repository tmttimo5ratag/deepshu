# BRANDING INVENTORY — DeepSHU Branding v1.1 (Phase 01 / B0–B1)

Baseline: `tmttimo5ratag/deepshu` @ `cdbbb63a1efb3522a1854b06e104e43bcb955677`
(branch `ci/android-regression-r5-2933061d`, G7 acceptance run `51649204447` = PASS 274/274).
Branding branch: `feature/deepshu-branding-v1.1` (worktree, created from the accepted SHA; nothing merged or pushed).

All paths below are relative to the repo root at the baseline SHA.

## 1. Launcher icons

| Item | Path | Current value | Status |
|---|---|---|---|
| Adaptive icon descriptor | `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | foreground `@drawable/ic_launcher_foreground`, background `@color/ic_launcher_background`, **no `<monochrome>`** | legacy blue whale |
| Round adaptive descriptor | `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | same as above | legacy blue whale; **not referenced** by manifest (no `android:roundIcon`) |
| Foreground vector | `app/src/main/res/drawable/ic_launcher_foreground.xml` | upstream blue whale gradient `#4969FB` (traced from `brand/deepseek-mobile.svg`) | legacy blue whale |
| Background colour | `app/src/main/res/values/colors.xml` `ic_launcher_background` | `#0B0C0F` | correct black |
| Density variants | — | none: only `mipmap-anydpi-v26` (minSdk 26, so no PNG fallback exists or is needed) | no fallback |
| Flavor overrides | `app/src/github/res` | only `xml/export_paths.xml`; no icon overrides | none |
| Manifest | `app/src/main/AndroidManifest.xml:103` | `android:icon="@mipmap/ic_launcher"`, no `roundIcon`, no `monochrome` | — |

## 2. Splash (native, Android 12+ SplashScreen API)

| Item | Path | Current value | Status |
|---|---|---|---|
| Splash theme | `app/src/main/res/values/themes.xml` `Theme.DshMobile.Starting` | `windowSplashScreenAnimatedIcon=@drawable/mascot_mark`, `windowSplashScreenBackground=@color/window_background`, `postSplashScreenTheme=@style/Theme.DshMobile` | legacy blue whale |
| Splash background | `values/colors.xml` / `values-night/colors.xml` `window_background` | `#F7F6F2` (light) / `#0B0C0F` (night) | **light mode splash is paper, not black** |
| Splash icon raster | `app/src/main/res/drawable-nodpi/mascot_mark.png` | 512×512 blue whale (RGB ≈ 64,96,224) | legacy blue whale |
| Activity theme | `app/src/main/AndroidManifest.xml:153` | `Theme.DshMobile.Starting` | — |

## 3. Application loading screen (distinct from native splash)

| Item | Path | Current value | Status |
|---|---|---|---|
| Loading composable | `app/src/main/java/com/labteto/dshmobile/ui/AppRoot.kt:198` → `InkSplash` (`:231`) | `MascotMark(size = 96.dp, state = Working)` (`:264`), `"DeepSHU"` (`:267`), `splash_tagline` (`:274`), `SplashProgress` (`:287`) | blue whale mark; missing `deepseek` / `uncensored` two-line wordmark |
| Tagline string | `app/src/main/res/values/strings_ink_theme.xml:4` | `Your DeepSeek Harness, in your pocket.` (12 locales) | matches owner reference |

## 4. Internal surfaces (mascot mark / wordmark)

`MascotMark` is the single shared mark composable (`sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/components/MascotMark.kt:68`), tinted by `MascotState` (Idle/Connecting/Working/NeedsYou/Done/Offline) and backed by `sharedUi/src/commonMain/composeResources/drawable/mascot_mark.png`.

| Surface | Call site(s) | Current mark | Notes |
|---|---|---|---|
| Drawer brand row (header/sidebar) | `sharedUi/.../ui/screens/main/DrawerBrandRow.kt:130` | `MascotMark` 24dp + hardcoded `"DSH"` wordmark (`:115`, `:133`) | visible compact label must become `DSHU` |
| Session drawer fallback host name | `sharedUi/.../ui/screens/main/SessionDrawer.kt:507` | hardcoded `"DSH"` | visible fallback label |
| Chat top bar | `sharedUi/.../ui/screens/main/ChatTopBar.kt:489` | `MascotMark` 22dp | — |
| Drawer header | `sharedUi/.../ui/screens/main/DrawerHeader.kt:618` | `MascotMark` 26dp (NeedsYou) | — |
| Drawer needs-you row | `sharedUi/.../ui/screens/main/DrawerNeedsYou.kt:100` | `MascotMark` 24dp | — |
| Connection / reconnect | `sharedUi/.../ui/screens/connect/ConnectSurfaces.kt:241` (132dp Connecting), `:466` (72dp Offline), `:554` (28dp retrying) | `MascotMark` | — |
| Connect content | `sharedUi/.../ui/screens/connect/ConnectContent.kt:541` (48dp), `:1392` (44dp NeedsYou) | `MascotMark` | — |
| Pairing | `sharedUi/.../ui/screens/pair/PairContent.kt:348` | `MascotMark` 48dp | — |
| Empty / hero states | `sharedUi/.../ui/components/EmptyHero.kt:60` (72dp), `:109` (56dp) | `MascotMark` | — |
| Interaction panels | `sharedUi/.../ui/components/InteractionPanels.kt:367` | `MascotMark` 28dp | — |
| Subagent sheet | `app/.../ui/screens/main/SheetSubagents.kt:337` | `MascotMark` | — |
| Details panel | `app/.../ui/screens/main/DetailsPanel.kt:787` (36dp), `:1513` | `MascotMark` | — |
| Settings / About | `app/.../ui/screens/settings/SettingsScreen.kt:470` | `settings_about` card with `BuildConfig.VERSION_NAME`; no logo | no brand asset |
| Diagnostics | `app/.../ui/screens/main/DiagnosticsSheet.kt` | no logo/wordmark | — |
| Drawer footer | `sharedUi/.../ui/screens/main/DrawerFooter.kt` | no logo/wordmark | — |

## 5. Notification icons

| Item | Path | Current value |
|---|---|---|
| Small icon drawable | `app/src/main/res/drawable/ic_notification_whale.xml` | white whale silhouette (upstream whale shape; red padlock absent — correct for status bar) |
| Call sites | `app/.../notify/DshNotifications.kt:65,110,142`; `app/.../connection/ConnectionService.kt:103`; `app/src/github/.../runtime/HarnessRuntimeService.kt:186` | `R.drawable.ic_notification_whale` |

## 6. Visible brand labels

| Label | Where | Current | Target |
|---|---|---|---|
| Full app name | `app/src/main/res/values/strings.xml:3` `app_name` (11 locales) | `DeepSHU` | keep |
| Compact wordmark | `DrawerBrandRow.kt:115,133` (hardcoded) | `DSH` | `DSHU` |
| Host fallback | `SessionDrawer.kt:507` (hardcoded) | `DSH` | `DSHU` |
| Loopback notice | `sharedUi/.../composeResources/values/strings.xml:328` + 9 locales (`ar,bn,es,fr,hi,pt,ru,th,ur`) | `DSH` | `DSHU` |
| `DSH Mobile` remnants | `app/src/main`, `sharedUi/src/commonMain` | 0 matches | — |
| Technical identifiers (keep) | `@deepseek-ai/dsh` CLI (`ThisPhoneCard.kt:369`), `DSHM:` markers (`TermuxScripts.kt:56`), package `com.labteto.dshmobile`, `dsh` binary | technical, not visible branding | retain |

## 7. Legacy blue whale references (must be replaced in Phase 02)

1. `app/src/main/res/drawable/ic_launcher_foreground.xml` — blue whale, `#4969FB` gradient
2. `app/src/main/res/drawable/ic_notification_whale.xml` — upstream whale silhouette
3. `app/src/main/res/drawable-nodpi/mascot_mark.png` — blue whale raster (splash icon)
4. `sharedUi/src/commonMain/composeResources/drawable/mascot_mark.png` — blue whale raster (MascotMark)
5. `brand/deepseek-mobile.svg` + `brand/deepseek-mobile.png` — upstream blue whale source artwork

No other raster/vector brand assets exist; no density-specific PNG launcher icons; no generated-asset pipeline (resources are hand-authored XML/PNG committed to the repo).

## 8. Build config and docs

- `app/build.gradle.kts:37` `applicationId = "com.deepshu.mobile"`; `:72` debug `applicationIdSuffix = ".debug"` → QA package `com.deepshu.mobile.debug`; `:33` namespace `com.labteto.dshmobile` (intentionally unchanged); `:34` compileSdk 35, `:38` minSdk 26, `:39` targetSdk 35, `:40-41` versionCode/versionName from `dshVersion*` (0.25.0 / 2500 at baseline).
- Identity audit already recorded in `docs/dshu/AUDIT_IDENTITY.md` (app_name DeepSHU, applicationId com.deepshu.mobile, namespace unchanged, 0 `DSH Mobile`).
- Other docs mentioning branding: `docs/dshu/FORK.md`, `docs/dshu/STATE.md`, `docs/dshu/VERIFY_BUILD.md`, `docs/PLAY-RELEASE.md`, `docs/IOS.md` (iOS is out of Android scope, noted only).

## 9. Canonical source assets (verified, owner-supplied)

| Asset | Repo path | SHA-256 | Dimensions | Verified |
|---|---|---|---|---|
| Official logo mark (white whale, black bg, broken chain, red padlock, no text) | `brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg` | `83d167c68ec4bbddef6648d2ad84759a65c9867ccf27cf808f35ad7f9838259e` | 2048×2048 | visual inspection 2026-12-25 |
| Loading-screen reference (mark + DeepSHU + deepseek/uncensored + tagline) | `brand/v1.1/source/deepshu-loading-reference-owner.jpg` | `690a69a45edb120f0b8269d1e107a4ff1eb62812fa74a4952e82c8b833d5501d` | 2048×2048 | visual inspection 2026-12-25 |

Loading text confirmed against the reference, top to bottom:
`DeepSHU` (Deep regular, SHU bold) → `deepseek` (white, lowercase) → `uncensored` (red, lowercase) → `Your DeepSeek Harness, in your pocket.` (light gray). No discrepancy with the proposed text.

Mapping source → derived paths, dimensions and generation method is in `brand/v1.1/branding-manifest.json`.
