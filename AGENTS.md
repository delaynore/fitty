## Project conventions

- Use [glossary terms](GLOSSARY.md) in code, tests, issues, and proposals.
- Check relevant [architecture decisions](docs/adr/) and update any decision you supersede in the same change.

## Android

- Before writing or reviewing Android code, read [coding standards](CODING_STANDARDS.md) and [architecture](docs/architecture.md).
- For feature behavior, use the [spec index](docs/android-redesign.md) to read and update only affected flow specs.
- For tests, builds, lint, and device checks, follow [Run checks](docs/agents/run-checks.md). Report which checks passed, failed, or were skipped and why.
- For Room schema changes, follow [Distribution and migrations](docs/architecture.md#distribution-and-migrations), extend `FittyDatabaseMigrationTest`, and [verify an APK upgrade](docs/android-development.md#install-or-update-fitty).

## Legal documents

- When changing data handling, permissions, network requests, monetization, or dependencies, review [legal/ru](legal/ru), record revisions in [legal/versions.yaml](legal/versions.yaml), and follow [legal documents](docs/legal-documents.md).

## GitHub

- Before reading, creating, or updating issues, PRs, or changelog notes, read the [tracker guide](docs/agents/issue-tracker.md). Use the [label guide](docs/agents/triage-labels.md) for triage.
