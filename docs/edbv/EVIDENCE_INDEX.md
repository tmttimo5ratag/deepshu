# EVIDENCE_INDEX — G7 Android

Every row is a real artifact with a path or URL. Nothing here is inferred.

## CI runs

| Run ID | Head SHA | Conclusion | Tests | Failures | Artifact |
|--------|----------|-----------|-------|----------|----------|
| `51627068470` | `62c62e83` | in_progress at last check | — | — | pending |
| `51623052753` | `78f6c2d4` | completed failure | priority 11 / full 279 | 5 / 8 | `g7-r26b/` locally, `r26.log` |
| `51618975281` | `1be3b1c8` | completed failure | priority — / full 277 | 9 | `g7-r25/` locally, `r25.log` |
| `51616539326` | `fd68dc5f` | completed failure | compile failure (`withKeyDown`/`pressKey` unresolved) | — | — |
| `51614031880` | `74caaf91` | cancelled mid full suite | 274 | — | full-exit.txt absent (cancelled) |

Local evidence root: `~/.hermes/profiles/infra-ai/cache/scratch/`
- `r25.log`, `r26.log` — full job logs
- `g7-r25/`, `g7-r26b/` — downloaded artifacts (`priority-exit.txt`, `full-exit.txt`,
  `run-metadata.txt`, instrumentation XML, logcat)
- `ui-1.11.2/classes.jar`, `fnd-1.11.2/{classes.jar,x/}` — resolved Compose 1.11.2 bytecode used for
  API verification via `javap`

## Raw measurements taken this session

| Fact | How measured |
|------|--------------|
| `TextFieldSelectionState.cut()` = `cutWithResult()` then `setClipEntry()` | `javap -c -p` on `fnd-1.11.2/x` |
| `PRIORITY_CLASSES` = 5 classes, no stray spaces | Python `yaml.safe_load` + split on the workflow file |
| Only production system-clipboard write outside `LocalClipboard` is `AccountText.kt:68-78` | `grep -rn "setPrimaryClip\|ClipboardManager"` over `app/src/main`, `app/src/github` |
| Guarded subtrees at `SecretControl.kt:134-141`, `ModelsScreen.kt:395-402`, `ProjectDialogs.kt:263-270` | `grep -rn "NoCopyTextToolbar\|NoCopyClipboard"` |
| Host memory 19349 MB total / 9047 MB available | `free -m` |

## Dependency versions resolved (FACT)
`foundation`/`ui-android` 1.11.2 · CMP foundation 1.11.1 · material3 1.4.0 · BOM 2026.05.01 ·
Kotlin 2.3.21. AAR hash for `ui-android` 1.11.2: `b93fcd343586749358cd4ffea3fc334bfd40b37e`.

## Pending evidence (must be filled by run `51627068470`)
- `priority-exit.txt`, `full-exit.txt`, instrumentation XML, logcat for head `62c62e83`.
- Per-test verdicts for SEC-02..SEC-07.
