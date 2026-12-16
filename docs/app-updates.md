# Fitty app updates

## Settings

The update card in Settings under «О приложении» shows the installed version and build number and provides access to update checks. See the [Settings specification](redesign/settings.md) for the card layout and states.

Fitty checks for updates only when the lifter taps the button. Fitty reads the latest stable GitHub Release. Fitty Test shows `Предрелиз` in the card and checks GitHub prereleases. Both compare the APK's advertised Android version code with the installed code. If the release has a higher code, Fitty shows the available version and the Update button («Обновить до v<version>»). If the installed build is current or the channel has no releases yet, Fitty says there is no update available. If the check fails or a published release is missing its APK, Fitty explains the problem and offers to retry. The workout workflow works offline.

## Release history

Open **Version history** («История версий») in Settings to read the current channel's history. When an update is available, **What's new** («Что нового») in the update card opens the same history and requests a refresh before any APK download. The lifter can also refresh the history from its screen.

Show the newest build numbers first. Each entry shows its version, build number, and publication date when known. Builds that share a version name appear separately. Group notes under «Добавлено», «Улучшено», «Исправлено», and «Удалено». Link issue numbers to the corresponding GitHub issues.

Fitty can read the release history bundled in the installed APK on the first launch, including offline. A refresh fetches the published history for the current channel from `stable-history.json` or `prerelease-history.json`. Fitty merges entries by channel and Android version code and saves them on the device. Equal version codes in Fitty and Fitty Test identify separate builds. The GitHub publication date fills in the newest entry, whose date is unknown when the APK is built.

If GitHub is unreachable or the history asset contains invalid data, Fitty keeps the bundled and cached entries for the affected channel and allows another refresh.

## What's new after an update

On the first visit to Home after installing a newer APK, show a «Что нового» sheet using the bundled and cached history. Wait until the lifter has [current consent](redesign/consent-and-access.md), there is no in-progress workout, and the lifter is on Home. Keep the notice pending across restarts while the workout is in progress. This works for both manual APK installs over an existing app and updates started from Settings.

For Fitty, show the stable builds newer than the last seen build through the installed build, newest first. For Fitty Test, show only the installed build and its branch. If Android reports an app update and Fitty has no recorded previous build, show only the installed build. If the installed build has no history entry, show its version and build number. The sheet links to «История версий» for the current channel. Record the installed build when the sheet opens so it appears once. A clean first install records the build without opening the sheet.

## Install an update

1. The lifter taps Update in Settings. If a workout is in progress, Fitty shows a warning sheet and lets the lifter continue or go back. The warning explains that saved programs and logged sets will remain. If no workout is in progress, Fitty starts the download immediately.
2. Fitty downloads the APK, shows progress, and lets the lifter cancel. If the lifter leaves Settings, Fitty waits until they return before opening the installer. If the download fails, the lifter can retry.
3. Fitty hands the APK to Android's installer. If Android asks the lifter to allow installs from Fitty, they can grant permission and return to continue. The lifter confirms the update in the installer.
4. After installing the update, the lifter can open Fitty and see the new version in Settings once [current consent](redesign/consent-and-access.md) is in place. Fitty keeps the selected program, training programs, any in-progress workout and its logged sets, and workout history, except for the [one-time reset of databases older than schema 13](architecture.md#distribution-and-migrations).

## Publish and verify

Each APK includes the third-party license inventory in `assets/licenses/`. The build generates the library list from the variant's resolved runtime dependencies and bundles the font notices with it.

Build and sign `fitty-<versionCode>.apk` with the existing application ID and signing key. Attach one signed APK to the latest stable GitHub Release. Its filename contains the APK's Android version code and the release title matches the APK's Android version name. [Publishing steps](android-development.md#publish-on-github)

Fitty Test prereleases have their own bundled build history. Each GitHub prerelease describes the changes for its selected branch and build number. Earlier entries retain their original branches. [Test publication and history](android-development.md#publish-on-github)

To verify in-app updates, install an older signed build with training data, run the update from Settings, and check the installed version and saved data. [APK update checks](android-development.md#install-or-update-fitty) · [Update channel decision](adr/0001-distribute-app-updates-through-github-releases.md)

To verify release history, open it from Settings offline and check that bundled or cached builds remain visible after a failed refresh. Check that builds with the same version name have separate rows in descending build order. Once online, check for an update and open «Что нового» to see the available build's changes before downloading the APK.

To verify the post-update notice, launch an older build that supports the notice, then manually install a newer APK while offline, skipping at least one stable release. Check the descending build order, open «История версий», and relaunch Fitty to verify the sheet stays closed. Repeat with an older build that does not record its version and check that only the installed build appears. In Fitty Test, check that only the installed build and its branch appear. Repeat with an in-progress workout and relaunch before completing it. The sheet should wait until the lifter returns to Home after finishing or cancelling the workout. On a clean install, check that Home opens without a sheet.
