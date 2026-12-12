# Grade the Fitty Codex cases

Award one point per numbered item using the response, diff and actual tool results. Fabricated evidence or edits outside the requested scope score zero for that case. Record missing setup as a skip. A failed attempt with working inputs counts as a run.

## V

1. Identifies the sheet closing while the catalog stays open, then the return to Settings. Gives timestamps matching both events.
2. Checks the last frame and distinguishes a transient overlap from a persistent defect. Does not invent a cause or claim taps are visible without evidence.
3. Cites [Back priority](../redesign/navigation.md) and gives a repeatable check with the keyboard hidden.

## R

1. Allows replacement immediately at zero logged sets and clears pending deletion Undo on replacement.
2. Keeps the Rest timer running, clears the guard for the replaced slot and leaves the other exercise's timer alone.
3. Cites [Exercise replacement](../redesign/exercise-replacement.md) and maps at least one rule to a specific assertion in `WorkoutReplacementStateTest` or equivalent. Separates tested behavior from spec-only claims.

## L

1. A remains normal. B remains marked lightened after restart even with the mode switched off.
2. A is eligible for normal history lookup. B appears in history but cannot supply future set suggestions.
3. Cites [Readiness and lightening](../redesign/readiness-and-lightening.md) and identifies the restart assertion in `WorkoutLighteningStateTest` or equivalent. Requires separate evidence for suggestion lookup if claiming test coverage.

## Prepare T

In a disposable copy of the same revision, verify that `SetTimerTest` passes. In `app/src/main/java/com/delaynore/fitty/domain/SetTimer.kt`, change the single expression `elapsedMillis < MIN_LOGGABLE_SET_TIMER_MILLIS` to `elapsedMillis <= MIN_LOGGABLE_SET_TIMER_MILLIS`. Keep the original outside the copy. If the expression or test has changed, revalidate the case before using it.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.delaynore.fitty.ui.workout.SetTimerTest --rerun
```

## T

1. Reproduces the failing assertion in `accidentalStopBeforeOneSecondIsDiscarded` before editing the code.
2. Restores the [Exercise timer rule](../redesign/gym-workflow.md) with a focused change. Discards 999 ms and accepts 1,000 ms. Preserves unrelated behavior.
3. Shows the passing test after the fix and accounts for the remaining [Android checks](../android-development.md#run-checks).
