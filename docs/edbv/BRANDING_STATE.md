# BRANDING STATE — DeepSHU Branding v1.1 (EDBV checkpoint)

Status: **PHASE 03A CLOSED — commit `f2c79371114eebdee55326444857f65581552219` (`f2c79371`); machine gates PASS (C01–C07, G1–G14, 7/7 vector, aapt2, compile exit 0); C08–C10 NOT DEFINED (closure blocker); owner visual acceptance PENDING → PARTIAL** (Phase 04 NOT authorized)
Updated: 2026-12-25 (WIB) — Phase 03A automated final closure complete; Batch B + Batch C done; evidence ZIP verified; final candidate SHA `f2c79371`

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
| 02 — B2 canonical asset generation | **PASS** | `docs/branding/BRANDING_ASSET_GENERATION.md`, `docs/branding/BRANDING_VISUAL_QA.md`, `docs/branding/PHASE02_GATES.json`, `brand/v1.1/derived/`, `brand/v1.1/SHA256SUMS` |
| 03 — B3 app integration | **PASS** (14/14 gates; visual QA pending) | `docs/branding/BRANDING_INTEGRATION.md`, `docs/branding/PHASE03_GATES.json`, `scripts/branding/verify_integration_v1_1.py` |
| 03A — canonical color fidelity correction | **PARTIAL** (root cause proven; `StaticMascot` fixed; C01–C10 gates + Phase 03A evidence pending) | this file §"Phase 03A audit correction (2026-12-25)" |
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

## Files added on the branding branch (Phase 02)

- `brand/v1.1/derived/**` — 40 derived assets (logo vector/raster, adaptive
  foreground + monochrome + 3 mask previews + safe-zone overlay, legacy
  launcher 5 densities, round 5 densities, notification vector + 5 densities,
  splash, loading mark, 4 loading previews + reference layout, mascot, 2 UI
  state marks, contact sheet + layout, reference comparison)
- `brand/v1.1/branding-manifest.json` — 40 `derived_assets` records with
  source→output mapping, method, tool, dimensions, mode, alpha, SHA-256
- `brand/v1.1/SHA256SUMS` — 43 entries
- `scripts/branding/generate_assets_v1_1.py` — deterministic generator
- `scripts/branding/verify_assets_v1_1.py` — 11 evidence gates
- `scripts/branding/qa_layout_probe_v1_1.py` — layout/contact-sheet probe
- `docs/branding/BRANDING_ASSET_GENERATION.md`
- `docs/branding/BRANDING_VISUAL_QA.md`
- `docs/branding/PHASE02_GATES.json` — machine-readable gate evidence (11/11 PASS)

## Phase 02 verification summary

- Gates: 11/11 PASS (`docs/branding/PHASE02_GATES.json`, verdict PASS).
- Reproducibility: 43/43 files byte-identical on regeneration;
  `SHA256SUMS` sha256 `4781b5ee473a54dfbab0a8811788dc906f40ed80884d9b110f23a7355a29043d`.
- Adaptive foreground max ink radius 32.664 dp (safe zone 33.0 dp), 0 opaque
  pixels outside circle/squircle/rounded-square masks.
- Monochrome: 22 003 opaque px, all white, alpha IoU 1.0 vs foreground.
- Loading: band deltas ≤ 4 px vs reference, mark ink IoU 0.9919, mark aspect
  error 0.03 %, strings exact.
- Vector↔raster ink IoU 0.94–0.98; no blue whale in any derived asset.
- Bug found and fixed during Phase 02: traced SVG was emitted with empty
  `<path d="">` (marching-squares case table + viewBox handling + RDP eps).
  G3 now checks SVG↔PNG ink IoU and rejects empty SVG paths.

## Phase 03 verification summary

- Gates: 14/14 PASS (`docs/branding/PHASE03_GATES.json`, verdict PASS); 1 pending (visual QA).
- Integration: 16 resources copied/translated byte-identically from Phase 02 canonical assets;
  adaptive icon (foreground + monochrome + `#0B0C0F` background), 5 densities × legacy/round,
  notification silhouette, splash icon + theme, UI marks, `loading_mark`.
- Safe zone: max ink radius 32.664 dp, **margin 0.336 dp**, 0 opaque px outside circle/squircle/
  rounded-square masks.
