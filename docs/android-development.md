# Fitty Android development

## Run checks

See [Run checks](agents/run-checks.md) for test-layer rules, Gradle commands, emulator Smoke/Migration runs, CI workflows, and Android 17 verification.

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
