# FAILURE_MATRIX — G7 Android instrumentation

Evidence base: run `51632111516` (head `30199181`, 286 tests, 7 failures) for the fix verdicts;
run `51627068470` (head `62c62e83`, 285 tests, 8 failures) for the eight-failure reconciliation;
run `51623052753` (head `78f6c2d4`, 279 tests, 8 failures) and run `51618975281` (head `1be3b1c8`,
277 tests, 9 failures) for the root-cause experiments. Full reconciliation: `REGRESSION_RESULTS.md`,
mechanisms: `ROOT_CAUSE_MATRIX.md`.
Columns are evidence, not narration. `Root cause` stays UNPROVEN until an experiment proves it.

## Security batch (A)

| ID | Test | Symptom | Expected | Actual | Class | Root cause | Severity | Fix | Validation |
|----|------|---------|----------|--------|-------|-----------|----------|-----|------------|
| SEC-01 | `CredentialClipboardProbeTest#keyFieldMustNotLeakThroughTheKeyboardCopyControl` | `SYNTHETIC-DUMMY-CREDENTIAL-0001` reached the system clipboard via Ctrl+A/Ctrl+C on a field guarded only by `NoCopyTextToolbar` | credential never reaches clipboard | clipboard held the credential | **PRODUCT_SECURITY_REGRESSION** | `NoCopyTextToolbar` only strips menu callbacks; Compose writes the clipboard through `Clipboard.setClipEntry`, a different path | P0 | `NoCopyClipboard` wraps `LocalClipboard`, `setClipEntry` refused, `getClipEntry` forwarded | PASS on `51623052753` (5/5 probe security tests green) |

## Security acceptance addendum (batch A2, commit `62c62e83`) — **PASS**

Evidence: run `51627068470` (head `62c62e83`), full suite `285 tests / 8 failures`.
All six `@Test` methods of `CredentialClipboardAcceptanceTest` PASS; the 7th member of the file is
the `seedClipboard` helper. Parsed from `full-results` XML, not from the console summary.

| ID | Test | Measures | Status |
|----|------|----------|--------|
| SEC-02 | `plainFieldStillLeaksThroughKeyboardCopy` | positive control: unguarded field must leak | **PASS** `51627068470` |
| SEC-03 | `guardedHiddenFieldBlocksCtrlC` | hidden credential, Ctrl+C | **PASS** |
| SEC-04 | `guardedVisibleFieldBlocksCtrlC` | revealed credential, Ctrl+C | **PASS** |
| SEC-05 | `guardedCtrlXNeitherLeaksNorEatsTheCredential` | Ctrl+X: no leak AND field not emptied | **PASS** |
| SEC-06 | `aBlockedCopyOrCutLeavesThePreviousClipboardIntact` | previous clipboard survives both chords | **PASS** |
| SEC-07 | `guardedFieldStillPastesThroughTheKeyboard` | paste (read) still works via keyboard | **PASS** |

**Batch A verdict: PASS.** The scoped `LocalClipboard` guard holds for Copy, Cut, keyboard and the
platform menu, for hidden and revealed credentials, keeps the previous clipboard intact, keeps Paste
working, and leaves the positive control leaking as it should. Ctrl+X does not eat the credential.

### Bytecode evidence for SEC-05 (FACT, not hypothesis)
`javap -c` on foundation 1.11.2 `TextFieldSelectionState`:
`cut()` calls `cutWithResult()` (which mutates the text) **and then** `setClipEntry(...)`.
Therefore dropping `setClipEntry` alone can make Ctrl+X delete the credential without copying it.
SEC-05 exists precisely to measure that. Do not assert the fix is safe for Cut without SEC-05 green.

### Call-site audit (requirement #7)
- Guarded subtrees: `SecretControl.kt:134-141`, `ModelsScreen.kt:395-402`, `ProjectDialogs.kt:263-270`.
- Only direct system-clipboard write outside `LocalClipboard` in production:
  `AccountText.kt:68-78` `androidSensitiveClipboardWriter` → `setPrimaryClip`, called from
  `AccountPage.kt:313` `copySensitive(context, acct_title, link)` for an explicit user "copy link"
  action on an auth URL. Not inside a credential field subtree; explicit user intent; marks
  `EXTRA_IS_SENSITIVE`. No credential value flows through it. Verified by grep, not by bytecode alone.

