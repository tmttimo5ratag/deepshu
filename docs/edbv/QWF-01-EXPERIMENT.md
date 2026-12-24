# QWF-01 — experiment evidence, mechanism, and the patch it justifies

Failure: `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow`,
`ComposeTimeoutException: Condition still not satisfied after 1000 ms` on
`waitUntil { !paused }`. It is the only acceptance failure left (run `51638608488`, head
`42ee8f87`: 274 tests, 1 failure).

## 1. What the test asserts, and why the assertion stays

The test opens the questions sheet over an unfocused parent window, focuses a dialog field, and
requires the pause flag to be `true` while the field holds focus, then `false` after the sheet is
closed. Both are product behaviour: a focused dialog field must pause the timer, and closing the
sheet must release it. The patch below changes **how the test waits**, not what it asserts, not the
1000 ms budget, and not the production code.

## 2. The asymmetry that started the investigation

In the failing run, `waitUntil { paused }` (line 83) passed and `waitUntil { !paused }` (line 84)
failed. The same primitive worked one line earlier. So the question was never "is the pause ever
set" but "why can this primitive not see the release".

## 3. Three-arm measurement (run `51638198501`, head `52968d78`)

`QuestionWindowFocusProbeTest` (diagnostic, probe branch only) ran the same gesture sequence with
three different observation strategies:

| Arm | Strategy | Measured |
|---|---|---|
| ARM1 | `waitForIdle()` then read | `paused=false`, `reports=8` |
| ARM2 | `waitUntil` (the acceptance primitive) | `threw=true afterMs=1075`, `pausedAfter=true`, then `paused=false` immediately after the throw |
| ARM3 | count reports over 500 ms | `reportsDuring500ms=0` |

Read together:

- The release **does** happen (ARM1), so this is not a product defect: the pause is released when
  the sheet closes.
- Compose **does** reach idle (ARM3: zero further reports in 500 ms), so this is not a runaway
  focus stream and not a stream that never settles.
- The acceptance primitive **cannot observe** the release for the whole 1000 ms budget (ARM2),
  and the transition becomes visible the moment something calls `waitForIdle` (ARM2's
  `paused=false` after the throw; ARM1's `reports=8`).

ARM2's `afterMs=1075` also confirms the timeout was honoured, not extended.

## 4. The mechanism, from the framework bytecode

Extracted from the resolved dependency (`androidx.compose.ui:ui-test-android:1.11.2`,
`ui-test.aar` → `classes.jar`), `javap -p -c`:

- `AndroidComposeUiTestEnvironment$AndroidComposeUiTestImpl.waitUntil(...)` polls with
  `MainTestClock.advanceTimeByFrame()` + `Thread.sleep(10)`. It never calls
  `waitForNextChoreographerFrame()`.
- `AndroidComposeUiTestEnvironment.waitForIdle(...)` calls `waitForComposeRoots`, then
  `idlingStrategy.runUntilIdle()`, then `waitForNextChoreographerFrame()` (`postOnAnimation`).

Closing the questions sheet tears down a `Dialog` window. That teardown is delivered on a real
Choreographer frame. `waitUntil` only advances the *virtual* test clock, so its poll read `paused`
as `true` for the entire budget; `waitForIdle` waits for the real frame, which is exactly why ARM1
and ARM3 saw the release.

This also explains the asymmetry in §2: the pause *set* at line 83 is a plain recomposition driven
by the test clock, so `waitUntil` sees it; the *release* at line 84 depends on the dialog window
teardown, which needs a real frame.

## 5. Classification

**`HARNESS_DEFECT`** — the test's wait primitive could not observe a transition that the product
performs. Evidence: ARM1 (release happens), ARM3 (Compose idles), bytecode (the primitive never
waits for a real frame), and the same primitive passing at line 83 where no dialog teardown is
involved. No production change was made: no product defect is claimed.

## 6. The patch

`app/src/androidTest/java/com/labteto/dshmobile/ui/components/QuestionWindowFocusTest.kt`:

```kotlin
compose.onNodeWithContentDescription(context.getString(R.string.common_close)).performClick()
compose.waitUntil(timeoutMillis = 1_000) {
    compose.waitForIdle()
    !paused
}
```

- Assertion unchanged: `!paused` is still the condition.
- Timeout unchanged: `1_000` ms, the value the test already had.
- No sleep, no forced `paused=false`, no removed assertion, no skipped test.
- `waitForIdle()` inside the poll makes the read observe the real frame the teardown needs.
- Production code untouched.

## 7. Negative control

A wait that observes the release is only worth something if it still fails when the release never
happens. `QuestionWindowFocusNegativeControlTest` (probe branch only, never ported to acceptance)
runs the same sequence twice:

- **negative arm** — same gestures, no close click: the release must not be observed and the wait
  must time out inside its 1000 ms budget, with `paused` still `true`.
- **positive arm** — with the close click: the same wait must complete and `paused` must be `false`.

If the negative arm ever passes, the acceptance assertion is vacuous and the fix has to be
re-derived.

## 8. Repeat gate

The acceptance driver now runs `QuestionWindowFocusTest` five times in separate instrumentation
processes (each iteration reinstalls the APK and starts a fresh runner), and the workflow's verify
step fails the job if fewer than five iterations ran, if any rc is non-zero, or if any of them
contains a failure. The repeat is part of the acceptance evidence, not a probe.
