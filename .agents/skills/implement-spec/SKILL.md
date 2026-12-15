---
name: implement-spec
description: "Implement the result of /to-spec and /to-tickets in code."
disable-model-invocation: true
---

You have been provided a spec. This spec should have tickets associated with it, describing how to implement the spec.

The issue tracker should have been provided to you. If not, tell the user to run `/setup-matt-pocock-skills`.

The goal is the entire spec implemented on a single **integration branch**, with every ticket resolved the way the issue tracker closes work.

The tickets are not a list of steps. They are a **task graph** with blocking relationships between them. This means there is always a **frontier** of tickets which are ready to be grabbed.

Start every subagent with a fresh context window.

Communication to and from subagents should be sparse. Communicate primarily through **context pointers**: to the spec, tickets, research notes, and previous commits. Don't duplicate information already available via pointers.

**Implementer subagents** should be run in the background where possible for maximum concurrency.

## Steps

1. Read the spec and tickets to understand the task graph.

2. Plan models, reasoning effort, and execution runner for each role (see **Model Selection** below). Present a concise table mapping roles (and ticket complexity tiers when tickets vary) to the proposed model/effort, and wait for the user to confirm or adjust before spawning any agents. Apply the confirmed assignments across all subsequent steps.

3. (optional) Use an **exploration subagent** to conduct any exploration required by the tickets - relevant codebase files or external documentation. Ensure the exploration subagent can save files - it should save its markdown notes in a directory outside the repo, accessible by all future subagents. This lets **implementer subagents** focus on implementation rather than exploration.

4. Create the integration branch. If the issue tracker closes work through PRs, or the user asks for one, open a draft PR after the first merge in step 6 (a branch with no commits ahead of main can't open one), marked as closing the spec and tickets.

5. Use a fresh **implementer subagent** for each ticket, each in its own worktree on its own branch. Each implementer subagent:
   - confirms its worktree is based on the integration branch before starting, and resets onto it if not;
   - calls the Skill tool with `tdd` to build the ticket;
   - runs targeted checks for the ticket and reports their results;
   - merges the integration branch tip into its own branch before reporting done

6. When an implementer finishes, run `git merge --ff-only <ticket-branch>` in the integration worktree and verify the reported ticket commit is an ancestor of HEAD. Delegate reconciliation to a merger subagent if the branches have diverged.

7. If this changes the **frontier** of available tickets, kick off more **implementer subagents** to work on the new tickets. This allows for maximum concurrency.

8. Once all tickets are complete, call the Skill tool with `code-review` on the integration branch, spawning both `Standards` and `Spec` reviewers with the confirmed **Code Review** model/effort. Fix all issues raised by the code review in a single fresh **implementer subagent**.

9. The integration agent runs the full verification suite on the final integration commit. If a failure may predate the change, reproduce the failing check once on the base commit and record the commit, test, and result for the team.

10. For each manual acceptance criterion, record what the tester observed on the required device. Keep a ticket open while a required observation is missing. When the criteria are met, format the PR body using the `pr` skill, apply any required PR labels (e.g. `android-smoke`), and mark the draft PR ready for review (or resolve the tickets through the issue tracker). Record the PR head SHA and CI run IDs. Watch those runs to completion and open the failed job's log if a check fails. Verify CI checks are green and report the integration branch.

11. Clean up all **implementer subagent** worktrees (and kill any **swarm** workers once their branches are merged).

## Model Selection

Default profiles before user confirmation:

| Role | Default profile | Reasoning effort |
| :--- | :--- | :--- |
| **Exploration** | Light | Low |
| **Implementer** (and review fixes) | Matched to ticket complexity (Light / Standard / Strong) | Low / Medium / High |
| **Merger** | Standard | Medium |
| **Code Review** (`Standards` + `Spec`) | Strong | High |

Map confirmed profiles to the current harness:

- **Swarm available (e.g., Orca `swarm`):** Call `swarm` with `action: "models"` (with `all: true` if needed) during step 2 to propose exact models per role. If the user confirms `swarm`, run implementers with `workspace: "share"` and read-only roles (exploration, code review) with `workspace: "inherit"`.
- **Native subagents with model + effort (e.g., Codex):** Pass the confirmed model and reasoning effort directly.
- **Native subagents with model tiers only (e.g., `invoke_subagent`, Claude Code):** Map Light → `flash`/`haiku`, Standard → `inherit`/`sonnet`, Strong → `pro`/`opus`, and note in the step 2 table that exact reasoning effort is not configurable per subagent.
