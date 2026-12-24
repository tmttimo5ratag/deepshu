# EDBV_STATE — G7 Checkpoint

Updated: 2026-12-25 (session `20261224_014840_e93215fb`)

Single source of truth for "where were we". Detail belongs in `FAILURE_MATRIX.md` and
`EVIDENCE_INDEX.md`; this file stays short enough to read in one screen.

## Repository
- Path: `/home/timo/Project AI/dshu-ci-lint`
- Remote: `github.com:tmttimo5ratag/deepshu.git` (fork). `upstream` =
  `sorsama/deepseek-harness-mobile` and is **never pushed to**.
- Active branch: `ci/g7-probe-selection`
- HEAD: `30199181` — "test(android): fix probe import — onNode is a rule member, not an extension"
- Previous HEAD: `5ab462c2` — Batch B/C harness fixes + QWF-01 probe (compile failure on
  `51630649907`, cause: bad import)
- Acceptance branch: `ci/android-regression-r5-2933061d` @ `f158ef09` — **still has no G7.4
  production patch**. Ported copy staged in worktree
  `~/.hermes/profiles/infra-ai/cache/scratch/acc-r5` (10 files, 274 `@Test`, 0 probe classes,
  no dependency changes vs `f158ef09`).

## gh CLI gotcha (cost a wasted poll)
`gh repo view` / `gh run list` in this checkout default to the **upstream** repo
(`sorsama/deepseek-harness-mobile`), which has none of the probe runs — so a plain `gh run list`
shows only `main` runs and looks like "the run vanished". Every run query must pass
`-R tmttimo5ratag/deepshu`.

## Active CI
- Run `51632111516` — head `30199181`, **in progress**. Compile gate passed (dependency warm-up
  `success`), emulator step running. This is the first run in which the QWF-01 probe executes.

## Completed evidence
- Run `51627068470` (head `62c62e83`) — completed **failure**, full suite `285 tests / 8 failures`.
  `CredentialClipboardAcceptanceTest` **6/6 PASS**. Local: `r27.log`, `g7-r27/`.
- Run `51630649907` (head `5ab462c2`) — completed **failure**, **compile** failure, 0 tests:
  `QuestionWindowFocusProbeTest.kt:17:33 Unresolved reference 'onNode'`. Artifact `g7-r28/` holds
  only `run-metadata.txt` + `apk-sha256.txt` (no exit files, because the emulator never ran).
  Local: `r28.log`. Cause fixed in `30199181`.
- Run `51623052753` (head `78f6c2d4`) — completed failure, `279 tests / 8 failures`,
  `xml_files=2 tests=279 failures=8 skipped=0 classes=47`, natural completion, exit files present.
  Local: `r26.log`, `g7-r26b/`.
- Run `51618975281` (head `1be3b1c8`) — 277 tests, 9 failures. `SelectionDismissTest` 7/7 PASS.
  Local: `r25.log`, `g7-r25/`.

## Proven results (do not redo)
- **G7.3 PRODUCT_SECURITY_REGRESSION proven.** Positive control passed (an unguarded field leaks),
  and a field guarded only by the old `NoCopyTextToolbar` leaked through Ctrl+A/Ctrl+C.
- **G7.4 fix proven for the keyboard path** — `NoCopyClipboard` on `LocalClipboard`; all five
  `CredentialClipboardProbeTest` cases PASS on run `51623052753`, and the acceptance class passes
  6/6 on `51627068470`.
- **G7.5 `SelectionDismissTest` 7/7 PASS** with `RecordingContextMenuProvider`, assertions unchanged
  → the old `RecordingToolbar` is a `HARNESS_DEFECT`.
- **HOLD-01 = HARNESS_DEFECT, root cause proven** — `HoldSummaryTextProbeTest` PASS on device
  (`substring > 0`) while the exact-match assertion failed; source is `TechnicalText.kt:16`
  (`\u2066…\u2069` bidi isolates) via `ChatNodeItem.kt:630`.
- **QST-01 = HARNESS_DEFECT, root cause proven** — the precondition at
  `QuestionCardStarvationTest.kt:116` measured `fieldBounds()` without scrolling, while the file's
  own docstring (`:91-93`) says a field below the fold of a *working* scroll also reports
  `Rect.Zero`; `QuestionCardLayoutTest` passes at 700dp with a real body and action row.
- **No dependency changes** between `f158ef09` and `30199181` (`git diff --stat` over
  `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `settings.gradle.kts`,
  `gradle.properties` is empty).

## Unverified (do not report as PASS)
- Batch B fix (`HoldGestureTest.holdOn`: substring + exactly-one node) — no green run yet.
- Batch C fix (`QuestionCardStarvationTest.reachableFieldBounds`: `performScrollTo()` first) — no
  green run yet.
- QWF-01 (`QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow`) —
  still **UNCLASSIFIED**. The probe measures sheet count, close affordances, field count, `paused`,
  `onDismiss` and release latency; it has never executed before `51632111516`. Timeout was NOT
  raised.
- 5 probe-class failures (`SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2)
  are experimental probes and must not enter acceptance — confirmed absent from the acceptance tree
  (`grep -l ProbeTest` → 0 files).
- Acceptance branch green after the port — not executed yet.

## Next action (ordered)
1. Read `51632111516`: if HOLD-01 + QST-01 pass, mark Batch B and C **PASS** with that run id, and
   classify QWF-01 from the probe's measured numbers.
2. Fix QWF-01 only if the probe proves a root cause; otherwise keep it UNCLASSIFIED and record the
   probe numbers as evidence (no timeout inflation).
3. Commit + push the staged port in worktree `acc-r5` to `ci/android-regression-r5-2933061d`, then
   run the full suite — that run is the acceptance evidence.
4. Reconcile the actual test count from that commit's XML (not from the historical 305).
5. Build deliverables: `ANDROID-G7-INSTRUMENTATION.md`, `ROOT_CAUSE_MATRIX.md`,
   `REGRESSION_RESULTS.md`, `CI_RUN_MANIFEST.json`, `DEVICE_ACCEPTANCE_CHECKLIST.md`,
   `SHA256SUMS`, evidence ZIP. Then stop for independent audit.

## Rollback reference
- Probe branch: `git reset --hard 78f6c2d4` drops `62c62e83`, `5ab462c2`, `30199181`.
- Acceptance branch stays at `f158ef09` until the ported commit is validated; the worktree can be
  discarded with `git worktree remove` without touching the branch.

## Host
- Mem total 19349 MB, available 9047 MB; swap 17866 MB total, 5061 MB used — no heavy build on the
  PC (policy: GitHub-hosted runners only).
