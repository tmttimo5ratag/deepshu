# REGRESSION_RESULTS — G7 androidTest reconciliation

**Status: PASS** — acceptance run `51644287887` on head `4c6a0752` (274/274, priority 37/37,
QWF-01 repeat 5/5). A cleanup commit `cdbbb63a` (removes two stray scratch files, no test or
product change) is the final acceptance head and has its own run `51649204447`.

Reconciliation is per-failure and per-run. No number in this file is inferred; each row names the
artifact it came from.

Method: EDBV v1.0. Success is measured by evidence, not by commit count. Failures are classified
individually — never by symptom similarity. Diagnostic probes are counted separately from
acceptance tests and never reported as acceptance failures.

---

## 1. Run-by-run census (actual XML, not logs)

| Run | Head | Branch | Unique tests | Failures | Skipped |
|---|---|---|---|---|---|
| `51618975281` | `1be3b1c8` | probe | 277 | 9 | 0 |
| `51623052753` | `78f6c2d4` | probe | 279 | 8 | 0 |
| `51627068470` | `62c62e83` | probe | 285 | **8** | 0 |
| `51632111516` | `30199181` | probe | 286 | **7** | 0 |
| `51638198501` | `52968d78` | probe | 286 | 7 | 0 |
| `51638608488` | `42ee8f87` | **acceptance** | 274 | **1** | 0 |
| `51644246080` | `3d48c0e1` | probe | 286 | 7 | 0 |
| `51644287887` | `4c6a0752` | **acceptance** | **274** | **0** | **0** |
| `51649204447` | `cdbbb63a` | **acceptance** | see §7 | | |

Counts come from `testcase` entries of every `TEST-*.xml` in the downloaded artifact, deduped by
`classname#name`. The three XMLs in a run are: the connected-run copy, the `priority-results` copy,
and the `full-results` copy — the first and third are the same suite, so suite size is read from
`full-results`, never by adding the three.

## 2. The "eight failures" — resolved

The ADDENDUM refers to eight failures in the latest full suite. That number is **run
`51627068470`**: 285 tests, 8 failures, decomposed as:

| # | Failure | Class |
|---|---|---|
| 1 | `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` | HOLD-01 · HARNESS_DEFECT |
| 2 | `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` | QST-01 · HARNESS_DEFECT |
| 3 | `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow` | QWF-01 · HARNESS_DEFECT (see §4) |
| 4 | `SelectionMechanismProbeTest#theRealTranscriptStartsASelection` | PRB (diagnostic) |
| 5 | `SelectionMechanismProbeTest#aSelectionInsideTheTranscriptsListWrapperStillReachesTheToolbar` | PRB (diagnostic) |
| 6 | `SelectionMechanismProbeTest#aBareSelectionContainerLongPressReachesTheTextToolbar` | PRB (diagnostic) |
| 7 | `SelectionToolbarControlProbeTest#theRecordingToolbarSeesATextFieldSelection` | PRB (diagnostic) |
| 8 | `SelectionToolbarControlProbeTest#aLongPressSelectsInsideABareContainerWithoutTheToolbar` | PRB (diagnostic) |

So: **3 non-probe failures, 5 diagnostic-probe failures.** The eight are not eight regressions and
not seven harness defects — the ADDENDUM's own rule applies: do not conclude the whole set is
harness defect without individual classification.

Run `51632111516` (+1 test, 286) shows HOLD-01 and QST-01 landing: failures drop 8 → 7, and the two
that disappear are exactly those two. The proof is each test's own verdict:
`HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` **PASS** in the priority manifest,
`QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` **PASS** in the same
manifest.

## 3. Classification after this session

| ID | Failure | Class | Status | Evidence |
|---|---|---|---|---|
| SEC-01…07 | clipboard credential leak | PRODUCT_SECURITY_REGRESSION | **FIXED, proven** | `51627068470` full-results: `CredentialClipboardAcceptanceTest` 6/6 PASS; `51644287887` full-results: same class PASS |
| HOLD-01 | hold-gesture copy | HARNESS_DEFECT | **PROVEN, fix PASS** | `51632111516` priority manifest: PASS |
| QST-01 | card starvation | HARNESS_DEFECT | **PROVEN, fix PASS** | `51632111516` priority manifest: PASS |
| QWF-01 | sheet close → focus release | HARNESS_DEFECT | **PROVEN, fix PASS** | `51644287887`: 274/274, repeat 5/5; mechanism in `QWF-01-EXPERIMENT.md` |
| PRB-01…05 | selection probes | PROBE ONLY | not acceptance | probe classes; never ported to acceptance |

## 4. QWF-01 — verdict

Failing line: `QuestionWindowFocusTest.kt:84`, `compose.waitUntil { !paused }`, message
`ComposeTimeoutException: Condition still not satisfied after 1000 ms`.

Probe round 1 (run `51632111516`) measured, verbatim from the XML failure message:

