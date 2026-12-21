# Issue tracker: GitHub

Issues and specs for this repo live as GitHub issues. Use the `gh` CLI for all operations.

## Conventions

- **Create an issue**: `gh issue create --title "..." --body "..."`. Use a heredoc for multi-line bodies.
- **Read an issue**: `gh issue view <number> --json number,title,body,labels,comments`.
- **List issues**: `gh issue list --state open --json number,title,body,labels,comments --jq '[.[] | {number, title, body, labels: [.labels[].name], comments: [.comments[].body]}]'` with appropriate `--label` and `--state` filters.
- **Make an issue a sub-issue of a parent**: `gh issue create --parent <parent> ...`, or `gh issue edit <parent> --add-sub-issue <child>` afterwards (`gh` 2.94+). Older `gh`: `gh api --method POST repos/<owner>/<repo>/issues/<parent>/sub_issues -F sub_issue_id=<child-db-id>` (database id, as in **Blocking** below). Without sub-issues, put `Part of #<parent>` at the top of the child body.
- **Blocking**: GitHub's **native issue dependencies**, the canonical, UI-visible representation. Add an edge with `gh issue create --blocked-by <n>,<n> ...` or `gh issue edit <child> --add-blocked-by <blocker>` (`gh` 2.94+). Older `gh`: `gh api --method POST repos/<owner>/<repo>/issues/<child>/dependencies/blocked_by -F issue_id=<blocker-db-id>`, where `<blocker-db-id>` is the blocker's numeric **database id** (`gh api repos/<owner>/<repo>/issues/<n> --jq .id`, _not_ the `#number` or `node_id`). Where dependencies aren't available, fall back to a `Blocked by: #<n>, #<n>` line at the top of the child body. A ticket is unblocked when every blocker is closed.
- **Count open blockers**: `gh api repos/<owner>/<repo>/issues/<n> --jq .issue_dependencies_summary.blocked_by` (open blockers only; 0 means startable). `gh issue view <n> --json blockedBy` also lists closed blockers, so filter it: `--jq '[.blockedBy.nodes[] | select(.state == "OPEN")] | length'`.
- **Comment on an issue**: `gh issue comment <number> --body "..."`. On Windows PowerShell, always write non-ASCII or markdown bodies (e.g., Cyrillic or backticks) to a UTF-8 file using a file-writing tool or a single-quoted here-string (`@'...'@`, never double-quoted `@"..."@`, which consumes backticks as escape characters) and pass `--body-file <path>` instead of `--body "..."` (applies to `gh issue create`, `gh issue edit`, `gh issue comment`, and `gh pr` equivalents).
- **PowerShell 5.1 `--jq` quoting**: Windows PowerShell 5.1 strips embedded double quotes inside `--jq '...'` arguments before passing them to `gh`. Use quote-free `--jq` expressions or omit `--jq` and parse JSON with `ConvertFrom-Json`.
- **Inspecting failed CI job logs**: While other jobs in a workflow run are still active, `gh run view --log-failed` exits non-zero; fetch a specific job's log directly with `gh api repos/delaynore/fitty/actions/jobs/<job-id>/logs --allow-escape-sequences`.
- **Apply / remove labels**: `gh issue edit <number> --add-label "..."` / `--remove-label "..."`
- **Close**: Include `Closes #<n>` in a PR targeting `master` to close the issue on merge. When closing an issue manually, post the explanation with `gh issue comment <number> --body "<explanation>"`, then run `gh issue close <number>`. Post the comment separately so it is recorded even if the issue is already closed.

Use `--repo delaynore/fitty` with `gh issue` and `gh pr` commands. Use `repos/delaynore/fitty/...` endpoints with `gh api`.

## Pull requests and changelog

- **User-visible changes**: add a unique `changelog/<short-name>.yaml` file with one or two short Russian sentences about the effect on the lifter (`added`, `changed`, `fixed`, or `removed`; omit `issue` if there is no related issue):

  ```yaml
  type: fixed
  description: Таймер отдыха продолжает работать после сворачивания приложения.
  issue: 142
  ```

- **Internal changes only**: apply the `no-changelog` label and add a line such as `No changelog: Only CI configuration changed.` to the PR body. The check still validates any submitted notes.
- **Android Smoke**: when opening or updating a PR targeting the default branch, add the `android-smoke` label if the diff matches the [Android Smoke path list](../../.github/workflows/android-smoke.yml).

## Pull requests as a triage surface

**PRs as a request surface: no.** _(Set to `yes` if this repo treats external PRs as feature requests; `/triage` reads this flag.)_

GitHub shares one number space across issues and PRs, so a bare `#42` may be either: resolve with `gh pr view 42` and fall back to `gh issue view 42`.

## When a skill says "publish to the issue tracker"

Create a GitHub issue.

## When a skill says "fetch the relevant ticket"

Read it as in **Read an issue** above.

## Wayfinding operations

Used by `/wayfinder`. See [wayfinding-tracker.md](wayfinding-tracker.md).
