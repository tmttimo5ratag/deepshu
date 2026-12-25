# EDBV_STATE — G7 Checkpoint

Updated: 2026-12-25 (session `20261224_014840_e93215fb`, final handoff)

Single source of truth for "where were we". Detail belongs in `FAILURE_MATRIX.md`,
`EVIDENCE_INDEX.md`, `REGRESSION_RESULTS.md` and `ROOT_CAUSE_MATRIX.md`; this file stays short.

**Checkpoint: INDEPENDENT_AUDIT_READY**

## Repository
- Path: `/home/timo/Project AI/dshu-ci-lint`
- Remote: `github.com:tmttimo5ratag/deepshu.git` (fork). `upstream` =
  `sorsama/deepseek-harness-mobile` and is **never pushed to**.
- Active branch: `ci/g7-probe-selection` — docs + packaging script only, no test code.
- Acceptance branch: `ci/android-regression-r5-2933061d` @ **`cdbbb63a`** (immutable), 274 `@Test`,
  0 probe classes, Batch B/C byte-identical to `52968d78`.

## gh CLI gotcha
`gh repo view` / `gh run list` in this checkout default to the **upstream** repo
(`sorsama/deepseek-harness-mobile`), which has none of the probe runs. Every run query must pass
`-R tmttimo5ratag/deepshu`.

## Final CI state (all completed)
| Run | Kind | Head | Result |
|---|---|---|---|
| `51649204447` | acceptance | `cdbbb63a` | **success** — 274/274, priority 37/37, repeat 5/5, exits 0 |
| `51649258466` | build | `cdbbb63a` | **success** — APK sha256 `641b78d3…b1da` |
| `51644287887` | acceptance | `4c6a0752` | success — 274/274 (first green) |
| `51644246080` | probe | `3d48c0e1` | failure by design — negative control both arms PASS |
| `51638198501` | probe | `52968d78` | failure by design — QWF-01 three-arm discriminator |
| `51638608488` | acceptance | `42ee8f87` | failure — 274 tests, 1 failure (QWF-01) |
| `51632111516` | probe | `30199181` | failure — 286 tests, 7 failures (3 non-probe + 4 probe) |

## Proven results (do not redo)
- **SEC-01…07 PRODUCT_SECURITY_REGRESSION, fixed.** `NoCopyClipboard` / `NoCopyTextToolbar` at
  `LocalClipboard` / `LocalTextToolbar` (`SecureContent.kt`), wired at `SecretControl.kt:134-141`
  and `ModelsScreen.kt:398-401`. `CredentialClipboardAcceptanceTest` 6/6 PASS on `51627068470`,
  `51644287887`, `51649204447`.
- **HOLD-01 = HARNESS_DEFECT, proven + fixed.** Bidi isolates `\u2066…\u2069` around the summary;
  fix: substring match on exactly one node. PASS on `51632111516`.
- **QST-01 = HARNESS_DEFECT, proven + fixed.** `fieldBounds()` measured without scrolling; fix:
  `reachableFieldBounds()` scrolls first. PASS on `51632111516`.
- **QWF-01 = HARNESS_DEFECT, proven + fixed.** `waitUntil` polls with `advanceTimeByFrame()` +
  `Thread.sleep(10)` and never `waitForNextChoreographerFrame()`; the release comes from a `Dialog`
  teardown on a real frame. Fix: `waitUntil(1_000) { waitForIdle(); !paused }`. Assertion, timeout
  and production code untouched. PASS on `51644287887` + `51649204447`; repeat 5/5; negative
  control `51644246080` still times out without the close click.
- **G7.5 `SelectionDismissTest` 7/7 PASS.**
- **No dependency changes** anywhere between `f158ef09` and `cdbbb63a`.

## Not covered (do not report as PASS)
- Branding gate — launcher foreground still upstream blue whale; no white whale / broken chain /
  red padlock, no branded splash/loading, no NAME MIGRATION DSHU. Separate gate.
- Physical-device acceptance — all `NOT RUN`, see `DEVICE_ACCEPTANCE_CHECKLIST.md`.
- Public release readiness — NOT READY until both above close.
- 5 probe-class failures (`SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2)
  are diagnostic only; absent from the acceptance tree.

## Next action
1. Independent audit reads `DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip` (built by
   `scripts/build-g7-evidence.sh`).
2. Branding gate needs its own authorization.
3. Physical-device QA against pre-release `g7-acceptance-cdbbb63a`.

## Rollback reference
- Probe branch: `git reset --hard 52968d78` drops only the docs commits (docs, no code).
- Acceptance branch: `git reset --hard f158ef09` drops the ported work; the worktree `acc-r5` can
  be removed with `git worktree remove` without touching the branch.