## Harness batch (B) — HoldGesture

| ID | Test | Symptom | Class | Root cause | Status |
|----|------|---------|-------|-----------|--------|
| HOLD-01 | `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` | `Expected exactly '1' node but could not find any node that satisfies: (Text + InputText + EditableText contains 'List the sources' (ignoreCase: false))` | **HARNESS_DEFECT** (root cause PROVEN, **fix PASS**) | PROVEN by device experiment: `HoldSummaryTextProbeTest#theCommandSummaryIsWrappedInBidiIsolates` **PASSES** on `51623052753` (substring>0) while the exact-match query finds 0 nodes in the same tree → the text is rendered but wrapped in bidi isolates by `technicalDisplay` (`TechnicalText.kt:16`, applied at `ChatNodeItem.kt:630` for non-`Other` variants; `bash` → `ToolRowVariant.Bash`). The product is correct; the query was wrong | fix in `5ab462c2`: `holdOn` now substring-matches and still requires exactly one row. **PASS on `51632111516`** (priority manifest) — the clipboard-behaviour assertion is unchanged |

## Question UI batch (C)

| ID | Test | Symptom | Class | Root cause | Status |
|----|------|---------|-------|-----------|--------|
| QST-01 | `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` | fails at `:116` precondition (`ROOMY_HEIGHT=700dp`), *not* at the defect assertion (`:124`, `:131`): `the field should start in view. Actual: Rect.fromLTRB(0.0, 0.0, 0.0, 0.0)` | **HARNESS_DEFECT** (root cause PROVEN, **fix PASS**) | PROVEN by self-contradiction in the file: `bodyHeight()`'s docstring (`:91-93`) states a field below the fold of a *working* scroll reports `Rect.Zero` exactly as a starved one does, and `QuestionCardLayoutTest` (`:119-131`) proves the same card at 700dp keeps a real body and a whole action row — `Submit` passed at `:115` in the same run. The un-scrolled `fieldBounds()` measured the fold, not starvation | fix in `5ab462c2`: `reachableFieldBounds()` scrolls to the field first; the defect assertions are unchanged. **PASS on `51632111516`** (priority manifest) |
| QWF-01 | `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow` | `ComposeTimeoutException: Condition still not satisfied after 1000 ms` at `:84` (`waitUntil { !paused }` after the sheet close click) | **UNCLASSIFIED** | UNPROVEN. Round-1 probe (`51632111516`) eliminated three of four hypotheses by measurement: the sheet **does** close (`viewQuestions` 0→1, `closeButtons` 1→0), `onDismiss` is **never** called (`dismissed=0`), and `paused` is already `false` after `waitForIdle()` (`releasedAfterMs=16`, an upper bound **after** idle — not a release latency). Only remaining variable: the wait mechanism (`waitUntil` vs `waitForIdle`+read). Timeout **not** raised | probe `52968d78`, run `51638198501` (three arms: waitForIdle+read / waitUntil-captured / exact sequence + `onFocusChange` counter) |

## Probe classes (not acceptance)

| ID | Test | Symptom | Class | Disposition |
|----|------|---------|-------|-------------|
| PRB-01..03 | `SelectionMechanismProbeTest` (3) | `showMenu calls=0` | HARNESS_DEFECT (probe measures a path 1.11.2 no longer uses) | excluded from acceptance branch |
| PRB-04..05 | `SelectionToolbarControlProbeTest` (2) | `showMenu calls=0` | HARNESS_DEFECT | excluded from acceptance branch |

## Reconciliation of test counts (E8)

`f158ef09` = 268 `@Test` / 43 files · `74caaf91` = 274 · `1be3b1c8` = 277 · `78f6c2d4` = 279 ·
`62c62e83` = 279 + 7 (new acceptance class) = 286 expected · `30199181` = 286 measured.
Acceptance branch `42ee8f87` = **274** `@Test` / 44 files, **0 probe classes** — verified by
`grep -rn "@Test"` and `grep -l ProbeTest`, not inferred from the code delta.
The figure **305** used in an earlier report is wrong and is retired.
