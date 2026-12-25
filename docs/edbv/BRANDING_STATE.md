# BRANDING STATE — DeepSHU Branding v1.1 (EDBV checkpoint)

Status: **PHASE 01 PASS — READY FOR PHASE 02**
Updated: 2026-12-25 (WIB)

## Identity

- Repo: `tmttimo5ratag/deepshu`
- Baseline (accepted G7 SHA): `cdbbb63a1efb3522a1854b06e104e43bcb955677` (`ci/android-regression-r5-2933061d`)
- Branding branch: `feature/deepshu-branding-v1.1` (isolated worktree `/home/timo/Project AI/dshu-branding`, created from the accepted SHA)
- Package: `com.deepshu.mobile` (QA `com.deepshu.mobile.debug`), namespace `com.labteto.dshmobile` (unchanged)
- Branding version: v1.1
- Names: full `DeepSHU`, compact `DSHU`; loading `DeepSHU` / `deepseek` / `uncensored` / `Your DeepSeek Harness, in your pocket.`

## Phase status

| Phase | Status | Evidence |
|---|---|---|
| 01 — B0–B1 baseline + canonical assets | **PASS** | `docs/branding/BRANDING_BASELINE_EVIDENCE.md`, `docs/branding/BRANDING_INVENTORY.md`, `brand/v1.1/branding-manifest.json` |
| 02 — B2 canonical asset generation | NOT STARTED | — |
| 03 — B3 app integration | NOT STARTED | — |
| 04 — B4 acceptance | NOT STARTED | — |
| 05 — B5 QA + finalize | NOT STARTED | — |

## G7 baseline (verified live)

- Acceptance run `51649204447` = success @ `cdbbb63a…` (274/274, priority 37/37, QWF-01 repeat 5/5, exits 0)
- Build run `51649258466` = success @ `cdbbb63a…`; pre-release `g7-acceptance-cdbbb63a` (prerelease=true)
- Evidence ZIP `DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip` sha256 `a2961d1abcde557d452e8b5f7fbb14d271124cca30ac0376ee7551b029422e79` (`sha256sum -c` OK); verdict PASS
- Physical-device QA: NOT RUN

## Canonical source assets (owner-supplied, verified)

- `brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg` — 2048×2048, sha256 `83d167c68ec4bbddef6648d2ad84759a65c9867ccf27cf808f35ad7f9838259e`
- `brand/v1.1/source/deepshu-loading-reference-owner.jpg` — 2048×2048, sha256 `690a69a45edb120f0b8269d1e107a4ff1eb62812fa74a4952e82c8b833d5501d`
- Loading reference text verified: `DeepSHU` (Deep regular, SHU bold) / `deepseek` white / `uncensored` red / `Your DeepSeek Harness, in your pocket.` light gray — no discrepancy with proposed text.

## Inventory headline (details in BRANDING_INVENTORY.md)

- Launcher: adaptive icon only (`mipmap-anydpi-v26`), foreground = legacy blue whale `#4969FB`; background `#0B0C0F`; no `monochrome`; `ic_launcher_round.xml` exists but manifest has no `roundIcon`; no density PNGs.
- Native splash: `Theme.DshMobile.Starting` uses `@drawable/mascot_mark` + `@color/window_background` (`#F7F6F2` light / `#0B0C0F` night) — light-mode splash is paper, not black.
- Loading screen: `AppRoot.kt` `InkSplash` (:231) — `MascotMark` 96dp (:264), `"DeepSHU"` (:267), `splash_tagline` (:274), `SplashProgress` (:287); missing `deepseek`/`uncensored` wordmark.
- Internal surfaces using `MascotMark`: DrawerBrandRow, ChatTopBar, DrawerHeader, DrawerNeedsYou, ConnectSurfaces, ConnectContent, PairContent, EmptyHero, InteractionPanels, SheetSubagents, DetailsPanel (call sites listed in inventory).
- Visible `DSH` labels to migrate to `DSHU`: `DrawerBrandRow.kt:115,133`, `SessionDrawer.kt:507`, `connect_loopback_notice` in `sharedUi/.../values/strings.xml:328` + 9 locales.
- Legacy blue whale references: `ic_launcher_foreground.xml`, `ic_notification_whale.xml`, `drawable-nodpi/mascot_mark.png`, `sharedUi/.../composeResources/drawable/mascot_mark.png`, `brand/deepseek-mobile.svg|png`.
- Build config: `applicationId com.deepshu.mobile` (`app/build.gradle.kts:37`), debug suffix `.debug` (:72), versionName 0.25.0 / versionCode 2500 at baseline.

## Files added on the branding branch (Phase 01)

- `brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg`
- `brand/v1.1/source/deepshu-loading-reference-owner.jpg`
- `brand/v1.1/branding-manifest.json`
- `brand/v1.1/SHA256SUMS`
- `docs/branding/BRANDING_INVENTORY.md`
- `docs/branding/BRANDING_BASELINE_EVIDENCE.md`
- `docs/edbv/BRANDING_STATE.md`
- `docs/edbv/*` (12 canonical EDBV docs, docs-only, from `1997bb89`)

## Open items / next action

- Next: Phase 02 (B2) — generate canonical vector/raster assets from the verified owner logo via the manifest's deterministic methods; replace legacy blue whale; add monochrome; fix splash background to black; build the loading screen to the verified reference; migrate visible `DSH` → `DSHU`. Do not begin until Phase 01 commit is recorded.
- Not started / unchanged: merges, pushes, production cutover, physical-device QA, iOS, Hermes guard, G8.
