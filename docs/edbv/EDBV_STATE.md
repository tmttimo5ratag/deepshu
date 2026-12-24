# EDBV_STATE — G7 Checkpoint

Updated: 2026-12-24 (session `20261224_014840_e93215fb`)

## Repository
- Path: `/home/timo/Project AI/dshu-ci-lint`
- Remote: `github.com:tmttimo5ratag/deepshu.git`
- Active branch: `ci/g7-probe-selection`
- HEAD: `62c62e83` — "test(android): acceptance keamanan kredensial — Ctrl+C, Ctrl+X, clipboard utuh, paste"
- Working tree: clean before commit `62c62e83`
- Acceptance branch: `ci/android-regression-r5-2933061d` @ `f158ef09` — **has not received the G7.4 production patch yet**

## Active CI
- Run `51627068470` — head `62c62e83`, status **in_progress** (must not be cancelled; not re-pushed)

## Completed evidence
- Run `51623052753` (head `78f6c2d4`) — completed failure. Compile SUCCESS (`BUILD SUCCESSFUL in 2m 46s`),
  priority `Starting 11 tests` / 5 failures, full `Starting 279 tests` / `Finished 279 tests` /
  8 failures, `xml_files=2 tests=279 failures=8 skipped=0 classes=47`. Natural completion.
  Artifact: `priority-exit.txt` + `full-exit.txt` both present. Local: `r26.log`, `g7-r26b/`.
- Run `51618975281` (head `1be3b1c8`) — 277 tests, 9 failures. `SelectionDismissTest` 7/7 PASS.
  Local: `r25.log`, `g7-r25/`.

## Proven results (do not redo)
- **G7.3 PRODUCT_SECURITY_REGRESSION proven.** Positive control passed (an unguarded field leaks),
  and a field guarded only by the old `NoCopyTextToolbar` leaked through Ctrl+A/Ctrl+C.
- **G7.4 fix proven for the keyboard path** — `NoCopyClipboard` on `LocalClipboard`; all five
  `CredentialClipboardProbeTest` cases PASS on run `51623052753`.
- **G7.5 `SelectionDismissTest` 7/7 PASS** with `RecordingContextMenuProvider`, assertions unchanged
  → the old `RecordingToolbar` is a `HARNESS_DEFECT`.

## Open blockers
- `CredentialClipboardAcceptanceTest` (7 tests: Copy, Cut, clipboard preservation, visible/hidden,
  paste, positive control) is implemented and pushed as `62c62e83`; validation **pending** on run
  `51627068470`.
- 3 non-probe failures still unclassified: `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan`,
  `QuestionCardStarvationTest#aLongQuestionLeavesRoomForTheAnswerControls`,
  `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow`.
- 5 probe-class failures (`SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2)
  are experimental probes and must not enter the acceptance branch.
- Acceptance branch has no G7.4 patch.
- Deliverables not built: G7 report, evidence ZIP, APK via Actions, device acceptance checklist,
  SHA256SUMS, GitHub pre-release.

## Next action
1. Read run `51627068470` result → update matrix, classify each new failure.
2. Batch B (HoldGesture) and Batch C (Question UI) analysis in parallel while CI runs.
3. Port only production patch + acceptance tests to `ci/android-regression-r5-2933061d`.

## Rollback reference
- Probe branch back to `78f6c2d4` (drop `62c62e83`) if the acceptance suite proves broken.
- Acceptance branch stays at `f158ef09` until the port is validated.

## Host
- Mem total 19349 MB, available 9047 MB, swap 17866 MB used 5061 MB — no heavy build on PC
  (policy: GitHub-hosted runners only).
