# Settings

> Part of [Android redesign](../android-redesign.md).

- Organize the **Settings** (`Настройки`) tab on top of baseline Board 08 (`#141914` borderless cards, `.d` uppercase section kickers, `64 dp` floating bottom nav with **Settings** active) into four thematic sections: **Workout** (`Тренировка`), **Exercise base** (`База упражнений`), **About** (`О приложении`), and **Data** (`Данные`).
- In **Workout** (`Тренировка`):
  - Place a two-column pair of `#141914` parameter tiles at the top: **Rest timer** (`Таймер отдыха`, displaying the default duration in `Barlow Condensed` `38 sp` lime with an auto-start status dot/label and opening the shared `#83` rest timer bottom sheet with `±15 s` stepper, `1:00 / 1:30 / 2:00 / 3:00` presets, and auto-start toggle) and **1RM formula** (`Формула 1RM`, displaying the selected formula name in `Inter` with `По умолчанию · 7` / `Выбрана · из 7` and opening the shared `#82` 7-formula radio sheet with one-line hints and a live sample preview).
  - Directly below the two tiles (`10 dp` gap), place a single `#141914` card combining the **Timer signal** (`Сигнал таймеров`) picker row at the top with the two app-wide behavioral toggles below it (separated by hairline `#252D24` dividers, both toggles on by default):
    - **Timer signal** (`Сигнал таймеров`, Variant A): tappable top row with a `#252D24` state icon (`bell` for sound, `vibrate` for vibrate-only, muted `bell-off` for silent), title `Сигнал таймеров`, active summary underneath (`Мягкий звон · вибро`, `Только вибрация`, `Гонг`, or `Без сигнала`; lime `#C5FA55` when active, muted when silent), and a right chevron (`›`). Tapping opens a `#1C231C` modal bottom sheet matching the 1RM formula radio-card pattern: title + one-line scope subtitle, an optional quiet contextual note when the phone is in vibrate or silent/DND mode (noting that preview plays immediately while workouts follow the phone's sound mode), a `#141914` **Vibration** (`Вибрация`) switch card at the top (triggering a brief test vibration when enabled), a vertical stack of radio cards for the 5 bundled presets (**Мягкий звон** [default], **Двойной сигнал**, **Гонг**, **Щелчок**, **Бодрый аккорд**) plus **Без звука** with short sound-character descriptions and an animated equalizer indicator during tap-to-preview playback, and a **Done** (`Готово`) button.
    - **Readiness check-in** (`Опрос о самочувствии`) and **Load prompts** (`Подсказки по нагрузке`) switches with `#252D24` icon tiles.
- In **Exercise base** (`База упражнений`), keep the baseline Board 08 **Exercise catalog** (`Каталог упражнений`) card (`40×40` `#252D24` dumbbell tile, `.d` `20 sp` title, subtitle, chevron).
- In **About** (`О приложении`), use a **fixed-height, zero-layout-shift three-slot update card** (`#141914`) whose outer height stays constant across every update state so checking, downloading, permission prompts, or errors never shift the screen or force re-scrolling:
  - **Top slot (`48 dp`):** Kinetic `F.` app icon (`48×48`), `Fitty` title in the stable app or `Предрелиз` in Fitty Test, installed `Версия X · сборка Y`, and an optional version pill when an update is available.
  - **Middle slot (`64 dp` fixed):** status/progress stage that swaps content in place for idle (`Проверка обновлений вручную`), checking (indeterminate progress bar), up-to-date (`#303E1B` `Сборка актуальна`), available (`Доступно обновление`), downloading (filename, percentage, and linear progress bar), Android install-permission prompt, installer handoff (`APK загружен · передано установщику`), and network/APK error (`#361C1A` / `#FFB4AB`).
  - **Bottom slot (`44 dp` fixed):** single full-width action button matching the current state (`Проверить обновления` / disabled `Проверяем…` / lime `Обновить до …` / `Отменить загрузку` / `Разрешить установку` / tonal installer action / `Повторить проверку`). Keep the `In-progress workout` `#1C231C` confirmation sheet before starting a download (unsaved editor drafts cannot coexist with Settings after removing the editor Settings shortcut).
  - In the available state, include «Что нового» in the middle slot. Place «История версий» below the card in all states. Both open [release history](../app-updates.md#release-history) for the current channel.
- Open the current Russian Terms of Use, Privacy Policy, and training safety guide in a shared offline document viewer. Show each document's revision and date. Open links between the bundled documents in the viewer. The [consent flow](consent-and-access.md) can use the same viewer.
- Open «Лицензии» to view the bundled library names, versions, license identifiers, and original license notices for the libraries and fonts.
- Link to the [developer profile](https://github.com/delaynore), GitHub Issues for support, and the source repository.

- In **Data** (`Данные`), offer JSON export through the Android document picker. Export a versioned snapshot of programs, custom exercises, completed and in-progress workouts and their sets. Cancelling leaves data unchanged; report success or a write error.
- In **Data** (`Данные`), offer **Delete all data** (`Удалить все данные`). Require two confirmations, both cancellable, and explain that exported files remain. Android clears all app data, including personal and demo records, preferences, cache, and accepted revisions. Timers stop and Fitty closes. The next launch starts fresh.

## Verify About

1. With airplane mode on and Wi-Fi off, open each document, follow a link to another bundled document, and read the library inventory and license notices.
2. Check the developer profile, GitHub Issues, and source links. Verify that Fitty shows an error when no browser can open the link.

## Verify deletion on a disposable Android profile

1. Save a program, change the rest duration, export a file to Documents, and start a workout with a running timer.
2. Cancel at each confirmation separately. Check that the workout, timer, and changed duration remain.
3. Confirm both steps. Check that Fitty closes, the notification disappears, and no cue sounds at the deadline.
4. Reopen Fitty. Verify the first-launch flow, default settings, empty programs and history, and no resumable workout. Check that the exported file still opens from Documents.