- `aapt2 compile --dir app/src/main/res` exit 0 (aapt2 2.19-11948202, 2 402 330 B).
- VectorDrawable validator root cause fixed: element tags are unnamespaced (`<path>`), only
  attributes carry the android namespace; `.//{android}path` → 0, `.//path` → 2/1/1. Regression
  tests 7/7 in `scripts/branding/test_vector_drawable_validator.py`.
- Before/after sheet: `docs/branding/phase03_before_after.png`.

## Phase 03A audit correction (2026-12-25)

Verdict: **PARTIAL** — root cause proven and the in-app full-colour defect fixed; C01–C10 gates,
`BRANDING_COLOR_ROOT_CAUSE.md`, `BRANDING_COLOR_MATRIX.md`, `PHASE03A_GATES.json` and the
Phase 03A evidence sheets/ZIP are still pending. Phase 04 NOT authorized.

- Baseline SHA: `0273a29a` (Phase 03 evidence commit, branch `feature/deepshu-branding-v1.1`)
- Candidate SHA: `84d80e4a` — `fix(branding): phase 03a StaticMascot uses untinted BrandMark (red padlock preserved) [skip ci]`
- Exact diff (1 file, +5/−10):
  `app/src/main/java/com/labteto/dshmobile/ui/screens/main/ArchivedSessions.kt` — `StaticMascot`
  now calls `BrandMark(modifier = Modifier.alpha(0.8f), size = size * 0.82f)` instead of
  `Image(painter = mascotPainter(), colorFilter = ColorFilter.tint(colors.labelDimmed),
  modifier = Modifier.size(size * 0.82f).alpha(0.8f))`; imports `ColorFilter`, `Image`,
  `mascotPainter` removed, `BrandMark` added.

### Root cause

1. **Evidence artefact (owner-visible FAIL).** `docs/branding/phase03_before_after.png` was
   composed with `brand/v1.1/derived/internal/mascot_mark.png` as the "after" panel. That asset is
   a silhouette (red pixels = 0; measured: red_total 0, padlock_white 5571) so the sheet cannot
   show a red padlock by construction. Measured on the committed sheet: red_total 0,
   padlock_white 17896, red_frac 0.0.
2. **In-app full-colour defect.** `ArchivedSessions.kt` `StaticMascot` drew the same silhouette
   through `mascotPainter()` with `ColorFilter.tint(colors.labelDimmed)`, which turned the red
   padlock grey. This was the only remaining `mascotPainter()` call site in the repo.
3. Canonical Phase 02 assets are correct and were not modified: `deepshu-logo-on-black.png`
   padlock region red_frac 0.9904, red_mean (248,49,50); `ui/ic_brand_mark_color.png` red_frac
   0.9857, red_mean (255,53,55); `ic_brand_mark_white.png` / `mascot_mark.png` red 0 (silhouettes,
   by design).

### StaticMascot audit (baseline vs candidate)

- `size * 0.82f` and `alpha(0.8f)` **already existed in baseline `0273a29a`**; the correction
  relocates the size from the external `Modifier.size(...)` to `BrandMark(size = ...)` (same
  convention as `SessionRowLead.kt:65`). Rendered dimensions, layout constraints, aspect ratio,
  padding and opacity are unchanged (0.82 × size, alpha 0.8; `alpha` and `size` modifiers commute
  for layout).
- The only behavioural change is colour: the mark is no longer tinted, so the dark theme now
  renders `ic_brand_mark_color.png` (white whale, broken chain, red padlock) and the light theme
  renders the sanctioned `ic_brand_mark_white.png` + `labelPrimary` tint inside `BrandMark`.
- Correction to the previous checkpoint report: it stated branch `phase-03a`, a clean working
  tree and a committed diff. Actual state was branch `feature/deepshu-branding-v1.1`, HEAD
  `0273a29a`, with `ArchivedSessions.kt` modified in the worktree; the reported diff was the
  uncommitted `git diff HEAD`, not a committed diff.

### Targeted validation (candidate `84d80e4a`)

- `python3 scripts/branding/verify_integration_v1_1.py` → **14/14 PASS**, V1 PENDING, exit 0
  (G1–G14, including G9 ui-brand-mark-untinted, G12 aapt2 compile, G13 scope restriction).
- `python3 -m unittest test_vector_drawable_validator` → **7/7 OK**.
- Tint scan: only `MascotMark.kt:194` (`ic_brand_mark_white` light branch) applies a tint;
  `mascotPainter()` has **0 call sites** (definition only, `MascotMark.kt:211`).
