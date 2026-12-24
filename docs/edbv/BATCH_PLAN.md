# BATCH_PLAN — G7 Android

Batches are grouped by root cause and file ownership. A/C/B analysis may run in parallel; commits
are serialised so no push cancels an in-flight CI run.

## Batch A — Credential security P0 (owner priority)
- **Scope**: `SecureContent.kt` (`NoCopyClipboard`), wiring in `SecretControl.kt`, `ModelsScreen.kt`,
  `ProjectDialogs.kt`; tests `CredentialClipboardProbeTest.kt`, `CredentialClipboardAcceptanceTest.kt`.
- **Expected**: a credential field never writes its value to the clipboard on Copy or Cut, on any
  path (keyboard, platform context menu, toolbar), whether the credential is hidden or shown; the
  previous clipboard is preserved; paste still works.
- **Evidence so far**: SEC-01 proven regression + fix for the keyboard path (`51623052753`).
- **Acceptance (batch A2)**: SEC-02..SEC-07 all green on run `51627068470`.
- **Rollback**: `78f6c2d4`.
- **Status**: PARTIAL — production fix proven, addendum acceptance pending.

## Batch B — HoldGesture semantics
- **Scope**: `HoldGestureTest.kt` only, plus any production file proven responsible.
- **Hypothesis (HOLD-01, UNPROVEN)**: `technicalDisplay` markers (`\u2066`/`\u2069`) make the
  `'List the sources'` text matcher fail.
- **Experiment plan**: positive/negative control on the matcher. Render the same node text with and
  without `technicalDisplay` in a minimal composable, and check what `onNodeWithText` sees via
  `printToString` / semantics dump. If the marker is the cause, the fix is either the matcher
  (harness) or the display wrapper (product) — decided by which is contract-correct, not by whichever
  makes CI green.
- **Forbidden**: changing the assertion to a weaker matcher without proving the intended contract.

## Batch C — Question UI layout/focus
- **Scope**: `QuestionCardStarvationTest.kt`, `QuestionWindowFocusTest.kt`, and the question card /
  dialog composables they exercise.
- **Experiment plan**: capture the semantics tree + layout bounds at failure time
  (`onRoot().printToString(maxDepth = Int.MAX_VALUE)`), plus `captureToImage` if available, to learn
  whether the control is unlaid-out (QST-01, zero rect) or merely un-focused (QWF-01, timeout).
- **Forbidden**: increasing the 1000 ms timeout before a proven root cause.

## Batch D — Final acceptance
- Integrate only validated production patches + acceptance tests into
  `ci/android-regression-r5-2933061d`; exclude all probe classes.
- Run priority + full suite to natural completion on that branch.
- Reconcile the actual test count against the final commit SHA.
- Produce G7 report, evidence ZIP with SHA256SUMS, APK via GitHub Actions, device acceptance
  checklist, GitHub pre-release for phone QA.
- **No merge, no production cutover.**

## Sequencing rules
1. Wait for run `51627068470` to reach a terminal state before pushing anything.
2. One commit per batch; each commit carries its own evidence references.
3. Preflight (E6) before every push: `git diff --check`, import/API review, YAML parse, test
   discovery, duplicate-test scan.
