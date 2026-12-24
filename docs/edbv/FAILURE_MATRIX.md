# FAILURE_MATRIX — G7 Android instrumentation

Evidence base: run `51623052753` (head `78f6c2d4`, 279 tests, 8 failures) and
run `51618975281` (head `1be3b1c8`, 277 tests, 9 failures).
Columns are evidence, not narration. `Root cause` stays UNPROVEN until an experiment proves it.

## Security batch (A)

| ID | Test | Symptom | Expected | Actual | Class | Root cause | Severity | Fix | Validation |
|----|------|---------|----------|--------|-------|-----------|----------|-----|------------|
| SEC-01 | `CredentialClipboardProbeTest#keyFieldMustNotLeakThroughTheKeyboardCopyControl` | `SYNTHETIC-DUMMY-CREDENTIAL-0001` reached the system clipboard via Ctrl+A/Ctrl+C on a field guarded only by `NoCopyTextToolbar` | credential never reaches clipboard | clipboard held the credential | **PRODUCT_SECURITY_REGRESSION** | `NoCopyTextToolbar` only strips menu callbacks; Compose writes the clipboard through `Clipboard.setClipEntry`, a different path | P0 | `NoCopyClipboard` wraps `LocalClipboard`, `setClipEntry` refused, `getClipEntry` forwarded | PASS on `51623052753` (5/5 probe security tests green) |

## Security acceptance addendum (batch A2, commit `62c62e83`) — validation pending

| ID | Test | Measures | Status |
|----|------|----------|--------|
| SEC-02 | `plainFieldStillLeaksThroughKeyboardCopy` | positive control: unguarded field must leak | PENDING run `51627068470` |
| SEC-03 | `guardedHiddenFieldBlocksCtrlC` | hidden credential, Ctrl+C | PENDING |
| SEC-04 | `guardedVisibleFieldBlocksCtrlC` | revealed credential, Ctrl+C | PENDING |
| SEC-05 | `guardedCtrlXNeitherLeaksNorEatsTheCredential` | Ctrl+X: no leak AND field not emptied | PENDING |
| SEC-06 | `aBlockedCopyOrCutLeavesThePreviousClipboardIntact` | previous clipboard survives both chords | PENDING |
| SEC-07 | `guardedFieldStillPastesThroughTheKeyboard` | paste (read) still works via keyboard | PENDING |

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
| HOLD-01 | `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` | `Expected exactly '1' node but could not find any node that satisfies: (Text + InputText + EditableText contains 'List the sources' (ignoreCase: false))` | UNCLASSIFIED | UNPROVEN — hypothesis: `technicalDisplay` (`\u2066…\u2069`, `ToolGroups.kt:244`, `ChatNodeItem.kt:630`) alters the rendered text so the matcher cannot find it | needs experiment |

## Question UI batch (C)

| ID | Test | Symptom | Class | Root cause | Status |
|----|------|---------|-------|-----------|--------|
| QST-01 | `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls` | answer control bounds `Rect.fromLTRB(0.0, 0.0, 0.0, 0.0)` — not laid out | UNCLASSIFIED | UNPROVEN | needs experiment |
| QWF-01 | `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow` | `ComposeTimeoutException: Condition still not satisfied after 1000 ms` | UNCLASSIFIED | UNPROVEN — raising the timeout is forbidden without proven root cause | needs experiment |

## Probe classes (not acceptance)

| ID | Test | Symptom | Class | Disposition |
|----|------|---------|-------|-------------|
| PRB-01..03 | `SelectionMechanismProbeTest` (3) | `showMenu calls=0` | HARNESS_DEFECT (probe measures a path 1.11.2 no longer uses) | excluded from acceptance branch |
| PRB-04..05 | `SelectionToolbarControlProbeTest` (2) | `showMenu calls=0` | HARNESS_DEFECT | excluded from acceptance branch |

## Reconciliation of test counts (E8)

`f158ef09` = 268 `@Test` / 43 files · `74caaf91` = 274 · `1be3b1c8` = 277 · `78f6c2d4` = 279 ·
`62c62e83` = 279 + 7 (new acceptance class) = 286 expected.
The figure **305** used in an earlier report is wrong and is retired.