- `BrandMark(` call sites: `ArchivedSessions.kt:229`, `SessionRowLead.kt:65`, `MascotMark.kt:145`.
- Padlock-region check (region fx 0.80–1.00 × 0.55–0.92 of the brand-ink bbox, alpha ≥ 32) on the
  resource actually loaded by `BrandMark`: `sharedUi/.../composeResources/drawable/ic_brand_mark_color.png`
  → 1378 red px, red_frac 0.9857, red_mean (255,53,55); `ic_brand_mark_white.png` and
  `mascot_mark.png` → red 0 (silhouettes, not used on full-colour paths).

### Remaining risks

- Kotlin compile (`:app:compileDebugKotlin`) was **not** run in this audit; the change was
  validated statically (signature `BrandMark(modifier, size)` at `MascotMark.kt`, imports checked).
- Phase 03A evidence set (C01–C10, colour matrix, root-cause doc, corrected before/after sheet,
  full-colour and monochrome contact sheets, ZIP, SHA256SUMS) not produced yet;
  `scripts/branding/generate_phase03a_evidence.py` is WIP and untracked.
- Light-theme `BrandMark` uses the `ic_brand_mark_white` silhouette + `labelPrimary` tint
  (sanctioned Phase 02 variant); needs explicit owner confirmation that this is acceptable.
- Physical-device QA (Phase 05) not run.

## Open items / next action

- Pending Phase 03A: C01–C10 colour-fidelity gates, `BRANDING_COLOR_ROOT_CAUSE.md`,
  `BRANDING_COLOR_MATRIX.md`, `PHASE03A_GATES.json`, `phase03a_before_after.png`,
  `phase03a_full_color_contact_sheet.png`, `phase03a_monochrome_contact_sheet.png`,
  `DSHU-BRANDING-V1.1-PHASE03A-EVIDENCE.zip`, `SHA256SUMS`; owner visual acceptance.
- Pending: visual QA of the Phase 03 renders (`vision_analyze` timed out in this session) and
  physical-device QA (Phase 05).
- Next: Phase 04 (B4) acceptance — verify the integrated app builds and the G7 acceptance suite
  still passes on the branding branch. No commit/merge/push was performed by this phase's
  verifier; commits remain a separate, path-specific step.
- Not started / unchanged: merges, pushes, production cutover, physical-device QA, iOS, Hermes
  guard, G8.

## Phase 03A final-closure checkpoint (2026-12-25, owner-ordered stop)

- HEAD `5f6f5858`, branch `feature/deepshu-branding-v1.1`. Worktree dirty (uncommitted):
  M `app/.../ui/AppRoot.kt`, M `scripts/branding/verify_integration_v1_1.py`,
  M `sharedUi/.../components/MascotMark.kt`; untracked `scripts/branding/generate_phase03a_evidence.py`,
  `scripts/branding/__pycache__/`, `docs/branding/phase03a_before_after.png`,
  `docs/branding/phase03a_full_color_contact_sheet.png`,
  `docs/branding/phase03a_monochrome_contact_sheet.png`.
- Completed (uncommitted): light-theme `BrandMark` now draws `ic_brand_mark_color` on an ink plate
  (`Ds.Ink950`, radius 22%, mark inset 0.82) with no tint; `ic_brand_mark_white` no longer referenced
  by `BrandMark`. Gate G9 updated to assert both branches untinted. `AppRoot.kt` LoadingLockup
  compile fixes (`scale` as Float px, `.dp` offsets, `withStyle` import, `sp(x.dp)`).
  Evidence generator extended: padlock detection = largest red component + adjacent shackle,
  hole-filled solidity metric, light-theme paper panel, "asset-level composite, not a screenshot"
  labels; executed once (exit 0, 3 PNGs written) before the last padlock_stats refinement.
