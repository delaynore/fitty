# Fitty instruction audit

Baseline `fff75c4`. The audit checked discovery metadata and local Markdown links across 44 skill entry points. It examined the Android, debugging and testing instructions against [project rules](../../AGENTS.md), the [architecture](../architecture.md) and [Run checks](../android-development.md#run-checks). It did not assess every reference file or review the full app.

## Changes

- [Diagnosing bugs](../../.agents/skills/diagnosing-bugs/SKILL.md) required a runnable command or a Bash harness even for visual defects. It now accepts repeatable manual checks and links to [video diagnosis](video-diagnosis.md). Use [case V](codex-evals.md#v--screen-recording) to check for false positives and case T to check that logic fixes still require a failing test.
- Of 24 skills marked for explicit invocation, only [software-factory](../../.agents/skills/software-factory/SKILL.md) lacked the matching [Codex policy](../../.agents/skills/software-factory/agents/openai.yaml). The policy now matches the other 23. Verify discovery in a fresh session.

## Retained rules

- [Adaptive](../../.agents/skills/adaptive/SKILL.md) assumes Navigation 3 and recommends screenshot tests. Keep the existing project override for Fitty's navigation stack and manual UI checks. Removing it could change review recommendations.
- [Compose UI testing patterns](../../.agents/skills/compose-ui-testing-patterns/SKILL.md) already delegates test selection to Run checks. Keep that split and use the same source for bug diagnosis.
- [TDD](../../.agents/skills/tdd/SKILL.md) asks for confirmation of test boundaries. This can add a round trip when a failing test already exists. Measure interventions on [case T](codex-evals.md#t--repair-a-seeded-timer-regression) before changing that workflow.

Use the [four evaluation cases](codex-evals.md) to compare future edits one at a time. A passing app test validates the fixture. Evaluating Codex requires a separate run in a fresh chat.
