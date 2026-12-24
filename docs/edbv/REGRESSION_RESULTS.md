# REGRESSION_RESULTS — G7 androidTest reconciliation

**Status: NOT PASS** — acceptance branch has not produced a green full-suite run yet.
Reconciliation is per-failure and per-run. No number in this file is inferred; each row names the
artifact it came from.

Method: EDBV v1.0. Success is measured by evidence, not by commit count. Failures are classified
individually — never by symptom similarity. Diagnostic probes are counted separately from
acceptance tests and never reported as acceptance failures.

---

## 1. Run-by-run census (actual XML, not logs)

| Run | Head | Branch | Test entries | Unique tests | Failures | Skipped |
|---|---|---|---|---|---|---|
| `51618975281` | `1be3b1c8` | probe | 277 | 277 | 9 | 0 |
| `51623052753` | `78f6c2d4` | probe | 279 | 279 | 8 | 0 |
| `51627068470` | `62c62e83` | probe | 285 | 285 | **8** | 0 |
| `51632111516` | `30199181` | probe | 286 | 286 | **7** | 0 |
| `51638198501` | `52968d78` | probe | — | — | — | — *(in flight at time of writing)* |
| `51638608488` | `42ee8f87` | **acceptance** | — | — | — | — *(in flight at time of writing)* |

Counts come from `tests` / `failures` / `skipped` attributes of every `TEST-*.xml` in the downloaded
artifact, summed per manifest. The three XMLs in a run are: the connected-run copy, the
`priority-results` copy, and the `full-results` copy — the first and third are the same suite, so
suite size is read from `full-results`, never by adding the three.

## 2. The "eight failures" — resolved

The ADDENDUM refers to eight failures in the latest full suite. That number is **run
`51627068470`**: 285 tests, 8 failures, decomposed as:

| # | Failure | Class |
|---|---|---|
| 1 | `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` | HOLD-01 · HARNESS_DEFECT |
| 2 | `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` | QST-01 · HARNESS_DEFECT |
| 3 | `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow` | QWF-01 · still open |
| 4 | `SelectionMechanismProbeTest#theRealTranscriptStartsASelection` | PRB (diagnostic) |
| 5 | `SelectionMechanismProbeTest#aSelectionInsideTheTranscriptsListWrapperStillReachesTheToolbar` | PRB (diagnostic) |
| 6 | `SelectionMechanismProbeTest#aBareSelectionContainerLongPressReachesTheTextToolbar` | PRB (diagnostic) |
| 7 | `SelectionToolbarControlProbeTest#theRecordingToolbarSeesATextFieldSelection` | PRB (diagnostic) |
| 8 | `SelectionToolbarControlProbeTest#aLongPressSelectsInsideABareContainerWithoutTheToolbar` | PRB (diagnostic) |

So: **3 non-probe failures, 5 diagnostic-probe failures.** The eight are not eight regressions and
not seven harness defects — the ADDENDUM's own rule applies: do not conclude the whole set is
harness defect without individual classification.

The next run (`51632111516`, +1 test, 286) shows the two proven harness fixes landing:
failures drop 8 → 7, and the two that disappear are exactly HOLD-01 and QST-01. QWF-01 and the five
probes remain. That is corroboration, not the proof — the proof is each test's own verdict:
`HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` **PASS** in the priority manifest,
`QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` **PASS** in the same
manifest.

## 3. Classification after this session

| ID | Failure | Class | Status | Evidence |
|---|---|---|---|---|
| SEC-01…07 | clipboard credential leak | PRODUCT_SECURITY_REGRESSION | **FIXED, proven** | `51627068470` full-results: `CredentialClipboardAcceptanceTest` 6/6 PASS |
| HOLD-01 | hold-gesture copy | HARNESS_DEFECT | **PROVEN, fix PASS** | `51632111516` priority manifest: PASS; previously failed at `HoldGestureTest.kt` substring match |
| QST-01 | card starvation | HARNESS_DEFECT | **PROVEN, fix PASS** | `51632111516` priority manifest: PASS; previously failed on a precondition line |
| QWF-01 | sheet close → focus release | **UNCLASSIFIED** | open | `51632111516` probe round 1 only narrowed it (see §4) |
| PRB-01…05 | selection probes | PROBE ONLY | not acceptance | probe classes; never ported to acceptance |

## 4. QWF-01 — what is proven and what is not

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

What that **proves**:

- the sheet really closes (`viewQuestions` 0 → 1, `closeButtons` 1 → 0) — hypothesis "click never
  reached the close affordance" is contradicted;
- `onDismiss` is never called (`dismissed=0`) — release happens via `DisposableEffect` /
  `LaunchedEffect` in `QuestionComposer.kt`, not via the dismiss callback;
- `paused` is already `false` after `waitForIdle()` — hypothesis "release is slower than the wait"
  is contradicted for the idle-synchronised path.

What that **does not prove**: the cause of the difference between the probe and the acceptance
test. The probe reads after `waitForIdle()`; the acceptance test asks `waitUntil { !paused }`. Every
other step is byte-identical. So exactly one variable is left: **the wait mechanism**.

Correction carried forward: `releasedAfterMs=16` is **an upper bound after idle**, not a release
latency — the probe calls `waitForIdle()` before reading, so the release happened *during* idle
synchronisation, before the timestamp was taken.

No timeout was raised. The 1000 ms budget is untouched; the probe deliberately reused it and started
polling only *after* it, to measure instead of negotiate.

## 5. What the acceptance branch must show

`ci/android-regression-r5-2933061d` @ `42ee8f87` carries the validated patches with **no probe
classes**: 274 `@Test` across 44 files, verified by `grep -rn "@Test"` over `app/src/androidTest`
and `app/src/github`.

Expected: 274 tests, and the remaining failure set — whatever it is — must be a subset of the
non-probe failures measured here. If a probe-only failure appears, the branch is contaminated. If
QWF-01 disappears, the acceptance test needs re-examination, because nothing in the port touches
the wait mechanism.

The Batch B/C fixes are confirmed **byte-identical** between the two branches
(`git diff 52968d78 -- <file>` empty for both `HoldGestureTest.kt` and
`QuestionCardStarvationTest.kt`), which is what makes "validated on one branch, safe on the other"
an evidence claim rather than an assumption.

## 6. Pending rows (not pass, not fail)

- `51638198501` (probe, `52968d78`, QWF three-arm probe) — in flight.
- `51638608488` (acceptance, `42ee8f87`, full 274) — in flight.
- APK acceptance from a green acceptance run — not produced.
- Physical-device confirmation of any of these — `DEVICE_REQUIRED`, not attempted.
