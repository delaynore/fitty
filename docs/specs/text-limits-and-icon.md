# Text length limits and app icon

> Part of [Android feature specifications](README.md).

## Text length limits and long-text display

- Keep a single name per entity—do not introduce separate optional short-name (`displayName`) fields for `Training program`, `Training day`, or catalog exercises. Measure text length by visible characters (grapheme clusters, so an emoji counts as 1) after trimming leading and trailing whitespace.
- Enforce soft length limits across all four persistent user-editable text fields: **Training program name** (`60`), **Training day name** (`40`), **Custom exercise name** (`60`, applying to both creation and renaming without altering past `Workout history` snapshots), and **Exercise technique** (`500`). Typing, pasting, or handing off a query from catalog search to exercise creation never silently truncates text; exceeding the limit highlights the field in error (`#FFB4AB`) with its counter and blocks saving until shortened. Show the `X / 500` counter continuously for **Exercise technique**, and show `X / N` counters for name fields starting at `80%` of the limit (`48 / 60`, `32 / 40`) and on overflow.
- Required name fields (program, day, custom exercise) are single-line (replacing pasted line breaks with spaces), trim surrounding spaces on save, keep the **Save** button tappable, and display an inline empty-field error on save attempt. **Exercise technique** is optional and multiline; empty or whitespace-only input saves as absent. Non-persistent search fields (exercise catalog search and muscle filter search) apply a technical `100`-character input ceiling; numeric fields (sets, targets, weight, repetitions, duration, distance) remain under numeric format and range validation.
- Use a three-tier display strategy across screens on phone widths down to `360 dp`, with large system font scaling (`1.3×–1.5×`), and for unbroken words without spaces (allowing intra-word breaks inside allowed lines and never overlapping sibling elements such as `3 × 8`, the `76×76` rest timer, buttons, or drag handles):
  - **1 line + `…`:** compact elements—Home training-day chips, undo snackbars (`Удалён день …` / `Удалён подход · …`), other-exercise running timer banners, and lock-screen live notifications (truncating only the exercise name in `Название · подход 3 из 3` so the set suffix always stays intact).
  - **Up to 2 lines + `…`:** list cards and rows—Home program card, Home exercise preview rows, My Programs list, program/day editor rows, `Exercise catalog` list (including replacement mode), **All exercises** sheet, and `Workout history` list cards (keeping week-variant/lightened markers as separate non-truncating badges rather than appending them to the truncated day title).
  - **Full wrap (no truncation):** detail screens, expanded program accordions, and confirmation surfaces—expanded My Programs accordion day headings and exercise names, exercise card (name and technique), `Workout history` workout details, the workout exercise-details bottom sheet, set-edit sheets, and confirmation dialogs/sheets. In the workout header next to the `76×76` rest timer, step font size adaptively (`26 sp` down to `~17–18 sp` across up to 3 lines) and fall back to `…` at the end of line 3 under extreme font scaling or unbroken words, with tapping the title opening the full name in the exercise-details sheet.

## App icon

- Replace the legacy flat `48 dp` launcher vector (`app/src/main/res/drawable/ic_launcher.xml`) with a full **Android Adaptive Icon** (`108×108 dp` vector layers, `72 dp` visible viewport, `66 dp` circular safe zone) plus a dedicated `monochrome` layer for Material You themed icons on Android 13+.
- Use the **Kinetic `F.`** design (Variant A from the app-icon prototype), implemented directly in the Android resource files:
  - `app/src/main/res/drawable/ic_launcher_background.xml` — deep `#0E110E` background with `#1D2619` radial glow, `#172013` diagonal tonal slash at `65%` alpha, and `#232D1F` concentric hairline ring at `55%` alpha.
  - `app/src/main/res/drawable/ic_launcher_foreground.xml` — forward-slanted `#C5FA55` monogram **`F`** + `#F0F3EA` signature **`Fitty.`** dot centered within the `66 dp` safe zone.
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml` — single-color silhouette of the same `F` and dot for Material You themed icons.
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` (and `ic_launcher_round.xml`), referenced in `AndroidManifest.xml` as `android:icon="@mipmap/ic_launcher"` and `android:roundIcon="@mipmap/ic_launcher_round"`.
  - `app/src/main/res/drawable/ic_notification_fitty.xml` — exact same `pathData` framed cleanly at `24×24 dp` for the status bar and lock-screen live timer notifications.

## Home training-day chips

Place the chips in the header of the outlined exercise card. Separate the scrollable header from the selected day with a thin divider. Center the row when it fits. Use oval chips with centered `13 sp` text, a `32 dp` visible height at normal font scale, and at least a `48 dp` touch target. Size each chip to its name with horizontal padding per side of `45/39/33/29 dp` for one, two, three, or four or more days. Keep widths between `100 dp` and `250 dp` within the available space.

Fade the edges of the chip row and show a small chevron on each side where more days are available. Smoothly scroll the selected chip clear of the fade. Keep neighboring chips visible when capping long names. Scrolling the chip row preserves selection. Tapping a chip or swiping the exercise list slides the selected day into view. Bring a newly selected chip fully into view and fill it with the selection color. Mark completed days with a check and the running day with a dot. Keep the full name accessible and let it wrap in the exercise card heading.

Keep the start button above the bottom navigation bar. Fill the space between the Home header and the button with the training day card. Keep its height stable when switching days. Scroll long exercise lists vertically within each page, keeping the chip row visible. On short screens, let the Home header scroll away to make room for the card.
