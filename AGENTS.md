## Project conventions

- Use [glossary terms](GLOSSARY.md) in code, tests, issues, and proposals.
- Check the relevant [architecture decisions](docs/adr/). Update any decision you supersede in the same change.

## Android

- Before writing or reviewing Android code, read the [coding standards](CODING_STANDARDS.md) and [architecture](docs/architecture.md).
- For feature behavior, use the [spec index](docs/android-redesign.md) to read only the specs for affected flows. Update them when behavior changes.
- For adaptive UI, use `adaptive` as a reference. Keep Fitty's navigation stack and manual UI checks unless the task changes them.
- For tests, builds, lint, and device checks, follow [Run checks](docs/android-development.md#run-checks). Before handing off Android changes, report which checks passed, failed, or were skipped and why.
- For Room schema changes, add a migration, keep schema history in `app/schemas/`, extend `FittyDatabaseMigrationTest`, and [verify an APK upgrade](docs/android-development.md#install-or-update-fitty) with data from the previous build.

## Legal documents

- Review the Russian documents in [legal/ru](legal/ru) when changing data handling, permissions, network requests, monetization, or dependencies. Update affected documents and record their revisions, dates, and whether users must accept them again in [legal/versions.yaml](legal/versions.yaml).
- Before publishing the documents, verify the wording against the release build and confirm the publisher's details and support contact.

## GitHub

- For each user-visible change, add a unique `changelog/<short-name>.yaml` file. Write one or two short Russian sentences about the effect on the lifter. Use `added`, `changed`, `fixed`, or `removed`. Omit `issue` if there is no related issue.

  ```yaml
  type: fixed
  description: Таймер отдыха продолжает работать после сворачивания приложения.
  issue: 142
  ```

- For internal changes only, apply the `no-changelog` label and add a line such as `No changelog: Only CI configuration changed.` to the PR body. The repository owner creates this label once before using the exemption. The check still validates any submitted notes.

- Before reading, creating, or updating issues or PRs, read the [tracker guide](docs/agents/issue-tracker.md). Use the [label guide](docs/agents/triage-labels.md) for triage.
- When opening or updating a PR, add `android-smoke` if the PR targets the default branch and its diff matches the [Android Smoke path list](.github/workflows/android-smoke.yml).
