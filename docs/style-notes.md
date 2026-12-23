# Style notes — Material Keyboard

App-specific supplement to the collection `STYLE.md`. Shared tokens, shapes, typography, motion, and component defaults follow `STYLE.md`; visual deviations are recorded in `STYLE.md` §10 Deviations under Material Keyboard.

## Theme and color

- Theme preferences live in their own `theme` SharedPreferences file: `theme_mode` (system/light/dark), `dynamic_color` (default on), `seed_color` (default `#FFC107` yellow), and `text_scale_percent` (85–130, default 100).
- Schemes are built with Material Color Utilities HCT: `SchemeTonalSpot` for all seeds except the monochrome seed `#6F6B72`, which uses `SchemeMonochrome`; contrast level is standard 0.0. Light and dark schemes derive from the same seed.
- Dynamic Color is Android 12+ only and uses `dynamicLightColorScheme`/`dynamicDarkColorScheme`. Below Android 12 the Material You switch is shown disabled with a reason, and the seed scheme is used.
- The theme picker lives under Settings › Theme: theme mode in the shared stock `ModalBottomSheet` choice sheet (no drag handle, `shapes.sheetTop`), the Material You switch, a horizontal row of the 22 spectrum seed presets (lime, yellow, amber, orange, cyan, green, blue, teal, red, pink, purple, sepia, olive, ocean, rose, lavender, paper, moss, slate, wisteria, sand, monochrome), and a text-size slider with minimum/maximum labels and a live sample preview. The seed row is disabled while Material You (`dynamic_color`) is on, so a seed can only be selected with Material You off and keeps `dynamic_color=false`. The preset names are translated in all 20 locales; monochrome stays last and yellow `#FFC107` is the default.
- Text size applies to Compose UI (setup and settings) through `LocalDensity` font scale; the keyboard's custom Views keep their own sizing.

## Setup and onboarding

- Setup uses the same page/bar/card roles as Settings: `surfaceContainerLow` page background, `keyboardBarColor()` top app bar (`surfaceContainerLow` light / `surfaceContainer` dark), and `keyboardCardColor()` cards (light `surfaceContainerLowest` / dark `surfaceContainerHigh`).
- The welcome page is a stock `Scaffold` + `TopAppBar` with the keyboard mark in the title, a centered hero (`primaryContainer` circle mark, `headlineLargeEmphasized` welcome, `secondaryContainer` "100% on device" pill), a content card for the enable/choose status, the Android warning while the keyboard is off, and a centered version label; actions stay pinned above the system bars with `imePadding`. The practice page uses the same scaffold with back navigation and the try title in the top bar, a stock `OutlinedTextField`, and the choose/skip/done actions. All existing setup steps, intents, auto-advance and skip behaviour are unchanged.
- Setup and Settings page transitions are fade + scale driven by `MaterialTheme.motionScheme` (`defaultSpatialSpec` for scale, `fastEffectsSpec` for fade); no hardcoded durations.

## Settings and About

- Every Settings page is a stock `Scaffold` with a stock `TopAppBar` (back arrow through `ic_back`, app mark on Home), page background `surfaceContainerLow`, and a centered content column capped at 720dp on large windows. Content uses `keyboardCardColor()` cards and `keyboardBarColor()` bars (`surfaceContainerLow` light / `surfaceContainer` dark).
- Settings use collection-approved segmented settings cards (`STYLE.md` §10): 16dp outer corners (`settingsTop`/`large`/`settingsBottom`), 4dp gaps, with stock `ListItem` rows, stock `Switch`, `RadioButton`, `Checkbox`, `Slider`, `HorizontalDivider` and stock ripple. Content/information cards use the approved 18dp `contentCard` shape; About cards use `extraLarge` (28dp).
- Short single-choice pickers share one stock `ModalBottomSheet` pattern (no drag handle, `shapes.sheetTop`, `keyboardSheetColor()`, stock `ListItem` + `RadioButton` rows): theme mode, keyboard layout height, key color, hold delay, hold space, and Action bar position. Long lists remain full pages with stock `ListItem` rows: app language (21 options with radio buttons), Keyboard languages (active language and enabled checkboxes in segmented cards), Labs (one grouped card with dividers), and the licence-file list. Confirmations use stock `AlertDialog`.
- Home keeps its setup status card, practice field shortcut, segmented navigation rows (Keyboard, App language with current language, Theme, Privacy, Labs, About), Keyboard settings external row, and Run setup again row. Keyboard is grouped under Layout, Typing, and Keys & feedback section headers with the same rows/toggles and preference keys, plus the practice field. Theme uses segmented theme mode / Material You cards, the 22-preset swatch row, and the text-size card.
- Labs row files (`KeyClickRows`, `KeyVibrationRows`, `DeleteWordsRows`, `ImportedWordsRows`) and the words-file review screen use the same stock components/tokens and slider state descriptions; the busy import row shows a stock `CircularProgressIndicator` instead of literal text. No hardcoded `R.color`, custom shapes, or hardcoded UI text remain in Compose settings surfaces; private row helpers only wrap stock `ListItem`.
- The Words review screen is a standalone stock `Scaffold`/`TopAppBar` with the same page, bar and card roles, centered 720dp content, content cards for messages, 16dp grouped cards for review sections, and `FlowRow` action buttons that wrap at large font sizes.
- Settings › About is a compact single-page hub with 28dp stock cards: centered `ic_keyboard` mark in a `primaryContainer` circle, name, and `BuildConfig` version/version code; description; Privacy (in-app privacy policy document, source code link, libraries & licences pages); Support (Buy Me a Coffee, GitHub Sponsors, more ways); More Material Apps (whole card links to `https://material-apps.github.io`); a four-icon Contact row (GitHub, X, Discord, Mail) using 48dp `secondaryContainer` circles; and a centered copyright footer. Links open via implicit `ACTION_VIEW` (no new permission; failures are ignored). The About Material Apps mark is `drawable-nodpi/ic_material_apps.png`.
- About brand/contact icons (`ic_bmc`, `ic_github`, `ic_x`, `ic_discord`) are custom monochrome filled glyphs copied from Material Notes and tinted with Material color roles, recorded in `STYLE.md` §10. Utility glyphs (`ic_code`, `ic_menu_book`, `ic_open_in_new`, `ic_star`, `ic_mail`) are stock Material glyph shapes. No new Android permissions are declared.

