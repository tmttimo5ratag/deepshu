# FINAL_REPORT — DSHU R5 G7 (Compose security regression + acceptance)

Status: **INDEPENDENT_AUDIT_READY** — G7 CI acceptance PASS, security acceptance PASS, APK built
and published as a pre-release. Physical-device QA NOT RUN. Branding gate NOT INTEGRATED.

Method: EDBV v1.0 (evidence over commit count; per-failure classification; probes never counted as
acceptance; synthetic credentials only).

## 1. Status per gate

| Gate | Status | Evidence |
|---|---|---|
| QWF-01 verdict | **PASS** — HARNESS_DEFECT, proven, fixed | `51649204447` (274/274); repeat 5/5; mechanism in `docs/QWF-01-EXPERIMENT.md` |
| G7 CI acceptance | **PASS** | run `51649204447`, head `cdbbb63a1efb3522a1854b06e104e43bcb955677`, 274/274, priority 37/37, FULL_EXIT=0, PRIORITY_EXIT=0, 0 skipped, 0 probe classes |
| Security acceptance | **PASS** | `CredentialClipboardAcceptanceTest` 6/6 in `51649204447`; `SECURITY_AUDIT.md` |
| APK build | **PASS** | run `51649258466` (fork-build) at `cdbbb63a`; `com.deepshu.mobile.debug`, 0.25.0/2500, v2-signed, sha256 `641b78d3…b1da` |
| Branding acceptance | **NOT INTEGRATED** (separate gate) | launcher foreground is still the upstream blue whale (`#4968FA` gradient); no white whale / broken chain / red padlock, no branded splash/loading, no NAME MIGRATION DSHU asset |
| Evidence ZIP integrity | **PASS** | `DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip`, `unzip -t` ok, SHA256SUMS verified inside the zip |
| Physical device QA | **NOT RUN** | needs a real phone; `DEVICE_ACCEPTANCE_CHECKLIST.md` |
| Public release readiness | **NOT READY** | pre-release only (QA); branding gate open; no merge to main |

## 2. What changed (acceptance branch, `2933061d..cdbbb63a`, 17 files)

- **Security fix** — `sharedUi/.../SecureContent.kt`: `NoCopyTextToolbar`, `NoCopyClipboard`,
  `NoCopyClipboardProvider`; wired in `SecretControl.kt:134-141` and `ModelsScreen.kt:398-401`.
- **Acceptance test** — `CredentialClipboardAcceptanceTest.kt` (6 tests, incl. the negative
  control `plainFieldStillLeaksThroughKeyboardCopy`).
- **Harness fixes** — `HoldGestureTest.kt`, `QuestionCardStarvationTest.kt` (Batch B/C, unchanged
  from `52968d78`), `QuestionWindowFocusTest.kt` (QWF-01: `waitForIdle()` inside the `waitUntil`
  poll; assertion and 1000 ms timeout untouched).
- **CI** — instrumentation workflow runs priority, full, and a 5× isolated repeat of
  `QuestionWindowFocusTest`; exit codes recorded to `_evidence/*.txt`; XML + logcat uploaded.
- **Cleanup** — `cdbbb63a` removes two stray scratch files (`verify-block.py`, `__pycache__`) from
  the branch; no test or product file touched.

Full diff: `PATCH.diff` (1495 lines, 17 files, +1046/−52).

## 3. QWF-01 in one paragraph

`compose.waitUntil { !paused }` polls with `MainTestClock.advanceTimeByFrame()` + `Thread.sleep(10)`
and never waits for a real Choreographer frame; the release of the pause comes from a `Dialog`
teardown, which is delivered on a real frame. Three-arm probe `51638198501`: `waitForIdle` + read
sees `paused=false`; the test's own `waitUntil` times out at 1075 ms with `paused` still true and
then reads `false`; Compose idles (`reportsDuring500ms=0`). Fix: `waitForIdle()` inside the poll.
Negative control (no close click) still times out — the wait can still fail when the release never
happens. Full detail: `docs/QWF-01-EXPERIMENT.md`.

## 4. CI runs

| Run | Kind | Head | Result |
|---|---|---|---|
| `51649204447` | acceptance | `cdbbb63a` | **success** — 274/274, 37/37, repeat 5/5, exits 0 |
| `51649258466` | build | `cdbbb63a` | **success** — APK + SHA256SUMS |
| `51644287887` | acceptance | `4c6a0752` | success — 274/274 (first green) |
| `51644246080` | probe | `3d48c0e1` | failure by design — negative control both arms PASS |
| `51638198501` | probe | `52968d78` | failure by design — QWF-01 three-arm discriminator |
| `51638608488` | acceptance | `42ee8f87` | failure — 274 tests, 1 failure (QWF-01) |
| `51632111516` | probe | `30199181` | failure — 286 tests, 7 failures (3 non-probe + 4 probe) |

Full manifest: `docs/CI_RUN_MANIFEST.json`.

## 5. APK

- `app-github-debug.apk` — package `com.deepshu.mobile.debug`, versionName `0.25.0`,
  versionCode `2500`, compileSdk 35, debug-signed (APK Signing Block v2 present, no v1 entries),
  550 zip entries, 32 845 731 bytes
- sha256 `641b78d3a2be2d072821e23079824854289f7f1cb9d182565e42b60841e5b1da`
- build run `51649258466` at `cdbbb63a`; `app-github-release-unsigned.apk` also built (unsigned)
- pre-release: https://github.com/tmttimo5ratag/deepshu/releases/tag/g7-acceptance-cdbbb63a
- direct APK: https://github.com/tmttimo5ratag/deepshu/releases/download/g7-acceptance-cdbbb63a/app-github-debug.apk

## 6. Constraints honoured

No merge, no force push, no production cutover, no heavy build on the PC (all builds on
GitHub-hosted runners), no admission controller, no Hermes guard change, HERMES-MG-01 and FP-4 left
deferred, G8 not opened. No new push while a run was active.

## 7. Open items (not blockers for independent audit)

1. Branding gate — canonical logo set, splash/loading, NAME MIGRATION DSHU: not integrated.
2. Physical-device QA — not run; checklist provided.
3. Public release — not ready until 1 and 2 close.