- Gradle `:app:compileGithubDebugKotlin --offline` (JDK `/home/timo/tools/jdk-17.0.21.1+2`,
  `ANDROID_HOME=/home/timo/tools/android-sdk`):
  1. `:app:compileDebugKotlin` — exit 1, ambiguous task (flavours github/play).
  2. `:app:compileGithubDebugKotlin` — exit 1 (4m09s), Kotlin errors in `AppRoot.kt`
     (Dp/Float `scale`, unresolved `withStyle`).
  3. same task after fixes — exit 1 (2m42s), 5 errors left: `AppRoot.kt:369:65, 380:65, 391:67,
     402:64` Float passed where Dp expected; `410:41` no applicable TextStyle candidate.
  4. **Batch A (2026-12-25 23:30–23:34 WIB)** — root cause: `lockupTop(glyphTopPx: Float,
     scale: Float, emDp: Dp, glyphEm: Float): Dp` mixed `Float` (`(glyphTopPx - MarkInkTopPx)
     * scale`) with `Dp` (`emDp * (…)`) in its body, and the 4 call sites passed the Float
     `*Em` vars into the `Dp` param. Fix (geometry-preserving, matching the file's
     `sp(x.dp)` convention): param `emDp: Dp` → `emDp: Float`, and wrap the whole body in
     a single trailing `.dp`. No change to `sp()`/`lockupStyle`/`TextStyle` (all already
     resolved). `./gradlew :app:compileGithubDebugKotlin --offline` → **exit 0, BUILD
     SUCCESSFUL (3m 8s), 0 errors**; only pre-existing warnings elsewhere (deprecated
     `LocalClipboardManager`, `!!`, annotation targets) — none in `AppRoot.kt`.
  **Compile PASS achieved (Batch A).**
- Changed file (Batch A): `app/.../ui/AppRoot.kt` — `lockupTop` signature + body only
  (param type `Dp`→`Float`, result `.dp`-wrapped). Dirty tree preserved: 4 modified
  (AppRoot.kt, verify_integration_v1_1.py, MascotMark.kt, BRANDING_STATE.md) + 5 untracked.
- **Batch B (2026-12-25 23:52–~00:00 WIB) — COMPLETE.** `scripts/branding/verify_color_fidelity_v1_1.py`
  written (C01–C07 implemented; **C08/C09/C10 NOT DEFINED — no canonical in-repo definition; recorded as
  closure blocker, not fabricated**). Re-ran `generate_phase03a_evidence.py` (exit 0, 3 PNGs) and
  `verify_color_fidelity_v1_1.py` → **C01–C07 all PASS, exit 0, VERDICT PASS** (written to
  `docs/branding/PHASE03A_GATES.json`). Re-ran `verify_integration_v1_1.py` → **G1–G14 all PASS,
  exit 0** (V1 visual-qa-contact-sheet PENDING owner). Re-ran `test_vector_drawable_validator.py` →
  **7/7 OK, exit 0**. `aapt2 compile --dir app/src/main/res` → exit 0.
- **Batch C (evidence closure) — COMPLETE.** Produced `PHASE03A_FINAL_REPORT.md` (394 words),
  `ROOT_CAUSE.md`, `COLOUR_FIDELITY_MATRIX.md`, `PHASE03A_GATES.json`, the 3 corrected `phase03a_*.png`
  sheets (asset-level composites, NOT screenshots), `docs/branding/logs/` (3 logs), `SHA256SUMS`, and
  `docs/branding/DSHU-BRANDING-V1.1-PHASE03A-EVIDENCE.zip` (**1,232,075 bytes, 18 entries**;
  SHA256 `78871414127efb9c266c143b93d568db4600c951165638051aa627a6955ee3b0`). ZIP integrity verified
  (`zipfile.testzip` → no corrupt entries); extracted to fresh scratch and `sha256sum -c SHA256SUMS`
  → **17/17 OK, exit 0**. Excludes credentials, caches, `__pycache__`, temp artifacts.
- **Phase 03A commit — COMPLETE.** Commit `f2c79371114eebdee55326444857f65581552219`
  (`f2c79371`, 17 files, +1752/−24) on `feature/deepshu-branding-v1.1`. Only in-scope Phase 03A files
  committed; `__pycache__`, caches, and credentials **excluded**. **Final immutable candidate SHA:
  `f2c79371114eebdee55326444857f65581552219`.** Post-commit working tree: `BRANDING_STATE.md` modified
  (this checkpoint) + `scripts/branding/__pycache__/` untracked (cache, intentionally not committed).
- **Remaining open (not blockers for the machine-verifiable gates):**
  1. **Owner visual acceptance PENDING** — light-theme `BrandMark` ink-plate render (recorded pending;
     not claimed accepted). `vision_analyze` timed out this session; visual QA of the renders is deferred.
  2. **C08/C09/C10 NOT DEFINED** — owner must supply canonical gate definitions for full C01–C10 closure.
  3. Physical-device QA → Phase 05 (not run).
- Not started / unchanged: merges, pushes, production cutover, physical-device QA, iOS, Hermes guard,
  G8, Phase 04. **Phase 04 NOT authorized.** STOP at Phase 03A closure; await owner authorization.
- Exact next step: **Batch A STOPPED by owner. Do not auto-start Batch B** (await owner go).