## Keyboard chrome

- Keyboard chrome (key plane/key caps, suggestion strip/Action Bar, in-keyboard menus, clipboard/emoji panels) is custom Android Views inside the IME window, matching the IME constraints noted in `STYLE.md` §10; setup, settings, theme picker, and About are stock Compose Material3 surfaces.
- Labs › Key colors offers keyboard-specific `KeyColors` palettes (Automatic, Black, White, Navy, Forest, Ember, Burgundy) independent of the app theme roles.
- The Action Bar renders the same 48dp tool cells, 34dp pills and 20dp tinted icons in row and overlay placements: row placement adds a 1px `rule` divider below the bar, overlay placement keeps the keyboard surface background and leaves the chevron gutter clear. With Keyboard › Expand button on the left off, the chevron mirrors (`<` collapsed, `^` expanded) and the tool row reverses order and end-aligns to the right end; selected tools use an ink pill with an inverted icon and an "On" description.
- Keyboard and settings icons are custom outlined-stroke vectors (`app/src/main/res/drawable/ic_*.xml`); directional Compose icons (`ic_back`, `ic_chevron_right`) carry `android:autoMirrored="true"` for RTL; a Material Symbols Rounded swap is possible later.

## Icons

Custom outlined-stroke 24dp vectors (24×24 viewport, transparent fill, consistent 1.8 dp round-cap/round-join stroke in `#FF000000`, tinted at the call site; `STYLE.md` §10 Material Keyboard row). `ic_copy` (two sheets), `ic_clipboard` (clipboard history: board and bulleted lines), `ic_paste` (arrow into a tray), `ic_pin` (clipboard history pins) and `ic_one_handed` (phone held in a hand) are converted from Lucide sources (`copy`, `clipboard-list`, `import`, `pin`, `smartphone` plus hand arc) to the same 24dp/1.8dp outline style; `ic_lock` is an outlined 24dp padlock in the same weight:

- Keyboard chrome and settings: `ic_action_done`, `ic_action_go`, `ic_action_next`, `ic_action_previous`, `ic_action_search`, `ic_action_send`, `ic_back`, `ic_cancel`, `ic_caps_lock`, `ic_check`, `ic_chevron_right`, `ic_clipboard`, `ic_copy`, `ic_delete`, `ic_emoji`, `ic_enter`, `ic_keyboard`, `ic_lock`, `ic_menu`, `ic_mic`, `ic_one_handed`, `ic_paste`, `ic_pin`, `ic_select_all`, `ic_settings`, `ic_shift`, `ic_shift_on`, `ic_space`, `ic_tools`, `ic_undo`, and `autofill_chip`.

Other drawables:

- About brand/contact marks (custom monochrome filled glyphs, tinted at the call site; unchanged deviations): `ic_bmc`, `ic_github`, `ic_x`, `ic_discord`.
- About utility glyphs (stock Material glyph shapes; unchanged): `ic_code`, `ic_menu_book`, `ic_open_in_new`, `ic_star`, `ic_mail`.
- About Material Apps mark: `drawable-nodpi/ic_material_apps.png`.
- Launcher: adaptive icon `mipmap-anydpi-v26/ic_launcher.xml` with foreground vector `drawable/ic_launcher_foreground.xml`.

## Fonts

- Unbounded Variable is the style/chrome typeface for Compose typography's displayLarge/Medium/Small, headlineLarge/Medium/Small, and titleLarge slots plus their `*Emphasized` counterparts (14 slots). Inter Variable is the readability typeface for the remaining Compose slots (titleMedium/titleSmall, bodyLarge/Medium/Small, labelLarge/Medium/Small, and their `*Emphasized` counterparts) and for the native keyboard chrome (`useInter()` remains Inter). Static Inter Bold stays bundled for future bold spans where variable weight is unavailable. Both variable fonts are bundled unmodified and select weights via `FontVariation`; Arabic, CJK, and Korean (and Unbounded headings without Greek) fall back to system Noto sans. No CJK font is bundled.
- All three bundled fonts are checksum-pinned in the `verifyInter` Gradle task: `inter_variable.ttf` (`4989…ccaf`), `inter_bold.ttf` (`b372…019c`), and `unbounded_variable.ttf` (`323b…2c3f`). Compose typography uses the variable fonts' real weight instances.

## Strings

- Theme, About, settings, and the 22 seed preset names are present in the default English `res/values/strings.xml` and all 19 locale files; missing strings fall back to English. About URLs are non-translatable string resources. New section headers added in the overhaul (`settings_section_layout`, `settings_section_typing`, `settings_section_keys`) are in the default English file only, pending the translation batch.
