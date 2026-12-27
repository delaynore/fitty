# Body measurements

> Part of [Android feature specifications](README.md).

## Overview

- Accessed from **Settings** (`Настройки`) → **Profile** (`Профиль`) → **Body measurements** (`Замеры тела`), as well as from **Analytics** (`Аналитика`) once at least one completed workout exists in `Workout history`:
  - **Analytics → Week** (`Неделя`) shows a **Замеры тела** section at the bottom with tracked metrics (pinned metrics first in pinned order, then remaining active metrics with recorded entries), mini-sparklines, latest value, change direction (`↑` / `↓`, preserving `LEFT` / `RIGHT` separation for paired metrics), quick entry without leaving Analytics (always includes body weight, even when unpinned), and tap-through to each metric's detailed chart while preserving the selected week on Back.
  - The weekly KPI uses body weight at each workout's start to calculate Estimated tonnage. It refreshes when a body weight measurement is added, edited, or deleted, or when exercise participation is applied to workout history. The tonnage card follows the display preference and shows a single external value in Both mode when body weight never participates and the totals match. The current week compares the same weekdays of the previous week. Each value has its own change. An incomplete estimate shows the known lower bound or a dash, counts fully accounted sets among weight-and-repetitions and repetitions sets, and opens a sheet with reasons and affected exercises. If either week is incomplete, show the estimate and completeness for both weeks. The change percentage requires complete estimates for both weeks.
  - **Analytics → Dynamics** (`Динамика`) provides a link card to open body measurement charts and returns to `Динамика` on Back.
  - Editing, deleting, or backdating body weight updates Estimated tonnage in the Workouts and Exercises charts. Incomplete values use hollow markers and expose their reasons and affected exercises. Empty weeks break the line. In Both mode, the chart plots both tonnage measures on the same scale. The comparison omits the estimated percentage when either period is incomplete. In the weekly exercise view, label the individual workouts used for a load increase with their dates so the comparison is distinct from weekly totals.
  - When `Workout history` is empty, Analytics keeps its calm empty placeholder without the **Замеры тела** section or links.
- Displays pinned metrics (default: body weight) in user-defined order, plus remaining active built-in and custom metrics.
- Supports named presets (for example, «Ежедневные», «Обхваты») that pre-populate quick entry forms.
- Paired metrics (bicep, forearm, wrist, thigh, calf, and custom paired metrics) store two independent histories: `LEFT` and `RIGHT`. Quick entry and chart add forms show two separate `Слева` and `Справа` inputs (leaving one empty records only the filled side).
- Custom metrics support a custom name, optional unit, and paired toggle. Unit and paired mode are locked once at least one measurement exists.
- Custom metrics can be archived (hidden from overview and pickers, preserved in history/entries/charts) and restored or permanently deleted with measurement count confirmation.

## Quick entry and editing

- In Analytics, show the latest measurement strictly before the selected minute for each metric and side. Hide the hint when no earlier measurement exists. Refresh the hints when the date or time changes. **Body measurement entry** normalized to the selected whole minute. By default «Текущее время» is enabled and captures the live current minute at the moment Save is tapped; toggling it off reveals Fitty-style stepper and picker controls for arbitrary past dates and times.
- Displays previous-value hints per metric (and per side for paired metrics).
- Users can add any active unpinned metric into the current quick entry form via «Добавить показатель».
- Pinned metrics and named preset order are reordered via left-side drag handles (`DragReorderColumn`).
- If a value differs from the previous value by more than 20%, Fitty shows a confirmation warning before saving.
- Same-minute collisions require confirmation before replacing the existing value. Backdated body weight entries show the affected completed workout count before saving, including in Analytics quick entry and the body weight chart.
- Editing an existing entry in `MeasurementEntryEditorScreen` keeps draft deletions in memory until Save, supports adding active metrics with side selection for paired metrics, preserves archived metrics, and counts affected completed bodyweight workouts across the old and new affected ranges.

## Charts

- Default mode is **By day** (`По дням`) and default period is **3 months** (`3 месяца`, persisted across sessions).
- Users can switch to **All measurements** (`Все замеры`) and change periods.
- `deltaFromPrevious` is computed against the full ordered series before filtering to the selected period.
- Period comparison compares the first and last displayed points within the selected period. When the baseline value is `<= 0`, only the absolute delta is shown (no percentage). Body fat % deltas use `п. п.`.
- Body weight supports an optional 7-calendar-day moving average (off by default; requires at least 3 days with weigh-ins in the 7-day window).
- Paired charts show separate lines for `LEFT` and `RIGHT` with visibility toggles and per-side start–end dates in the period change card.
- Saving a new measurement outside the currently displayed period shows a «Замер сохранён» snackbar with a «Показать» action that switches the period to reveal it.

## Privacy and storage

- Stored locally in Room (`FittyDatabase` v1) across 5 tables: `body_metrics`, `body_measurement_entries`, `body_measurements`, `body_metric_presets`, and `body_metric_preset_items`.
- Not included in JSON export. Deleted by «Удалить все данные» and cleared with demo storage.
