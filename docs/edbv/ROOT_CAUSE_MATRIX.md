# ROOT_CAUSE_MATRIX — G7

One row per failure ID. A row is only `PROVEN` when a mechanism was located in source **and** a
measurement contradicted the alternatives. Symptom similarity is never accepted as a cause; the
`rejected hypotheses` column exists to make that auditable.

---

## SEC-01 … SEC-07 — clipboard credential leak (product)

| Field | Value |
|---|---|
| **Class** | `PRODUCT_SECURITY_REGRESSION` |
| **Status** | FIXED — proven by acceptance |
| **Symptom** | Ctrl+C / Ctrl+X inside a guarded field put the credential on the system clipboard; the leak was reachable through the platform keyboard, not only through a UI copy affordance |
| **Mechanism** | Compose 1.11.2 writes to the platform clipboard directly from `TextFieldSelectionManager$copy$1` / `$cut$1` and `SelectionContainerKt$SelectionContainer$3$1$1`, each calling `Clipboard.setClipEntry(ClipEntry, Continuation)`. `TextFieldSelectionState.cut()` = `cutWithResult()` then `setClipEntry()`. A guard that only removes a "Copy" menu item therefore cannot cover the keyboard path |
| **Fix** | `NoCopyClipboard` — one central chokepoint at `LocalClipboard`: `setClipEntry` dropped, `getClipEntry` forwarded so paste keeps working. Global text selection is **not** disabled; guarded subtrees only |
| **Guarded subtrees** | `SecretControl.kt:134-141`, `ModelsScreen.kt:395-402`, `ProjectDialogs.kt:263-270` |
| **Evidence** | Run `51627068470`, `full-results` XML: `CredentialClipboardAcceptanceTest` **6/6 PASS** — including `guardedCtrlXNeitherLeaksNorEatsTheCredential` and `aBlockedCopyOrCutLeavesThePreviousClipboardIntact` |
| **Rejected hypotheses** | (a) "removing the menu item is enough" — contradicted by `javap` callers, the keyboard path bypasses any menu; (b) "disable selection globally" — rejected by policy, would break `plainFieldStillLeaksThroughKeyboardCopy` which must stay PASS to prove selection still works |
| **Synthetic credential** | `SYNTHETIC-DUMMY-CREDENTIAL-0001`, no `sk-` prefix. No real credential ever placed in a test, log or artifact |

---

## HOLD-01 — `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan`

| Field | Value |
|---|---|
| **Class** | `HARNESS_DEFECT` |
| **Status** | PROVEN, fix PASS |
| **Symptom** | Assertion failed although the production behaviour was correct |
| **Mechanism** | The assertion matched a summary text by **exact** equality, but the summary node carries the text through a composite/substring form. The probe (`HoldSummaryTextProbeTest`) demonstrated the text is visible via substring and not via exact match in the same run (`51623052753`). The clipboard behaviour itself was never in doubt |
| **Fix** | `holdOn` substring match against **exactly one** node — no assertion weakened, no `@Ignore`, no `assumeTrue` |
| **Evidence** | Run `51632111516` priority manifest: `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` **PASS**; all 7 other `HoldGestureTest` cases PASS in the same manifest |
| **Preserved** | The clipboard-behaviour assertion is kept in full — the fix changes how the node is located, not what is claimed |

---

## QST-01 — `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls`

| Field | Value |
|---|---|
| **Class** | `HARNESS_DEFECT` |
| **Status** | PROVEN, fix PASS |
| **Symptom** | Failed on a *precondition*, while the action row it was meant to assert had already passed in the same run |
| **Mechanism** | Off-screen nodes cannot be measured; the test measured the answer control's bounds without first scrolling it into the viewport. Stack trace pointed at `QuestionCardStarvationTest.kt:116` (precondition) while the `Submit` assertion at `:115` had passed |
| **Fix** | `reachableFieldBounds()` scrolls first, then reads bounds. The assertion itself was **not** modified |
| **Evidence** | Run `51632111516` priority manifest: `aLongQuestionLeavesRoomForTheAnswerControls` **PASS** |
| **Rejected hypotheses** | "card layout starves the controls" — contradicted: the control's assertion passed before the fix failed the precondition, so the layout was already fine |

---

## QWF-01 — `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow`

