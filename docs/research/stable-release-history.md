# Stable release history: evidence snapshot

Checked 2026-12-15 against GitHub Releases, APKs, tags, merged PRs and issues. Dates are GitHub publication times in UTC, not APK build dates. This reconstruction does not change published releases. Fitty Test prereleases are outside its scope.

The published stable release list contains four releases. The `versionName` and `versionCode` below come from `aapt2 dump badging` on each downloaded APK. Each file's SHA-256 matched the GitHub asset digest; all four package names are `com.delaynore.fitty`. Identify entries by channel and `versionCode`, not `versionName` alone.

## 2.0.0 · build 9

- Published: 2026-12-09 21:12:39 UTC. [Release and APK](https://github.com/delaynore/fitty/releases/tag/v2.0.0-build-9) · tag commit `05f68afece8ce97e3622322facf0971834adf679` · APK SHA-256 `1dc575399efe06c788373e2c04cb5b1d17cd0d15d6485131782bfa2e5c180785`.
- Changed: Fitty 2.0 обновил интерфейс и тренировочные сценарии. Добавлены тренировочные недели, проверка самочувствия и подбор рабочего веса. [PR #87](https://github.com/delaynore/fitty/pull/87) · [redesign decisions #78](https://github.com/delaynore/fitty/issues/78).
- Fixed: восстановление редактора тренировочного дня и отмена установки обновления. [PR #76](https://github.com/delaynore/fitty/pull/76).
- The release's generated PR list is available at the release link. The PR #87 body was a tracking description and was not updated to describe the final merged implementation; the tag also contains Android code. Do not treat every design decision in that body as an independently verified release note.

## 1.2.0 · build 8

- Published: 2026-11-25 07:23:22 UTC. [Release and APK](https://github.com/delaynore/fitty/releases/tag/v1.2.0-build-8) · tag commit `f6df1254d28f36fc33b27124814afc56fc77ebbb` · APK SHA-256 `38a5693a35a57de9279081c46fbfaa6f3f1d6bd8897eef57d12bd174d86ac081`.
- Added: офлайн-каталог упражнений с поиском и фильтрами, свои упражнения и четыре типа результата. В тренировочном дне можно менять порядок упражнений, а во время тренировки — заменять упражнение. [PR #35](https://github.com/delaynore/fitty/pull/35) · [issue #26](https://github.com/delaynore/fitty/issues/26).
- Changed: таймеры сохраняются при выходе и перезапуске; установка обновлений использует системный PackageInstaller. [Release notes](https://github.com/delaynore/fitty/releases/tag/v1.2.0-build-8) · [PR #63](https://github.com/delaynore/fitty/pull/63).
- Added: таймер упражнения для результата по длительности подаёт сигнал при достижении цели. [Release notes](https://github.com/delaynore/fitty/releases/tag/v1.2.0-build-8) · [PR #35](https://github.com/delaynore/fitty/pull/35).

## 1.1 · build 7

- Published: 2026-11-21 13:48:50 UTC. [Release and APK](https://github.com/delaynore/fitty/releases/tag/v1.1-build-7) · tag commit `c59df310781aaa63b293ba6b2186c48be6e135a7` · APK SHA-256 `9fccd461d57f56a2166cd76334a97f35f3d5795ad4e635fc7c1c933924704e62`.
- Release description: сборка использует ключ подписи Fitty на Android 13 и новее и поддерживает обновление со сборки 6. This is the published claim; the APK signing lineage was not independently verified here.
- The tag is identical to build 6's tag commit. Features present at this commit are not automatically new in build 7.

## 1.0 · build 6

- Published: 2026-11-21 13:25:55 UTC. [Release and APK](https://github.com/delaynore/fitty/releases/tag/v1.0-build-6) · tag commit `c59df310781aaa63b293ba6b2186c48be6e135a7` · APK SHA-256 `cd8453bac5580ef065e8d91775fe30af24546da993a53d38e54931ed28479568`.
- The published description identifies this as a build for testing updates from Settings. The tagged source includes the initial offline training journal: programs, training days, recorded sets, a rest timer and workout history. [PR #17](https://github.com/delaynore/fitty/pull/17) · [issue #8](https://github.com/delaynore/fitty/issues/8).
- The same source includes checking, downloading and installing updates from Settings. [PR #24](https://github.com/delaynore/fitty/pull/24) · [issue #20](https://github.com/delaynore/fitty/issues/20). These describe capabilities present at the tag, not a proven delta from an earlier distributed APK.

## Gaps and interpretation

- [Historical notes](../../release-history/stable.yaml) use the R1 note fields from AGENTS.md. The surrounding build records are input for #271. Keep them separate from pending notes in changelog/ to avoid announcing old changes again.
- Published GitHub releases start at build 6. [Issue #14](https://github.com/delaynore/fitty/issues/14#issuecomment-7051034739) and [PR #17](https://github.com/delaynore/fitty/pull/17) mention earlier signed test APKs 1–4; their APKs, publication dates, `versionName` values and distribution status were not established. The example build 5 in the development instructions does not prove a release. None is added as a stable release here.
- Builds 6 and 7 share a source commit but have different APK metadata and hashes. The evidence does not establish their complete binary differences or a feature delta. Keep separate records even if future builds reuse a version name.
- Tag membership and PR descriptions establish source provenance, not a reproducible build attestation. The exact build inputs and signing lineage were not independently verified. Dates are publication timestamps, not inferred dates of first distribution.
- Release 2.0.0 has generated PR notes but no curated user-facing feature list. Its concise reconstruction above is limited to features supported by the tagged source and redesign material; it is not an exhaustive audit. Release 1.0's earlier feature introduction dates are similarly unknown.
