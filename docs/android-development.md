# Fitty Android development

## Run checks

Choose the lightest test layer that catches the regression. Start with a targeted test and run the full JVM suite before handoff.

- Use plain JVM tests by default for logic and state. Use a focused Robolectric test when the regression needs Android APIs or Compose behavior such as cursor selection. Use isolated Room tests for SQL and migrations.
- Add an instrumented test only for a regression the lower layers cannot catch. Prefer extending an existing Smoke scenario. Keep Smoke within four minutes from job start to result with warm caches.
- Check ordinary UI, copy, buttons, and layout manually. Fitty does not use screenshot tests.

Once these rules justify a Compose test, use [Compose UI testing patterns](../.agents/skills/compose-ui-testing-patterns/SKILL.md) for mechanics such as semantics, input, and synchronization. Use the Fitty rules above to decide whether to automate and which layer to use.

Install JDK 21 and the Android SDK as described below. The Gradle wrapper can launch from an older Java runtime and selects an installed JDK 21 for this project's daemon. If Gradle cannot find it, point `JAVA_HOME` to the JDK 21 directory. App code targets Java 17 bytecode.

Put Node.js 22 or later on `PATH` so Gradle can generate the bundled [legal documents](legal-documents.md).

When working in a separate Git worktree on Windows, create it under a short path with `.\scripts\new-worktree.ps1 -Path <short-path> -Branch <branch> -BaseRef <base>` (it applies `core.longpaths=true` and copies `local.properties` automatically; deep paths under `%APPDATA%` hit Windows path limits on nested skill reference files). Before removing the worktree, check `git status --short` there and preserve any uncommitted work. Run `.\gradlew.bat :app:clean` from that worktree's root to clear long paths under `app/build`, then run `git worktree remove <path>` from the main checkout (if Windows still fails to delete leftover long-path directories, run `cmd /c "rmdir /s /q \\?\<path>"`).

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

The [Android checks workflow](../.github/workflows/android.yml) runs JVM tests, the debug build, the unsigned release build, Android lint, and the isolated Room migration tests on non-draft pull requests that change Android code, build files, or CI workflows. Draft pull requests skip all jobs and trigger automatically when marked ready for review; docs-only pull requests skip the Android jobs while keeping the required status checks clear. The four fast checks run in parallel and should finish within two minutes of workflow creation with warm caches. The migration job uses its own AOSP ATD emulator and does not add migration coverage to Smoke.

The release build checks the packaged inventory with `gradle/tests/check-apk-licenses.ps1` and verifies that a dependency with an unknown license blocks asset packaging. When adding a third-party resource directly to the app, put its attribution and original license under `app/src/main/assets/licenses/` and list it in that directory's README. The app icon vectors and built-in exercise catalog are defined in the project sources.

The [Android Smoke workflow](../.github/workflows/android-smoke.yml) gates non-draft PRs into the default branch. For changes to the Android app, build, or CI workflows, add the `android-smoke` label to run Smoke on the PR head. The gate accepts a successful emulator run for that same SHA.

To run **Android Smoke** manually in Actions, select the PR head branch or the release branch or tag. Check that the run's head SHA matches the commit you intend to verify. The Gradle output and the `android-smoke-results` artifact contain the results.

In GitHub, create the `android-smoke` label and require **Android Smoke gate** from GitHub Actions in the protection rule for the default branch. The gate handles the exemption for docs-only changes. The label and branch rule live in repository settings.

### Verify on Android 17

Install an Android 17 (API 37 or 37.1) system image in Android Studio's SDK Manager and create a phone or resizable device in Device Manager. Run the Smoke script above with the emulator serial. The script accepts only emulators because Smoke toggles airplane mode. [Android 17 SDK setup](https://developer.android.com/about/versions/17/setup-sdk)

Run these manual checks on an Android 17 emulator or physical device in addition to the regular CI checks.

