# EVIDENCE_INDEX — G7 Android

Every row is a real artifact with a path or URL. Nothing here is inferred.

## CI runs

| Run ID | Head SHA | Conclusion | Tests | Failures | Artifact |
|--------|----------|-----------|-------|----------|----------|
| `51630649907` | `5ab462c2` | completed failure — **compile** | 0 | — | `g7-r28/`, `r28.log` |
| `51627068470` | `62c62e83` | completed failure | full 285 | 8 | `g7-r27/`, `r27.log` |
| `51623052753` | `78f6c2d4` | completed failure | priority 11 / full 279 | 5 / 8 | `g7-r26b/`, `r26.log` |
| `51618975281` | `1be3b1c8` | completed failure | full 277 | 9 | `g7-r25/`, `r25.log` |
| `51616539326` | `fd68dc5f` | completed failure | compile failure (`withKeyDown`/`pressKey` unresolved) | — | — |
| `51614031880` | `74caaf91` | cancelled mid full suite | 274 | — | full-exit.txt absent (cancelled) |

Local evidence root: `~/.hermes/profiles/infra-ai/cache/scratch/`
- `r25.log`, `r26.log`, `r27.log`, `r28.log` — full job logs
- `g7-r25/`, `g7-r26b/`, `g7-r27/`, `g7-r28/` — downloaded artifacts (`priority-exit.txt`,
  `full-exit.txt`, `run-metadata.txt`, instrumentation XML, logcat)
- `ui-1.11.2/classes.jar`, `fnd-1.11.2/{classes.jar,x/}` — resolved Compose 1.11.2 bytecode used for
  API verification via `javap`

## Batch A acceptance — run `51627068470` (head `62c62e83`)

`CredentialClipboardAcceptanceTest`: **6/6 PASS**, read from the `full-results` XML:

| Test | Verdict |
|------|---------|
| `plainFieldStillLeaksThroughKeyboardCopy` | PASS |
| `guardedHiddenFieldBlocksCtrlC` | PASS |
| `guardedVisibleFieldBlocksCtrlC` | PASS |
| `guardedCtrlXNeitherLeaksNorEatsTheCredential` | PASS |
| `aBlockedCopyOrCutLeavesThePreviousClipboardIntact` | PASS |
| `guardedFieldStillPastesThroughTheKeyboard` | PASS |

Full suite on that run: `285 tests / 8 failures`, the 8 being the pre-existing
`HoldGestureTest` (1), `QuestionCardStarvationTest` (1), `QuestionWindowFocusTest` (1) and the five
probe classes (`SelectionMechanismProbeTest` ×3, `SelectionToolbarControlProbeTest` ×2).

## Raw measurements taken this session

| Fact | How measured |
|------|--------------|
| `TextFieldSelectionState.cut()` = `cutWithResult()` then `setClipEntry()` | `javap -c -p` on `fnd-1.11.2/x` |
| `PRIORITY_CLASSES` = 4 classes, no stray spaces (batch B/C targeted run) | Python `yaml.safe_load` + split on the workflow file |
| Only production system-clipboard write outside `LocalClipboard` is `AccountText.kt:68-78` | `grep -rn "setPrimaryClip\|ClipboardManager"` over `app/src/main`, `app/src/github` |
| Guarded subtrees at `SecretControl.kt:134-141`, `ModelsScreen.kt:395-402`, `ProjectDialogs.kt:263-270` | `grep -rn "NoCopyTextToolbar\|NoCopyClipboard"` |
| `HoldSummaryTextProbeTest` sees the summary via substring but not exact match | instrumentation XML of `51623052753` |
| `QuestionCardStarvationTest#…Starvation` fails on a *precondition* line, action row passed in the same run | stack trace `QuestionCardStarvationTest.kt:116` vs `Submit` assertion at `:115` |
| Compile failure of `5ab462c2`: `QuestionWindowFocusProbeTest.kt:17:33 Unresolved reference 'onNode'` | `r28.log:1724` (identical on all 3 retry attempts) |
| Host memory 19349 MB total / 9047 MB available | `free -m` |

## Dependency versions resolved (FACT)
`foundation`/`ui-android` 1.11.2 · CMP foundation 1.11.1 · material3 1.4.0 · BOM 2026.05.01 ·
Kotlin 2.3.21. AAR hash for `ui-android` 1.11.2: `b93fcd343586749358cd4ffea3fc334bfd40b37e`.

## Pending evidence
- Targeted run on `30199181` (head fixes the probe import): per-test verdicts for HOLD-01, QST-01,
  QWF-01 and the QWF probe measurements.
- Then the acceptance branch run for batch D.
