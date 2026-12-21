# Run checks

Choose the lightest test layer that catches the regression. Start with a targeted test and run the full JVM suite before handoff.

- Use plain JVM tests by default for logic and state. Use a focused Robolectric test when the regression needs Android APIs or Compose behavior such as cursor selection. Use isolated Room tests for SQL and migrations.
- Add an instrumented test only for a regression the lower layers cannot catch. Prefer extending an existing Smoke scenario. Keep Smoke within four minutes from job start to result with warm caches.
- Check ordinary UI, copy, buttons, and layout manually. Fitty does not use screenshot tests.

Once these rules justify a Compose test, use [Compose UI testing patterns](../../.agents/skills/compose-ui-testing-patterns/SKILL.md) for mechanics such as semantics, input, and synchronization. Use the Fitty rules above to decide whether to automate and which layer to use.

Install JDK 21 and the Android SDK as described in [Build and sign an APK](../android-development.md#build-and-sign-an-apk). The Gradle wrapper can launch from an older Java runtime and selects an installed JDK 21 for this project's daemon. If Gradle cannot find it, point `JAVA_HOME` to the JDK 21 directory. App code targets Java 17 bytecode.

Put Node.js 22 or later on `PATH` so Gradle can generate the bundled [legal documents](../legal-documents.md).

When working in a separate Git worktree on Windows, create it under a short path with `.\scripts\new-worktree.ps1 -Path <short-path> -Branch <branch> -BaseRef <base>` (it applies `core.longpaths=true` and copies `local.properties` automatically; deep paths under `%APPDATA%` hit Windows path limits on nested skill reference files). Before removing the worktree, check `git status --short` there and preserve any uncommitted work. Run `.\gradlew.bat :app:clean` from that worktree's root to clear long paths under `app/build`, then run `git worktree remove <path>` from the main checkout (if Windows still fails to delete leftover long-path directories, run `cmd /c "rmdir /s /q \\?\<path>"`).

Windows shell notes (PowerShell 5.1):
- Use `git grep` for recursive code search (`rg` and `python` are not installed, and PowerShell 5.1 `Select-String -Path **\*` does not recurse).
- Never redirect binary files with PowerShell `>` (it writes UTF-16 LE with a BOM and corrupts `.glb`/`.apk`/images); use `cmd /c "git show <ref>:<path> > <out>"` or `[IO.File]::WriteAllBytes` and verify the magic bytes.
- Run `javap` from the installed JDK 21 (`$env:USERPROFILE\.jdks\*\bin\javap.exe`) rather than relying on `PATH`.
- Run one `.\gradlew.bat` command at a time per worktree and finish file edits before compiling.

From the repository root, run one JVM class while you work. This example reruns the Robolectric cursor test on API 36. A targeted run should take at most 15 seconds once Gradle is warm.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.delaynore.fitty.SetFieldsCursorTest --rerun
```

Before handoff, run the JVM suite, build the app, run Android lint, and verify `git status` has no forgotten ADR or doc edits. Running `:app:testDebugUnitTest` separately from `:app:assembleDebug :app:assembleRelease :app:lintDebug` avoids long combined runs. On Windows, `app/build.gradle.kts` automatically sets `maxParallelForks = 1` for unit tests to avoid Robolectric SQLite lock contention, while Linux CI runs in parallel. After changing vertical layout on workout screens, run `WorkoutTimerScreenTest`; in Compose UI tests, call `performScrollTo()` before clicking elements inside scrollable containers so short Robolectric viewports do not clip targets.

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleRelease :app:lintDebug
```

Start a dedicated Android emulator with animations disabled. CI uses AOSP ATD API 36 on x86_64. Run the Smoke tests on the emulator by passing its serial to the script. The tests use a separate Room database and temporarily toggle airplane mode.

```powershell
& "$env:ANDROID_HOME/platform-tools/adb.exe" devices
.\scripts\test-android.ps1 -Serial emulator-5556 -Smoke
.\scripts\test-android.ps1 -Serial emulator-5556 -Migration
```

The script resolves the Android SDK from `ANDROID_HOME` or `local.properties`, and prints the test log path under `build/reports/android-device/`. On an instrumentation failure, it also records the emulator's focused window and app in that log. Pass `-Smoke` for `@SmokeTest`, `-Migration` for `@MigrationTest`, or omit both to run the full instrumented suite while investigating a failure.

The [Android checks workflow](../../.github/workflows/android.yml) runs JVM tests, the debug build, the unsigned release build, Android lint, and the isolated Room migration tests on non-draft pull requests that change Android code, build files, or CI workflows. Draft pull requests skip all jobs and trigger automatically when marked ready for review; docs-only pull requests skip the Android jobs while keeping the required status checks clear. The four fast checks run in parallel and should finish within two minutes of workflow creation with warm caches. The migration job uses its own AOSP ATD emulator and does not add migration coverage to Smoke.

The release build checks the packaged inventory with `gradle/tests/check-apk-licenses.ps1` and verifies that a dependency with an unknown license blocks asset packaging. When adding a third-party resource directly to the app, put its attribution and original license under `app/src/main/assets/licenses/` and list it in that directory's README. The app icon vectors and built-in exercise catalog are defined in the project sources.

The [Android Smoke workflow](../../.github/workflows/android-smoke.yml) gates non-draft PRs into the default branch. For changes to the Android app, build, or CI workflows, add the `android-smoke` label to run Smoke on the PR head. The gate accepts a successful emulator run for that same SHA.

To run **Android Smoke** manually in Actions, select the PR head branch or the release branch or tag. Check that the run's head SHA matches the commit you intend to verify. The Gradle output and the `android-smoke-results` artifact contain the results.

### Verify on Android 17

Install an Android 17 (API 37 or 37.1) system image in Android Studio's SDK Manager and create a phone or resizable device in Device Manager. Run the Smoke script above with the emulator serial. The script accepts only emulators because Smoke toggles airplane mode. [Android 17 SDK setup](https://developer.android.com/about/versions/17/setup-sdk)

Run these manual checks on an Android 17 emulator or physical device in addition to the regular CI checks.

- Start a workout and enter a set. Verify that Back dismisses the keyboard first and that the workout stays available from Home. On a large or resizable screen, rotate and resize the window during set entry and check that the input, current exercise, and navigation state are preserved.
- Start the exercise timer with a target and start the rest timer in a separate run. In normal sound mode, verify that each cue is audible with Fitty in the background and with the screen locked. Check that the notification opens the workout and that its timer actions work. [Android 17 background audio rules](https://developer.android.com/about/versions/17/changes/bg-audio)
- From Settings, check for updates to exercise the GitHub connection. [Android 17 changes for apps targeting API 37](https://developer.android.com/about/versions/17/behavior-changes-17)
- Run the signed APK upgrade check in [Install or update Fitty](../android-development.md#install-or-update-fitty) to verify that existing workout data survives.
