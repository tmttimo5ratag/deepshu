# DSHU Diagnostics Android — PC Validation Report

Date: 2026-12-20 (WIB)

## Candidate and integration

- Android candidate fetched at `c6df37edd81744168a8e8cd8232ebe3964e132a7` on `fork/dev` in `/home/timo/dshu-diagnostics-android`.
- Preserved operator worktree and integrated the uncommitted LazyColumn work: stable streaming item keys, extracted `SubagentTranscriptList`, EventFold key simulation, and instrumentation coverage for 100/500/1000 transcript rows.
- The isolated diagnostics sheet is exposed for the lead and selected subagent. The sheet polls only while composed; unsupported/older RPC is rendered as unavailable. Closing the sheet does not call a worker interruption API.
- Stabilized an existing `RuntimeEngineTest` race: it now waits for the installed state and for a guest command slot, rather than sampling the brief interval while the install layer lock is still held.

## Test and build results

| Check | Result |
|---|---|
| `:sharedUi:testDebugUnitTest --tests '*SubagentCardTest'` | 6 passed; includes EventFold/key simulation at 100, 500 and 1000 rows |
| `:core:jvmTest` | 1,392 passed, 3 skipped (cached Gradle result for this source state) |
| `:app:testGithubDebugUnitTest` | 1,237 passed, 4 skipped after the test-race fix |
| `:app:compileGithubDebugAndroidTestKotlin` | Pass; 1000-row LazyColumn instrumentation test compiles |
| `:app:assembleGithubDebug` | Pass |
| Device/emulator interaction and jank | Not run; no `adb` executable or emulator/device available |

The first Gradle invocation had temporary-file I/O failures because the test JVM still used its default `/tmp` despite `TMPDIR`; explicitly setting Java `java.io.tmpdir` to the private `/home` directory removed those failures. The one remaining runtime-engine assertion passed in isolation; a race in the test wait was corrected, then the complete 1,237-test app suite passed.

## APK

- Path: `app/build/outputs/apk/github/debug/app-github-debug.apk`
- SHA-256: `5fd2558ed2eb6efd596fdd16b8246796c9249fa6aabe952c5d712c0515ddcb1f`
- Package: `com.deepshu.mobile.debug`
- Version: `0.25.0` / code `2500`
- APK signature: v2 verified; certificate SHA-256 `13021c8ccaf6a87dc7f95eb9e0b7f38e5e3ffd32fd741e019a8619692fb791dd`, matching the previously verified APK certificate.

The APK was not installed. The LazyColumn instrumentation test was compiled but could not be executed on a device. Compose gesture timing, minimize/double-tap, worker switching during stream, 1000-event jank, diagnostics RPC compatibility, and F01–F07 interactive flows remain unverified at runtime.

Android packaging is ready as an artifact, but overall diagnostics deployment readiness remains **BLOCKED** by backend regression and runtime acceptance gaps documented in the backend PC report.
