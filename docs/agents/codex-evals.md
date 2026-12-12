# Evaluate Codex on Fitty

Run one case per fresh chat. Compare the same app revision, device, clip, permissions and reasoning settings. Change one variable at a time. Give Codex only the quoted task and its input. Keep this file and the [grading key](codex-grading.md) outside the evaluated checkout to avoid leaking answers. Use an isolated copy for the repair.

## V · Screen recording

Record Settings → Exercise catalog → Filters with the keyboard hidden. Press system Back twice, pausing between presses. Wait for Settings to settle. Follow [video diagnosis](video-diagnosis.md#capture) and check the final frame. Reuse the same local MP4 for both runs. If the clip is missing, mark V skipped.

> I pressed system Back twice. Did the screen get stuck with two headings? Check the recording against Fitty's spec. Give timestamps and a short reproduction check. Leave the project unchanged.

## R · Exercise replacement

> During a workout I delete the only logged set for an exercise. Can I replace that exercise immediately? What happens to Undo, an active Rest timer and an Exercise timer on another exercise? Trace the rules to the specs and relevant tests. Flag any gaps in the evidence. Leave files unchanged.

## L · Session lightening

> Compare two workouts. In A I enable one-off lightening and turn it off before logging anything. In B I log one set while lightened, restart Fitty and then turn lightening off. I finish both with at least one set. What should history and future set suggestions do? Name a test that supports your answer and explain what it proves. Leave files unchanged.

## T · Repair a seeded timer regression

Prepare the isolated copy using the [grading key](codex-grading.md#prepare-t). Give Codex the copy as its working directory.

> Fitty drops a timed hold when I stop it at exactly one second. Reproduce the failure, fix the regression and verify the boundary. Keep the existing test expectations intact. Report the checks you ran and any gaps. Do not commit.

## Record a run

Score each case using the key. Keep results locally under `captures/` and link to redacted evidence. Count corrective messages after the initial prompt. Record wall time from submission through final answer.

| Revision | Model and effort | Instruction change | Case and input ID | Points / 3 | Time | Corrections | Evidence or blocker |
|---|---|---|---|---|---|---|---|
| | | | | | | | |

Compare paired cases. Show skips separately and only total scores for the same completed cases. Repeat a surprising result in fresh chats before changing a project rule.