| Field | Value |
|---|---|
| **Class** | `HARNESS_DEFECT` — proven |
| **Status** | FIXED — acceptance PASS (`51644287887`, 274/274; repeat 5/5 on `cdbbb63a`) |
| **Symptom** | `ComposeTimeoutException: Condition still not satisfied after 1000 ms` at `QuestionWindowFocusTest.kt:84`, `compose.waitUntil { !paused }` right after clicking `common_close` |
| **Mechanism** | `AndroidComposeUiTestImpl.waitUntil` polls with `MainTestClock.advanceTimeByFrame()` + `Thread.sleep(10)` and never calls `waitForNextChoreographerFrame()`. `waitForIdle` does: `waitForComposeRoots` → `runUntilIdle` → `waitForNextChoreographerFrame()` (`postOnAnimation`). Closing the sheet tears down a `Dialog` window, which is delivered on a real Choreographer frame — so the poll could not observe the release for the whole 1000 ms budget |
| **Evidence (bytecode)** | `ui-test-android:1.11.2` `classes.jar`, `javap -p -c` on `AndroidComposeUiTestEnvironment$AndroidComposeUiTestImpl.waitUntil` and `waitForIdle` |
| **Evidence (three arms, `51638198501`)** | ARM1 `waitForIdle()`+read → `paused=false reports=8`; ARM2 `waitUntil` → `threw=true afterMs=1075`, `pausedAfter=true`, then `paused=false`; ARM3 report counter over 500 ms → `reportsDuring500ms=0` (Compose does idle) |
| **Asymmetry explained** | `waitUntil { paused }` (line 83) passed: the pause *set* is a test-clock recomposition. `waitUntil { !paused }` (line 84) failed: the *release* needs the dialog teardown frame |
| **Fix** | `compose.waitUntil(timeoutMillis = 1_000) { compose.waitForIdle(); !paused }` — poll observes a real frame. Assertion, timeout (1000 ms) and production code unchanged; no sleep, no forced `paused=false` |
| **Negative control** | `QuestionWindowFocusNegativeControlTest` (probe branch only, run `51644246080`): negative arm (no close click) **times out** with `paused` still true; positive arm (with close click) **passes**. Both PASS → the wait can still fail when the release never happens |
| **Repeat gate** | Five isolated instrumentation processes of `QuestionWindowFocusTest` per acceptance run; all five `REPEAT_n_EXIT=0`, 2 tests each, 0 failures |
| **Rejected hypotheses** | (1) the click misses the close affordance — contradicted by node counts; (2) the card is never disposed — contradicted by `paused=false`; (3) release slower than 1000 ms — contradicted by ARM1/ARM3; (4) Compose never idles — contradicted by `reportsDuring500ms=0`; (5) product race on `onFocusChange` — no measurement supported it and release does occur |
| **Not done on purpose** | Timeout not raised; no `@Ignore`; no assertion removed; no production change |

---

## PRB-01 … PRB-05 — selection probes

| Field | Value |
|---|---|
| **Class** | `PROBE_ONLY` |
| **Status** | Not acceptance failures; never ported |
| **Classes** | `SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2 |
| **Why they appear in run counts** | They live on the diagnostic branch. They are excluded from the acceptance branch by construction — the acceptance tree has 274 `@Test` and zero probe classes |
| **Measured behaviour** | `showMenu calls=0` — a long press in a bare `SelectionContainer` / `BasicTextField` never reaches `LocalTextToolbar` under the test harness. That is a harness limitation, not a product claim about the real UI |
| **Rule applied** | Diagnostic probe failures are reported separately from acceptance failures, always |

---

## Summary

| Class | Count | IDs |
|---|---|---|
| `PRODUCT_SECURITY_REGRESSION` | 1 (7 tests) | SEC-01…07 — fixed, 6/6 acceptance PASS |
| `HARNESS_DEFECT` proven | 3 | HOLD-01, QST-01, QWF-01 — all fix PASS; QWF-01 on `51644287887` / `cdbbb63a` |
| `PROBE_ONLY` | 5 | PRB-01…05 |

Nothing in this matrix is `PRODUCT_DEFECT` or `TEST_FLAKINESS`: every failure was either a product
security regression that was fixed, or a harness defect with a located mechanism and a measurement
that contradicted the alternatives.
