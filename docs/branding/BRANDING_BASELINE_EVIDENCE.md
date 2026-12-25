# BRANDING BASELINE EVIDENCE — Phase 01 (B0)

Verified 2026-12-25 (WIB) against `tmttimo5ratag/deepshu`. All checks below were re-run live in this session; nothing is carried over on trust.

## 1. G7 Android acceptance baseline (verified)

| Check | Result |
|---|---|
| Acceptance run `51649204447` (`gh run view -R tmttimo5ratag/deepshu`) | `completed` / `success`, head `cdbbb63a1efb3522a1854b06e104e43bcb955677` |
| Build run `51649258466` | `completed` / `success`, head `cdbbb63a1efb3522a1854b06e104e43bcb955677` |
| Acceptance branch `ci/android-regression-r5-2933061d` HEAD | `cdbbb63a1efb3522a1854b06e104e43bcb955677` |
| Acceptance worktree at that SHA | `git status --porcelain` = 0 lines (clean) |
| Evidence ZIP `DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip` | present, `sha256sum -c` against sidecar = `OK` |
| Evidence ZIP SHA-256 | `a2961d1abcde557d452e8b5f7fbb14d271124cca30ac0376ee7551b029422e79` |
| Pre-release `g7-acceptance-cdbbb63a` | exists, prerelease=true, target `cdbbb63a…` (APK for QA; physical-device QA still NOT RUN) |
| Verdict in ZIP | `G7 acceptance verdict: PASS` — tests=274 failures=0 skipped=0, priority 37/37, QWF-01 repeat 5/5, credential security tests 6/0, probe classes in acceptance = 0 |

## 2. Regression fixes present at the accepted SHA

| Fix | Evidence at `cdbbb63a` |
|---|---|
| QWF-01 harness defect (window-focus `waitUntil` vs `waitForIdle`) | `QuestionWindowFocusTest.kt:52,54,56,58,82` use `compose.waitUntil { … }`; original 1000 ms timeout and assertions preserved |
| Credential clipboard security regression | `NoCopyClipboard` / `NoCopyTextToolbar` in `sharedUi/.../ui/components/SecureContent.kt`; wired in `SecretControl.kt` and `ModelsScreen.kt`; `CredentialClipboardAcceptanceTest.kt` present (6 tests) |
| Probe classes excluded from acceptance | `find app/src/androidTest -name '*ProbeTest.kt' -o -name '*NegativeControl*.kt'` = 0 files |
| CI workflows present | `.github/workflows/{ci,conformance,fork-build,instrumentation,play,release,sponsors}.yml` |

## 3. Isolated branding branch

- Branch: `feature/deepshu-branding-v1.1`
- Created from: `cdbbb63a1efb3522a1854b06e104e43bcb955677` (the accepted SHA, not from any probe/docs branch)
- Worktree: `/home/timo/Project AI/dshu-branding`
- Canonical EDBV docs carried over docs-only: `git checkout 1997bb89 -- docs/edbv` (12 files: `EDBV_STATE.md`, `CI_RUN_MANIFEST.json`, `REGRESSION_RESULTS.md`, `ROOT_CAUSE_MATRIX.md`, …)
- No merge, no force push, no production cutover; branch not pushed at Phase 01.

## 4. Owner assets (verified)

| Asset | Repo path | SHA-256 | Dimensions |
|---|---|---|---|
| Logo mark | `brand/v1.1/source/deepshu-logo-owner-1797908627818.jpg` | `83d167c68ec4bbddef6648d2ad84759a65c9867ccf27cf808f35ad7f9838259e` | 2048×2048 |
| Loading reference | `brand/v1.1/source/deepshu-loading-reference-owner.jpg` | `690a69a45edb120f0b8269d1e107a4ff1eb62812fa74a4952e82c8b833d5501d` | 2048×2048 |

Both were verified visually (white whale / black bg / broken chain / red padlock, no text; loading reference text `DeepSHU` → `deepseek` → `uncensored` → `Your DeepSeek Harness, in your pocket.`). No discrepancy with the proposed text. Neither asset was recreated or altered; copies are byte-identical to the owner-supplied originals (hash match).

## 5. Phase 01 gate

| Gate condition | Status |
|---|---|
| G7 baseline verified | PASS |
| Clean isolated branding branch from accepted SHA | PASS |
| Original logo and loading reference verified | PASS |
| Complete inventory (launcher, splash, loading, internal surfaces, notifications, labels, legacy blue whale) | PASS — `docs/branding/BRANDING_INVENTORY.md` |
| Reproducible source mapping (manifest: version, names, package ID, source paths + SHA-256, derived paths, dimensions, generation method) | PASS — `brand/v1.1/branding-manifest.json` |
| Baseline evidence + checkpoint | PASS — this file + `docs/edbv/BRANDING_STATE.md` |
