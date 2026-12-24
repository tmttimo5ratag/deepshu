# SECURITY_AUDIT — G7 credential clipboard regression

Scope: the Compose 1.11.2 clipboard path for credential fields in DSHU Android.
Method: EDBV v1.0. Synthetic credentials only; no real token in any test, log or artifact.

## 1. The regression

Compose 1.11.2 routes keyboard copy/cut through `LocalClipboard` (the suspend `Clipboard`
interface). A plain `OutlinedTextField` holding a credential therefore hands the secret to
`Clipboard.setClipEntry`, and the text lands in the Android clipboard — readable by any app with
clipboard access, and by the keyboard's clipboard history.

Three surfaces were affected:

| Surface | File | Field |
|---|---|---|
| Harness settings secret field | `app/src/main/java/com/labteto/dshmobile/ui/screens/harnesssettings/SecretControl.kt` | `OutlinedTextField` bound to `draft` |
| Model API key field | `app/src/main/java/com/labteto/dshmobile/ui/screens/models/ModelsScreen.kt` | API key `OutlinedTextField` |
| Shared credential renderer | `sharedUi/.../SecureContent.kt` | `SecureContent()` |

## 2. The fix (one chokepoint, no per-field logic)

`SecureContent.kt` gains two delegating wrappers and a provider:

- `NoCopyTextToolbar(delegate: TextToolbar)` — the long-press toolbar is rebuilt without
  `copy`/`cut`; `paste` and `selectAll` stay.
- `NoCopyClipboard(delegate: Clipboard)` — `setClipEntry` is refused; `getClipEntry` delegates, so
  paste still works. `setClipEntry(null)` (clear) is also refused, so a blocked copy cannot wipe a
  clipboard the user was already holding.
- `NoCopyClipboardProvider { content }` — convenience `CompositionLocalProvider` for both locals.

Production wiring (verified by grep, not by assumption):

- `SecretControl.kt:134-141` — `LocalTextToolbar provides safeToolbar`, `LocalClipboard provides safeClipboard`
  around the credential `OutlinedTextField`.
- `ModelsScreen.kt:398-401` — `LocalClipboard provides safeClipboard`.

Both wrappers are `remember`ed on the delegate so recomposition does not rebuild them.

## 3. Acceptance tests — `CredentialClipboardAcceptanceTest` (6 tests)

| Test | What it proves |
|---|---|
| `plainFieldStillLeaksThroughKeyboardCopy` | the harness is real: an unguarded field **does** leak, so the block is not vacuous |
| `guardedHiddenFieldBlocksCtrlC` | guarded password field: Ctrl+C leaves the clipboard unchanged |
| `guardedVisibleFieldBlocksCtrlC` | guarded visible credential field: same |
| `guardedCtrlXNeitherLeaksNorEatsTheCredential` | Ctrl+X does not leak **and** does not delete the text |
| `aBlockedCopyOrCutLeavesThePreviousClipboardIntact` | a refused copy does not clear a pre-existing clipboard value |
| `guardedFieldStillPastesThroughTheKeyboard` | paste is not broken by the guard |

Result: **6/6 PASS** in `51627068470` (first green security run), `51644287887` and `51649204447`
(acceptance, `cdbbb63a`). The class is in the priority manifest and is re-run on every acceptance
run.

## 4. Why the first test matters

`plainFieldStillLeaksThroughKeyboardCopy` is the negative control for the security fix. Without it,
a broken clipboard harness (no keyboard event delivered at all) would make every "blocked" test
pass for the wrong reason. It asserts the leak on an unguarded field, so the suite fails if the
harness stops exercising the real path.

## 5. Residual risk and out-of-scope

- **Not covered:** the system clipboard history of the IME, and any app-level "copy" button outside
  `LocalClipboard`. One such path exists and is deliberate: `AccountText.kt:46-77`
  (`copySensitive`) writes a one-time sign-in link to the clipboard with
  `EXTRA_IS_SENSITIVE` set, so Android 13+ keeps it out of the clipboard preview and keyboard
  suggestions. It is user-initiated, marked sensitive, and not a credential field; it is listed
  here so an auditor does not read the `ClipData` hit as an oversight.
- **Not covered:** screenshot/screen-recording of a visible credential field — that is the
  `SheetScreenshotTest`/FLAG_SECURE track, a different gate.
- **Not covered:** a user pasting a credential into another app — out of DSHU's control.
- **No production change** beyond the two wrappers and the two wiring points; no new dependency, no
  new permission.

## 6. Evidence map

- `acceptance/.../full-results/**/TEST-*.xml` — `CredentialClipboardAcceptanceTest` 6 tests, 0 failures
- `acceptance/_evidence/logcat.txt` — the instrumentation run log
- `PATCH.diff` — `SecureContent.kt` hunk + the two wiring hunks + the acceptance test file
- `docs/ROOT_CAUSE_MATRIX.md` — SEC-01…07 row
