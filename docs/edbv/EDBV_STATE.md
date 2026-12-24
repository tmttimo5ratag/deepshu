# EDBV_STATE — G7 Checkpoint

Updated: 2026-12-25 01:00 WIB (session `20261224_014840_e93215fb`, after ADDENDUM 01)

Single source of truth for "where were we". Detail belongs in `FAILURE_MATRIX.md`,
`EVIDENCE_INDEX.md`, `REGRESSION_RESULTS.md` and `ROOT_CAUSE_MATRIX.md`; this file stays short.

## Repository
- Path: `/home/timo/Project AI/dshu-ci-lint`
- Remote: `github.com:tmttimo5ratag/deepshu.git` (fork). `upstream` =
  `sorsama/deepseek-harness-mobile` and is **never pushed to**.
- Active branch: `ci/g7-probe-selection`
- HEAD: `ab22d50f` — "docs(edbv): add the five G7 evidence documents that were missing"
  (local, **not pushed** — pushing would queue a run behind the two in flight)
- Probe earlier: `52968d78` (QWF three-arm probe), `30199181`, `5ab462c2`, `62c62e83`
- Acceptance branch: `ci/android-regression-r5-2933061d` @ `42ee8f87` — validated patches only,
  274 `@Test`, 0 probe classes, Batch B/C byte-identical to `52968d78`.

## gh CLI gotcha (cost a wasted poll)
`gh repo view` / `gh run list` in this checkout default to the **upstream** repo
(`sorsama/deepseek-harness-mobile`), which has none of the probe runs — so a plain `gh run list`
shows only `main` runs and looks like "the run vanished". Every run query must pass
`-R tmttimo5ratag/deepshu`.

## Active CI (both in flight at time of writing)
- Run `51638198501` — head `52968d78`, probe branch, **in_progress** at suite step. QWF-01
  discriminator: three arms (waitForIdle+read / waitUntil captured / exact sequence + focus counter).
- Run `51638608488` — head `42ee8f87`, acceptance branch, **in_progress**. 274 tests. This is the
  run that decides whether the acceptance branch is safe after the ported patches — nothing else
  decides it.

## Completed evidence
- Run `51632111516` (head `30199181`) — completed **failure**, 286 tests / 7 failures,
  `PRIORITY_EXIT=1`, `FULL_EXIT=1`. **HOLD-01 and QST-01 PASS** in the priority manifest (12 tests /
  2 failures, both non-fix). Local: `g7r29a/`, `r29.log`.
- Run `51627068470` (head `62c62e83`) — completed **failure**, 285 tests / **8 failures** — the
  "eight" the ADDENDUM names. `CredentialClipboardAcceptanceTest` **6/6 PASS**. Local: `r27.log`,
  `g7-r27/`.
- Run `51630649907` (head `5ab462c2`) — compile failure, 0 tests: `Unresolved reference 'onNode'`
  at `QuestionWindowFocusProbeTest.kt:17:33`. Fixed in `30199181`. Local: `r28.log`, `g7-r28/`.
- Run `51623052753` (head `78f6c2d4`) — 279 tests / 8 failures. `HoldSummaryTextProbeTest` PASS.
- Run `51618975281` (head `1be3b1c8`) — 277 tests / 9 failures. `SelectionDismissTest` 7/7 PASS.

## Proven results (do not redo)
- **SEC-01…07 PRODUCT_SECURITY_REGRESSION, fixed.** Guarded fields leaked through the platform
  keyboard path (`Clipboard.setClipEntry` called from Compose 1.11.2 selection managers); fixed by
  `NoCopyClipboard` at `LocalClipboard` (drop `setClipEntry`, forward `getClipEntry` so paste
  survives). Acceptance class 6/6 PASS on `51627068470`. Selection not disabled globally.
- **HOLD-01 = HARNESS_DEFECT, proven + fixed.** `TechnicalText.kt:16` wraps the summary with
  `\u2066…\u2069` bidi isolates via `ChatNodeItem.kt:630`; exact-match assertion could not see the
  substring. Fix: substring match on exactly one node. Clipboard assertion kept. PASS on `51632111516`.
- **QST-01 = HARNESS_DEFECT, proven + fixed.** `fieldBounds()` measured without scrolling; the
  file's own docstring says an off-screen field reports `Rect.Zero`. Fix: `reachableFieldBounds()`
  scrolls first. Assertion itself untouched. PASS on `51632111516`.
- **G7.5 `SelectionDismissTest` 7/7 PASS** — old `RecordingToolbar` was the harness defect.
- **No dependency changes** anywhere between `f158ef09` and `42ee8f87`.

## Unverified (do not report as PASS)
- **QWF-01** — `UNCLASSIFIED`. Round-1 probe proved the sheet closes, `onDismiss` never runs, and
  `paused` is already false after `waitForIdle()` (`releasedAfterMs=16` = upper bound *after idle*,
  not a latency). Only remaining variable: the wait mechanism (`waitUntil { !paused }` vs
  `waitForIdle()`+read). Three arms in flight. Timeout NOT raised.
- **Acceptance branch green after the port** — `51638608488` decides this.
- 5 probe-class failures (`SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2)
  are diagnostic only; absent from the acceptance tree.
- Physical-device acceptance — all `NOT RUN`, see `DEVICE_ACCEPTANCE_CHECKLIST.md`.
- `DEVICE_REQUIRED` classification for any failure — not available evidence.

## Next action (ordered)
1. Read `51638198501` — assign the QWF-01 verdict from the three-arm numbers. If a mechanism is
   proven, fix it; otherwise keep UNCLASSIFIED with the numbers recorded. No timeout inflation.
2. Read `51638608488` — this is the acceptance verdict. Expect 274 tests; the failure set must be a
   subset of the non-probe failures. Any probe-only failure means contamination.
3. If both are green on their respective scopes: build `SHA256SUMS` + the evidence ZIP, then stop
   for independent audit. Status becomes PASS only when `51638608488`'s gate prints a pass.
4. Push the docs commit `ab22d50f` **after** the in-flight runs finish (a push to `ci/g7-probe-*`
   triggers another run and would queue behind them).

## Rollback reference
- Probe branch: `git reset --hard 52968d78` drops only the docs commit `ab22d50f` (docs, no code).
- Acceptance branch: `git reset --hard f158ef09` drops the ported commit `42ee8f87`; the worktree
  `acc-r5` can be removed with `git worktree remove` without touching the branch.

## Host
- Mem total 19349 MB, available 9047 MB; swap 17866 MB total, 5061 MB used — no heavy build on the
  PC (policy: GitHub-hosted runners only).