```
initial      paused=false dismissed=0 viewQuestions=1 closeButtons=0 fields=1
afterFocusInline  paused=false dismissed=0 viewQuestions=1 closeButtons=0 fields=1
afterOpenSheet    paused=false dismissed=0 viewQuestions=0 closeButtons=1 fields=1
afterFocusSheet   paused=true  dismissed=0 viewQuestions=0 closeButtons=1 fields=1
afterCloseClick   paused=false dismissed=0 viewQuestions=1 closeButtons=0 fields=1
releasedAfterMs=16  (started polling after the 1000 ms wait the test uses)
afterPoll         paused=false dismissed=0 viewQuestions=1 closeButtons=0 fields=1
```

Round 2 — three-arm probe, run `51638198501` (head `52968d78`):

```
ARM1 waitForIdle + read      -> paused=false reports=8
ARM2 waitUntil (the test's)  -> threw=true afterMs=1075 pausedAfter=true, then paused=false
ARM3 report count, 500 ms    -> reportsDuring500ms=0
```

Bytecode (`ui-test-android:1.11.2`, `javap -p -c`):

- `AndroidComposeUiTestImpl.waitUntil` = `advanceTimeByFrame()` + `Thread.sleep(10)`; no
  `waitForNextChoreographerFrame()`.
- `waitForIdle` = `waitForComposeRoots` + `runUntilIdle` + `waitForNextChoreographerFrame()`.

Conclusion: the release happens (ARM1), Compose idles (ARM3), and the acceptance wait primitive
cannot see the dialog-teardown frame (bytecode + ARM2). **HARNESS_DEFECT**. The same primitive
passing at line 83 is explained: setting the pause is a test-clock recomposition; releasing it
needs the real frame.

Fix: `compose.waitUntil(timeoutMillis = 1_000) { compose.waitForIdle(); !paused }` — assertion,
timeout and production code untouched. Full detail: `QWF-01-EXPERIMENT.md`.

Negative control (probe branch, run `51644246080`): `QuestionWindowFocusNegativeControlTest`
negative arm (no close click) times out with `paused` still true; positive arm passes. Both PASS.

## 5. Acceptance evidence — run `51644287887` (head `4c6a0752`)

- `FULL_EXIT=0`, `PRIORITY_EXIT=0`, `REPEAT_1..5_EXIT=0`, `QWF_REPEAT_EXIT=0`
- full-results: **274 tests, 0 failures, 0 skipped, 44 classes**
- priority-results: **37 tests, 0 failures, 0 skipped, 9 classes**
- repeat-results 1..5: each 2 tests (`QuestionWindowFocusTest`), 0 failures
- probe-class references in the acceptance artifact: 0
- `CredentialClipboardAcceptanceTest`: present, 0 failures
- APK sha256 (from run evidence): `d689b41bb7c67842e2ac6e5603e4262cfaa44f47d5ef74f50cad021e186d6514`
  (`app-github-debug.apk`)

Batch B/C fixes are confirmed byte-identical between the two branches (`git diff 52968d78 -- <file>`
empty for both `HoldGestureTest.kt` and `QuestionCardStarvationTest.kt`).

## 6. Head note

`4c6a0752` accidentally carried two scratch files (`verify-block.py`, `__pycache__/…pyc`), a local
copy of the workflow verify block. Nothing referenced them and they are not test classes, but the
acceptance branch should carry only validated patches, so `cdbbb63a` removes them and the
acceptance run was repeated on that head. No test source, harness or product file changed between
the two heads (`git diff 4c6a0752 cdbbb63a --stat` = those two deletions only).

## 7. Final acceptance head — run `51649204447`

`cdbbb63a` (cleanup commit: removes only `verify-block.py` and `__pycache__/…pyc`, no test or
product change) re-ran the acceptance workflow:

- `FULL_EXIT=0`, `PRIORITY_EXIT=0`, `REPEAT_1..5_EXIT=0`, `QWF_REPEAT_EXIT=0`
- full-results: **274 tests, 0 failures, 0 skipped, 44 classes**
- priority-results: **37 tests, 0 failures, 0 skipped, 9 classes**
- repeat-results 1..5: 2 tests each (`QuestionWindowFocusTest`), 0 failures
- probe-class references: 0
- `CredentialClipboardAcceptanceTest`: 6 tests, 0 failures
- APK (instrumentation job): `c3aa792aafeb29b09c42fc08d1ca59477641fe465f48e071b0de16fe5a6d9e19`
- APK (build run `51649258466`): `641b78d3a2be2d072821e23079824854289f7f1cb9d182565e42b60841e5b1da`,
  `com.deepshu.mobile.debug` 0.25.0/2500, v2-signed, pre-release `g7-acceptance-cdbbb63a`

## 8. Not covered here

- Physical-device confirmation — `DEVICE_REQUIRED`, not attempted (`DEVICE_ACCEPTANCE_CHECKLIST.md`).
- Branding gate (canonical logo set, splash/loading, NAME MIGRATION DSHU) — not integrated.
- Public release — not ready until both close.
