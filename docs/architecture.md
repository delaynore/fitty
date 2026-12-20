# Fitty architecture

Fitty is a personal Android strength training log. It stores all data locally in SQLite (Room) on the phone so the full workout workflow—including resuming an `In-progress workout` after process restart—works in airplane mode.

See the [glossary](../GLOSSARY.md) for domain terms and the [Android feature specifications](specs/README.md) for feature behavior and UI.

## Data and workout invariants

- **Start snapshot:** Starting a workout creates an `In-progress workout` with a snapshot of the `Training day` (name, exercise entries in order, and planned targets). Resuming uses that snapshot; editing a `Training program` affects only future sessions.
- **Immediate persistence & atomic finish:** Fitty writes the session on start and saves each logged set and edit immediately in SQLite. Finishing moves the session to `Workout history` in a single transaction and requires at least one `Logged set`. Cancelling deletes the `In-progress workout` and its logged sets together without touching `Training week` state.
- **History snapshots:** `Workout history` keeps the exercise names and results recorded when the workout ran. Renaming or removing an exercise in a program or catalog never alters past history records.
- **Upgrades preserve data:** App updates preserve training programs, the Home program selection, any `In-progress workout`, and `Workout history`, including across Room schema migrations (except for the one-time destructive reset from pre-model schema versions 1–12 introduced in Room v13 per `#262`). Reinstalling or changing phones may start with an empty database.

## Package boundaries

Keep Fitty in one Gradle module, `:app`, built with Kotlin, Jetpack Compose, and Room:

- `domain/` — Android-free business rules, progression/lightening calculations, and value types.
- `ui/` — screens, components, and screen `ViewModel`s grouped by feature (`ui/home/`, `ui/programs/`, `ui/workout/`, `ui/history/`, `ui/exercises/`, `ui/measurements/`, `ui/settings/`) plus design tokens in `ui/theme/`.
- `navigation/` — route graph and back-stack coordination.
- `data/` — Room entities, DAOs, and migrations (currently Room v17) in `data/local/`; repositories in `data/programs/`, `data/workouts/`, `data/exercises/`, and `data/measurements/`; GitHub release checks and APK cache in `data/updates/`.
- `platform/` — Android system adapters (clocks, preferences, foreground services, notifications, and `PackageInstaller` wrappers) in `platform/workout/` and `platform/updates/`.

## State and data flow

- Compose screens send user actions to their screen `ViewModel` (or an app-scoped state holder such as `ActiveWorkoutState` or `UpdateCoordinator` when state outlives a single screen) and render the state it exposes.
- `ViewModel`s and state holders call repositories directly. Repositories access Room through DAOs and enforce multi-step invariants inside transactions.
- Extract a use case only when several screens share the same business logic or when coordinating a complex operation would make a `ViewModel` hard to follow.
- Compute running timer durations from monotonic `SystemClock.elapsedRealtime()` so timers survive screen locking and backgrounding accurately.

## Distribution and migrations

- Install the signed APK directly on the phone and update over the existing app using the same `applicationId`, signing key, and a higher `versionCode`. See [App updates](app-updates.md) and [Android development](android-development.md).
- For every Room schema change, add a migration, keep schema JSON history in `app/schemas/`, and verify an APK upgrade preserves existing data.
- **One-time pre-model reset (`#262`):** Room v13 introduced the exercise domain model and configures `fallbackToDestructiveMigrationFrom(dropAllTables = true, 1..12)` in `FittyDatabase.configureBuilder` to recreate the database when upgrading from schema versions 1–12. Schema changes from version 13 onward must provide explicit migrations that preserve user data.
