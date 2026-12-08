## Android

- Before writing or reviewing Android code, read [CODING_STANDARDS.md](CODING_STANDARDS.md) and [docs/architecture.md](docs/architecture.md). For screen or feature behavior, open only the relevant file listed in [docs/android-redesign.md](docs/android-redesign.md).
- For Android tests, builds, lint, and device checks, follow the [test-layer and verification rules](docs/android-development.md#run-checks).
- For Room schema changes, add a migration, keep schema history in `app/schemas/`, and [test the APK update](docs/android-development.md#install-or-update-fitty) with data from the previous build.
- When opening or updating a PR, add `android-smoke` if its changed paths require [Android Smoke](.github/workflows/android-smoke.yml).

## Project conventions

- Use terms from [GLOSSARY.md](GLOSSARY.md) in code, issues, proposals, and tests; check relevant ADRs in `docs/adr/` and update any ADR a change supersedes.
- Read the [issue tracker guide](docs/agents/issue-tracker.md) before reading or updating tickets.
- Use the [triage label guide](docs/agents/triage-labels.md) when assigning or interpreting triage labels.
