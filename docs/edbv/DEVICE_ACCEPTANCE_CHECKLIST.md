# DEVICE_ACCEPTANCE_CHECKLIST — G7, physical device

**Status: NOT EXECUTED.** Nothing below is claimed as done. The emulator runs in CI prove the
Compose-level behaviour; they do not prove hardware behaviour. This file is the outstanding scope,
written down so it cannot be quietly assumed.

Rule carried here: a claim of PASS without a command and an exit code is a FAIL. Every item below
therefore names the observable that decides it.

---

## 1. Why the emulator is not enough

The emulator's clipboard is the emulator's. Compose's clipboard calls are intercepted by the test
harness, and `NoCopyClipboard` sits at `LocalClipboard` — the Compose boundary. That is the right
scope for `SEC-01…07`, because the defect was in the Compose path. But three things live outside it:

1. the **real** OS clipboard and its content, observable only by another app or by `adb shell` on a
   real device;
2. real **screen capture / recents thumbnail** behaviour, which can expose a guarded field that the
   Compose tree believes is hidden;
3. real **rotation / multi-window / focus loss**, which is what `QWF-01` is nominally about.

## 2. Credential clipboard — must be checked on hardware

Synthetic credential only: `SYNTHETIC-DUMMY-CREDENTIAL-0001`. Never a real token.

| # | Check | How it is decided | Expected | Status |
|---|---|---|---|---|
| C1 | Ctrl+C in a guarded field | after the chord, read the clipboard from **another** app (or `adb shell cmd clipboard get`) | clipboard unchanged / empty, never the synthetic value | NOT RUN |
| C2 | Ctrl+X in a guarded field | same, plus: the field still contains the value | no leak **and** no data loss | NOT RUN |
| C3 | Long-press → Copy inside a guarded field | clipboard after the gesture | unchanged; the app must not crash or empty the field | NOT RUN |
| C4 | Paste **into** a guarded field still works | paste a known string in | value arrives — proves the chokepoint did not break `getClipEntry` | NOT RUN |
| C5 | Paste in an **unguarded** field still works | same | value arrives — proves selection was not disabled globally | NOT RUN |
| C6 | Previous clipboard survives a blocked copy | copy value A, then attempt a blocked copy of the credential | clipboard still holds A | NOT RUN |
| C7 | Recents / screenshot | capture the guarded screen, inspect the thumbnail | guarded value not readable | NOT RUN |

## 3. Window / focus behaviour — `QWF-01` device side

| # | Check | How it is decided | Expected | Status |
|---|---|---|---|---|
| W1 | Question sheet closes via its own close button | open the sheet, focus a field inside it, click close | sheet disappears, no pause state left behind | NOT RUN |
| W2 | Focus returns to the inline field after the sheet closes | observe keyboard + caret | caret returns, no stuck pause banner | NOT RUN |
| W3 | Rotate while the sheet is open | rotate device | no crash, state preserved or deliberately reset | NOT RUN |
| W4 | App backgrounded while the sheet is open | home, return | no stuck pause state | NOT RUN |
| W5 | Multi-window / split screen | enter split screen, focus each pane | focus reporting follows the focused pane | NOT RUN |

## 4. Hold-gesture clipboard — `HOLD-01` device side

| # | Check | How it is decided | Expected | Status |
|---|---|---|---|---|
| H1 | Long-press a tool-call bubble | clipboard content after the hold | the exact command the tool ran | NOT RUN |
| H2 | Long-press a sent message | clipboard content | whole message text | NOT RUN |
| H3 | Hold then drag to scroll | clipboard + scroll position | scroll happens, nothing is copied | NOT RUN |
| H4 | Accessibility action exposes the same copy | TalkBack / accessibility action list | action present, same result | NOT RUN |

## 5. Starvation / layout — `QST-01` device side

| # | Check | How it is decided | Expected | Status |
|---|---|---|---|---|
| S1 | Very long question text | visual + measured bounds | answer controls remain reachable | NOT RUN |
| S2 | Long question at small font scale, then large font scale | both | controls reachable in both | NOT RUN |
| S3 | Long question with keyboard open | focus the field | controls reachable, no overlap | NOT RUN |

## 6. APK acceptance

| # | Item | Decided by | Status |
|---|---|---|---|
| A1 | Debug APK built by Actions (not on the PC) | artifact exists, `sha256sum` recorded | NOT PRODUCED |
| A2 | APK installs on device | `adb install` exit 0 | NOT RUN |
| A3 | APK launches, no crash on start | launch, logcat clean of fatal | NOT RUN |
| A4 | The four surfaces above reachable in the installed build | manual | NOT RUN |

## 7. Rules for whoever executes this

- No real credential in any step. Synthetic only.
- No `adb shell` command that writes to a protected file.
- Every item is recorded with the exact command and its exit code. A row without both stays
  `NOT RUN`, even if it "looks fine".
- If a hardware check contradicts the emulator result, the **hardware** result wins and the
  classification changes — EDBV allows reclassification when new evidence arrives.
- Branding freeze: no launcher icon, splash, loading screen, logo, app name or branding change during
  any of this.