- Start a workout and enter a set. Verify that Back dismisses the keyboard first and that the workout stays available from Home. On a large or resizable screen, rotate and resize the window during set entry and check that the input, current exercise, and navigation state are preserved.
- Start the exercise timer with a target and start the rest timer in a separate run. In normal sound mode, verify that each cue is audible with Fitty in the background and with the screen locked. Check that the notification opens the workout and that its timer actions work. [Android 17 background audio rules](https://developer.android.com/about/versions/17/changes/bg-audio)
- From Settings, check for updates to exercise the GitHub connection. [Android 17 changes for apps targeting API 37](https://developer.android.com/about/versions/17/behavior-changes-17)
- Run the signed APK upgrade check in [Install or update Fitty](#install-or-update-fitty) to verify that existing workout data survives.

## Build and sign an APK

Install JDK 21, Android SDK Platform 37.1, Build Tools 36.0.0, and Platform Tools. Fitty compiles against API 37.1 and targets API 37. Set `JAVA_HOME` and `ANDROID_HOME` to the JDK and SDK directories. The commands below use PowerShell from the repository root.

Create a signing key once, before the first installation. Keep the keystore and its password outside the repository. Back up the key so you can sign future updates with it.

```powershell
$keystore = "$env:USERPROFILE/fitty-release.p12"
& "$env:JAVA_HOME/bin/keytool.exe" -genkeypair -keystore "$keystore" -storetype PKCS12 -alias fitty -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Fitty'
```

For each release, set `fittyVersionCode` higher than the last distributed APK's code and set `fittyVersionName` to the version to display in Fitty. The example builds version `1.1`, code `5`. Sign it with the same key as the installed APK. The command uses the `fitty` alias from the key creation step. Enter the password when `apksigner` prompts for it.

```powershell
$keystore = "$env:USERPROFILE/fitty-release.p12"
$buildTools = "$env:ANDROID_HOME/build-tools/36.0.0"
$versionCode = 5
$versionName = '1.1'
$releaseDir = 'app/build/outputs/apk/release'
$apk = "$releaseDir/fitty-$versionCode.apk"
.\gradlew.bat :app:assembleRelease "-PfittyVersionCode=$versionCode" "-PfittyVersionName=$versionName"
if ($LASTEXITCODE -ne 0) { throw 'APK build failed' }
& "$buildTools/apksigner.bat" sign --ks "$keystore" --ks-key-alias fitty --out "$apk" "$releaseDir/app-release-unsigned.apk"
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed' }
& "$buildTools/apksigner.bat" verify --print-certs "$apk"
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }
& "$buildTools/aapt.exe" dump badging "$apk" | Select-String '^package:'
```

For an update, compare the `Signer #1 certificate SHA-256 digest` with the previous signed APK. Check that `aapt` reports `com.delaynore.fitty`, the new `versionCode`, and the chosen `versionName`. [Android signing and verification](https://developer.android.com/tools/apksigner)

Install the signed release APK and check navigation between Home, History, Settings, My Programs, and workout screens. Create a custom exercise and open it again from the exercise catalog. Start a workout and check both the exercise timer and rest timer, including returning to the workout after leaving the app.

## Install a branch build locally

On Windows, connect a phone with USB debugging enabled. From the Fitty checkout you want to test, run:

```powershell
.\scripts\install-fitty-branch.ps1
```

The script builds the files in the checkout, including local edits. It installs **Fitty Branch** with the package ID `com.delaynore.fitty.branch`. Fitty, Fitty Test, and Fitty Branch each have their own data. Branch builds update Fitty Branch in place. If an older branch cannot open a newer database, return to a compatible branch or clear only Fitty Branch data when you no longer need it.

Use `-Serial` to select a device when multiple phones are connected or to target an emulator. If the branch predates the script, run the script from a checkout that contains it and pass `-ProjectPath` with the path to the checkout you want to build.

## Publish on GitHub

For a test build, run **Actions → Publish Test Prerelease** on the branch you want to test. Enter a target version such as `2.1.0` to publish `2.1.0-pre.141` when the assigned code is `141`. Leave `target_version` empty to publish `pre.141`. Fitty Test offers these prereleases across all branches.

The Test workflow embeds `assets/prerelease.json` in the APK and attaches the same file as `prerelease-history.json`. Each entry records its branch, commit, version, build number, and notes. History starts with the first build that publishes this asset. The next publication fills in the previous entry's publication date. Keep the history assets and release tags so later builds can carry the history forward.

The release description shows the selected branch and build number. It lists changelog files added since the latest reachable published stable build and the latest reachable recorded Test build. When a branch has only one of these baselines, the workflow uses that baseline. When it has neither, it uses the changelog files in the selected commit. Switching to an independent branch keeps prior Test entries in the history with their original branch labels. Stable publication collects its own notes from the stable lineage.

To publish a stable release from `master`, run **Actions → Publish Stable Release** and enter its `version_name`. The workflow uses the `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, and optional `RELEASE_KEY_ALIAS` repository secrets.

The stable workflow collects new `changelog/*.yaml` files since the last published stable tag, including changes already shipped in Fitty Test. It embeds `assets/stable.json` in the APK and attaches the same history as `stable-history.json` to the release. The current entry has `publishedAt: null` because the APK is built before publication; the next release fills it from GitHub. Historical entries start with `release-history/stable.yaml`. Keep the history asset and stable tag with each published release: a missing asset or a tag outside the current branch stops the workflow. The release description contains the current user-facing notes and a separate generated PR list. An empty set of notes is valid.
Each workflow queues publications for its channel and assigns one more than the highest code in that channel's published APK filenames. Keep the highest-code release and its APK in the history. When publishing manually, wait for the channel's workflow runs to finish and use a code higher than every code already published for that channel.

To publish manually, follow these steps.

1. In the public `delaynore/fitty` repository, open **Releases** and choose **Draft a new release**. Tag the commit used to build the APK. Use a unique tag such as `v1.1-build-5` so a later build can reuse the Android version name.
2. Set the release title to the exact `versionName` from the APK, such as `1.1`.
3. Attach one signed APK named `fitty-<versionCode>.apk`. Use the code reported by `aapt`.
4. Leave **This is a pre-release** clear and select **Set as latest release**. Click **Publish release**. Fitty reads that release to offer updates. [GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository)

## Install or update Fitty

For the first installation or to install manually, copy the signed `fitty-<versionCode>.apk` to the phone and open it in the Files app. If Android asks, allow that app to install APKs. Tap Install or Update. Open Fitty from its launcher icon.

To update from Fitty, open Settings, tap **Проверить обновления**, then **Обновить**. If Android opens settings for installs from Fitty, allow them and return to Fitty. Confirm the update in Android's installer.

With USB debugging enabled, you can also install the APK from the computer. Use `adb devices` to find the device serial and pass it in place of `DEVICE_SERIAL`. The `-r` flag replaces the installed app and keeps its data. [Android Debug Bridge](https://developer.android.com/tools/adb)

```powershell
& "$env:ANDROID_HOME/platform-tools/adb.exe" -s DEVICE_SERIAL install -r "$apk"
```

To verify an update, keep the previous version installed and save at least two training programs. Select one for Home, log a set in a completed workout, and leave another workout in progress with a logged set. Install the new APK over the existing app. With airplane mode on and Wi-Fi off, open Fitty from its icon and check the program list, the selected program on Home, the in-progress workout and its logged set, and the completed workout in History. If the Room schema changed, create the records in the previous version so the update exercises the migration.

For an update that requires new [consent](redesign/consent-and-access.md), exit without accepting and reopen Fitty while still offline. Check that Fitty returns to consent and keeps feature screens unavailable. Accept the required revisions, then verify the saved data and continue the workout from Home.
