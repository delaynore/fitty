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

2. (optional) Use an **exploration subagent** to conduct any exploration required by the tickets - relevant codebase files or external documentation. Ensure the exploration subagent can save files - it should save its markdown notes in a directory outside the repo, accessible by all future subagents. This lets **implementer subagents** focus on implementation rather than exploration.

3. Create the integration branch. If the issue tracker closes work through PRs, or the user asks for one, open a draft PR after the first merge in step 5 (a branch with no commits ahead of main can't open one), marked as closing the spec and tickets.

4. Use a fresh **implementer subagent** for each ticket, each in its own worktree on its own branch. Each implementer subagent:
   - confirms its worktree is based on the integration branch before starting, and resets onto it if not;
   - calls the Skill tool with `tdd` to build the ticket;
   - runs targeted checks for the ticket and reports their results;
   - merges the integration branch tip into its own branch before reporting done

5. When an implementer finishes, run `git merge --ff-only <ticket-branch>` in the integration worktree and verify the reported ticket commit is an ancestor of HEAD. Delegate reconciliation to a merger subagent if the branches have diverged.

6. If this changes the **frontier** of available tickets, kick off more **implementer subagents** to work on the new tickets. This allows for maximum concurrency.

7. Once all tickets are complete, call the Skill tool with `code-review` on the integration branch. Fix all issues raised by the code review in a single fresh **implementer subagent**.

8. The integration agent runs the full verification suite on the final integration commit. If a failure may predate the change, reproduce the failing check once on the base commit and record the commit, test, and result for the team.

9. For each manual acceptance criterion, record what the tester observed on the required device. Keep a ticket open while a required observation is missing. When the criteria are met, format the PR body using the `pr` skill, apply any required PR labels (e.g. `android-smoke`), and mark the draft PR ready for review (or resolve the tickets through the issue tracker). Record the PR head SHA and CI run IDs. Watch those runs to completion and open the failed job's log if a check fails. Verify CI checks are green and report the integration branch.

10. Clean up all **implementer subagent** worktrees.
