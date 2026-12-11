# Fitty app updates

## Settings

The App and updates card in Settings shows the installed version and build number and provides access to update checks. See the [Settings specification](redesign/settings.md) for the card layout and states.

Fitty checks for updates only when the lifter taps the button. Fitty reads the latest stable GitHub Release. Fitty Test shows `Предрелиз` in the card and checks GitHub prereleases. Both compare the APK's advertised Android version code with the installed code. If the release has a higher code, Fitty shows the available version and the Update button («Обновить до v<version>»). If the installed build is current or the channel has no releases yet, Fitty says there is no update available. If the check fails or a published release is missing its APK, Fitty explains the problem and offers to retry. The workout workflow works offline.

## Install an update

1. The lifter taps Update in Settings. If a workout is in progress, Fitty shows a warning sheet and lets the lifter continue or go back. The warning explains that saved programs and logged sets will remain. If no workout is in progress, Fitty starts the download immediately.
2. Fitty downloads the APK, shows progress, and lets the lifter cancel. If the lifter leaves Settings, Fitty waits until they return before opening the installer. If the download fails, the lifter can retry.
3. Fitty hands the APK to Android's installer. If Android asks the lifter to allow installs from Fitty, they can grant permission and return to continue. The lifter confirms the update in the installer.
4. After installing the update, the lifter can open Fitty and see the new version in Settings. Fitty keeps the selected program, training programs, any in-progress workout and its logged sets, and workout history.

## Publish and verify

Build and sign `fitty-<versionCode>.apk` with the existing application ID and signing key. Attach one signed APK to the latest stable GitHub Release. Its filename contains the APK's Android version code and the release title matches the APK's Android version name. [Publishing steps](android-development.md#publish-on-github)

To verify in-app updates, install an older signed build with training data, run the update from Settings, and check the installed version and saved data. [APK update checks](android-development.md#install-or-update-fitty) · [Update channel decision](adr/0001-distribute-app-updates-through-github-releases.md)
