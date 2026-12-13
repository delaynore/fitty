# Fitty coding standards

Reviewers check changes against these judgement calls alongside the automated boundary tests (`ArchitectureBoundaryTest`) and Android Lint (`:app:lintDebug`).

## Architecture and package boundaries

- Keep Android-free business rules and value types in `domain/` (`docs/architecture.md`). Avoid leaving transitional `typealias` shims in `ui/` when moving types to `domain/`.
- Keep Android system adapters (including `SharedPreferences` stores, clocks, foreground services, and `PackageInstaller` wrappers) in `platform/`.
- In `data/` repositories and update services, wrap Room calls in `runStorageOperation` (mapping `SQLiteException` to `StorageException`), enforce multi-step invariants in `withTransaction`, and keep network/file I/O (e.g., `GitHubUpdateService`, `UpdateApkCache`) on `Dispatchers.IO` with typed error results and cancellation cleanup.
- Prefer normal primary-constructor DI (with production defaults where useful) and composition-root seams (`FittyApplication`) over test-only secondary constructors, `@VisibleForTesting`, `Noop*`/empty fakes, or test helper APIs in `app/src/main/` (`compose-ui-testing-patterns/SKILL.md`); keep test doubles in test source sets (`app/src/test/`, or `app/src/androidTest/` only for instrumented seams).
- When a change updates or conflicts with an ADR in `docs/adr/`, commit the ADR update in the same change.

## State, events, and Compose effects

- Keep `UiState` pure: do not leak internal tracking fields or duplicate `Boolean` flags that repeat what `pendingEvent` or domain data already expresses (`docs/adr/0002-screen-state-and-text-input.md`).
- Keep one-off UI events in a single nullable `pendingEvent` (`docs/adr/0002-screen-state-and-text-input.md`) only while events are mutually exclusive; when multiple screens share a `ViewModel`, each screen must filter `pendingEvent` to the events it owns before passing it to `UiEventEffect`. If independent concurrent sources can emit overlapping events, split ownership or queue them and update the ADR.
- Key `LaunchedEffect` by the semantic inputs that should restart it (including `lifecycle` whenever the effect suspends on it so it never captures a stale `LifecycleOwner`), react to lifecycle transitions via `repeatOnLifecycle`/`withStarted` or observed `currentStateAsState()`/`currentStateFlow` (never by reading `lifecycle.currentState` directly), exclude high-frequency progress ticks when they should not restart the effect, and wrap changing lambdas with `rememberUpdatedState` (`.agents/skills/compose-state-and-effects/references/side-effects.md`).
- Keep `MutableStateFlow.update`/`updateAndGet` lambdas pure: avoid side effects or mutating outer `var`s inside the lambda (they re-run on CAS retry); trigger follow-up side effects from the returned value of `getAndUpdate`/`updateAndGet`.
- Never swallow `CancellationException` in suspending code (including `catch (RuntimeException)`/`catch (Exception)`/`catch (Throwable)` — always rethrow it). In `Service` coroutines using `collectLatest`, treat cancellation separately from normal completion or errors so cancelling an older signal does not call `stopSelfResult` on a newly arrived `startId`.

## Theme and design tokens

- Keep raw color definitions inside `ui/theme/Color.kt`, split between brand/surface values and domain semantic colors (`docs/adr/0003-compose-theme-and-design-tokens.md`; raw `Color` literals and ad-hoc `RoundedCornerShape(...)` are enforced by `ArchitectureBoundaryTest`).
- Populate every Material 3 `ColorScheme` role explicitly in `ui/theme/Theme.kt` (including all `surfaceContainer*`, `secondary*`, `tertiary*`, `error*`, and `inverse*` slots) so stock Material 3 widgets never fall back to default baseline colors, and read Fitty-specific domain colors from `FittyTheme.colors` (`docs/adr/0003-compose-theme-and-design-tokens.md`).
- Use `MaterialTheme.typography` (`Inter`), `FittyTheme.typography` (`Barlow Condensed` with `tnum` for numeric readouts only — use `FittyMetricText` when pairing a numeric metric with a Cyrillic unit so digits stay in `Barlow Condensed`, units stay in `Inter`, and semantics remain a single text node), and the five-step `MaterialTheme.shapes` scale (`8`/`12`/`16`/`20`/`26.dp`) plus `CircleShape` (`.copy(...)` with `CornerSize` for asymmetric corners) (`docs/adr/0003-compose-theme-and-design-tokens.md`; `FontFamily(...)` and `RoundedCornerShape(...)` boundaries are enforced by `ArchitectureBoundaryTest`).
- Build bottom sheets with `FittyModalSheet` (`ModalBottomSheet` confinement is enforced by `ArchitectureBoundaryTest`) so sheets share system gestures and handle chrome without ad-hoc overlay sheets or close `✕` buttons unless an ADR justifies departing from it. Stabilize multi-tab sheet content height (`heightIn`) so switching tabs does not resize the sheet.
- Keep vertical slots and shared control metrics stable across sibling states (for example, 1- to 3-line headers, optional chips, and rows across `ExerciseType` variants) so switching items or states does not shift surrounding layout; add `getUnclippedBoundsInRoot()` regression checks in Robolectric Compose tests where layout jitter is plausible.
- Animate interactive state transitions (swipe-to-reveal, segmented toggles, and row state switches) smoothly with `Animatable`, `Crossfade`, `animateContentSize`, or `Modifier.animateItem()` rather than instant snaps, and persist user-selected mode preferences in `WorkoutPreferences` when they should stick across exercises and app restarts.
