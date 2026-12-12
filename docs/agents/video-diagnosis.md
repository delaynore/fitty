# Diagnose a Fitty screen recording

## Capture

Use the phone's recorder or the emulator's recording controls. Use test data and hide private notifications. Save local clips under the ignored `captures/` directory. Keep recordings and extracted frames out of Git and public issues.

Start one screen before the symptom. Show taps if useful. Keep recording until the UI settles. Note the build, Android version, device, starting state and any actions the clip cannot show, such as a hardware Back press. Keep the original playback speed.

## Inspect

1. Locate the transition in the original clip. Check frames before, during and after it, including the final frame. Sparse previews can miss the settled screen. If you cannot inspect the clip, say so and request the relevant interval or frames.
2. Compare the observed sequence with the affected [feature specs](../android-redesign.md). Include Navigation for Back, sheets or tab changes. Distinguish a spec violation, expected behavior, a UX concern and insufficient evidence.
3. Give a timestamp range, visible result, expected result with a spec link, and user impact for each finding. Keep reported actions separate from visible evidence. Do not infer input delivery, database writes, vibration or a root cause from pixels. Report audio only if you inspected it.
4. Give the shortest repeatable check and the observation that would confirm or refute the issue. For a fix, continue with [diagnosing-bugs](../../.agents/skills/diagnosing-bugs/SKILL.md#phase-1-build-a-feedback-loop). For performance claims, measure frame timing separately.

## Example

> **00:04–00:06 · Expected behavior.** The filter sheet disappears and the Exercise catalog remains visible. The tester reports pressing Back once with the keyboard hidden. [Navigation](../redesign/navigation.md) gives the sheet priority. Repeat with the keyboard open to check that the first Back hides only the keyboard.
