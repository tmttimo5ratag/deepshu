# DECISION_LOG — G7 Android

Append-only. Newest last. Each entry: decision, evidence, alternatives rejected.

## D-001 — Guard `LocalClipboard`, not just the toolbar
Evidence: run `51618975281` — a field guarded only by `NoCopyTextToolbar` put
`SYNTHETIC-DUMMY-CREDENTIAL-0001` on the clipboard via Ctrl+A/Ctrl+C. `javap` showed
`Clipboard.setClipEntry` is the only write chokepoint, called from `TextFieldSelectionState`,
`TextFieldSelectionManager$copy$1`/`$cut$1`, `SelectionContainerKt$SelectionContainer$3$1$1`.
Rejected: removing copy from the toolbar menu only (the keyboard path bypasses it); disabling text
selection globally (forbidden and wrong); downgrading Compose (no need — API is stable, 0
`ExperimentalComposeUiApi` annotations).

## D-002 — One central protection mechanism
`NoCopyClipboard` wraps `setClipEntry` (refused) and forwards `getClipEntry` (paste still works).
Rejected: per-field bespoke guards (three call sites would drift).

## D-003 — Synthetic credential without the `sk-` prefix
`SYNTHETIC-DUMMY-CREDENTIAL-0001`. Rejected: `sk-SYN...0001`, which resembles a live provider key
and could trip secret scanning or be mistaken for a real credential in artifacts.

## D-004 — Measure Cut, not just Copy
Evidence: `javap -c` proved `cut()` mutates the text before writing the clipboard. A blocked
`setClipEntry` could therefore delete the credential without copying it. Added
`guardedCtrlXNeitherLeaksNorEatsTheCredential`, asserting both "no leak" and "field still holds the
value".
Rejected: assuming Copy coverage implies Cut coverage.

## D-005 — Positive control stays in the acceptance suite
`plainFieldStillLeaksThroughKeyboardCopy` proves the measurement can detect a leak. Without it a
"protected" result is unfalsifiable. Rejected: deleting the control once the fix landed.

## D-006 — TestTag instead of text matching for credential fields
With `PasswordVisualTransformation` the value is dots, so `onNodeWithText(secret)` cannot find the
node. Fields are tagged `credential-field` / `plain-field`.
Rejected: asserting on the masked text (cannot distinguish the real value).

## D-007 — EDBV adopted as the engineering method
Owner directive. Stored as skill `edbv-evidence-driven-validation` (loaded by the runtime) plus
committed docs under `docs/edbv/`. No runtime guard, no admission controller added.
Rejected: leaving the policy only in Telegram history (unrecoverable in a new session).

## D-008 — Do not push while a run is in flight
`concurrency.cancel-in-progress: false` protects the current job, but a push still risks racing a
full-suite. Wait for run `51627068470` before the next commit.
Rejected: committing the docs immediately (they can ride the next batch commit).
