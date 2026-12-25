# BATCH_PLAN — G7 Android

Batches are grouped by root cause and file ownership. A/C/B analysis may run in parallel; commits
are serialised so no push cancels an in-flight CI run.

## Batch A — Credential security P0 (owner priority) — **PASS**
- **Scope**: `SecureContent.kt` (`NoCopyClipboard`), wiring in `SecretControl.kt`, `ModelsScreen.kt`,
  `ProjectDialogs.kt`; tests `CredentialClipboardProbeTest.kt`, `CredentialClipboardAcceptanceTest.kt`.
- **Expected**: a credential field never writes its value to the clipboard on Copy or Cut, on any
  path (keyboard, platform context menu, toolbar), whether the credential is hidden or shown; the
  previous clipboard is preserved; paste still works.
- **Evidence**: SEC-01 proven regression + fix on `51623052753`; SEC-02..SEC-07 all PASS on
  `51627068470` (head `62c62e83`), parsed from the full-results XML.
- **Rollback**: `78f6c2d4`.
- **Status**: **PASS** — production fix and acceptance both green.

## Batch B — HoldGesture semantics — **fix pushed, validation in flight**
- **Scope**: `HoldGestureTest.kt` only. No production change (product behaviour proven correct).
- **Root cause (PROVEN, batch A-style device evidence)**: `technicalDisplay` wraps tool-row summaries
  in bidi isolates (`\u2066…\u2069`, `TechnicalText.kt:16`, applied at `ChatNodeItem.kt:630`).
  `HoldSummaryTextProbeTest#theCommandSummaryIsWrappedInBidiIsolates` passes on `51623052753`
  (substring>0) while the exact-match query finds 0 nodes in the same tree — the harness query was
  wrong, the rendering is intentional.
- **Fix (`5ab462c2`)**: `holdOn` matches on substring and still requires **exactly one** row, then
  long-presses it. The clipboard assertion the test exists for is untouched.
- **Forbidden (kept)**: no `@Ignore`, no `assumeTrue`, no weakened assertion.
- **Validation**: targeted run on `5ab462c2` → `30199181` (probe import fix).

## Batch C — Question UI layout/focus
- **QST-01 — HARNESS_DEFECT, PROVEN, fixed (`5ab462c2`)**: the failing line (`:116`) was a
  *precondition*, and the file's own `bodyHeight()` docstring says a field below the fold of a
  working scroll reports `Rect.Zero` exactly as a starved one does. `Submit` passed at `:115` in the
  same run, so the card was laid out. Fix: `reachableFieldBounds()` scrolls the field into view first;
  the starvation assertions (`:124`, `:131`) are unchanged.
- **QWF-01 — UNCLASSIFIED, probe only (`5ab462c2`)**: the 1000 ms budget is untouched. A three-way
  ambiguity (sheet never closed / card never disposed / release slower than 1000 ms) cannot be
  resolved by raising the timeout. `QuestionWindowFocusProbeTest` records, at each step, the counts of
  sheet, close affordance, fields, `paused`, `onDismiss` calls, plus post-click release latency.
- **Scope**: `QuestionCardStarvationTest.kt`, `QuestionWindowFocusTest.kt`, plus the composables they
  exercise; probe lives in `QuestionWindowFocusProbeTest.kt` and is excluded from acceptance.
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
1. One commit per batch; each commit carries its own evidence references.
2. Preflight (E6) before every push: `git diff --check`, import/API review, YAML parse, test
   discovery, duplicate-test scan. Compile-unknown changes are marked UNVERIFIED, not PASS.
3. A failed compile is a WORKFLOW/compile failure, not a test failure — it must not be counted as a
   regression of the code under test.
4. Probe classes never enter the acceptance branch; they only report measurements.
