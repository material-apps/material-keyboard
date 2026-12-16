# Style notes — Material Keyboard

App-specific supplement to the collection `STYLE.md`. Shared tokens, shapes, typography, motion, and component defaults follow `STYLE.md`; visual deviations are recorded in `STYLE.md` §10 Deviations under Material Keyboard.

## Theme and color

- Theme preferences live in their own `theme` SharedPreferences file: `theme_mode` (system/light/dark), `dynamic_color` (default on), `seed_color` (default `#FFC107` amber), and `text_scale_percent` (85–130, default 100).
- Schemes are built with Material Color Utilities HCT: `SchemeTonalSpot` for all seeds except the monochrome seed `#6F6B72`, which uses `SchemeMonochrome`; contrast level is standard 0.0. Light and dark schemes derive from the same seed.
- Dynamic Color is Android 12+ only and uses `dynamicLightColorScheme`/`dynamicDarkColorScheme`. Below Android 12 the Material You switch is shown disabled with a reason, and the seed scheme is used.
- The theme picker lives under Settings › Theme: theme mode in the shared stock `ModalBottomSheet` choice sheet (no drag handle, `shapes.sheetTop`), the Material You switch, a horizontal row of the 12 spectrum seed presets (red, orange, amber, yellow, lime, green, teal, cyan, blue, purple, pink, monochrome), and a text-size slider with a live sample preview. Selecting a seed forces `dynamic_color=false`; the seed row is disabled while Material You is on.
- Text size applies to Compose UI (setup and settings) through `LocalDensity` font scale; the keyboard's custom Views keep their own sizing.

## Settings and About

- Settings use stock Material 3 components: `ListItem` rows inside stock `Card` groups, `HorizontalDivider`, stock `Switch`, stock `Slider` with no color overrides, and `Text` with the M3 type scale (`titleSmall` section headers). There are no custom segmented settings cards or legacy custom row helpers.
- Short single-choice pickers share one stock `ModalBottomSheet` pattern (no drag handle, `shapes.sheetTop`, stock `ListItem` + `RadioButton` rows): theme mode, keyboard layout, keyboard height, key color, hold delay, and hold space. Long lists remain full pages with `ListItem` rows: app language (21 options with radio buttons) and Languages (packs with progress and download/delete actions). Confirmations use stock `AlertDialog`.
- Labs row files (`KeyClickRows`, `KeyVibrationRows`, `DeleteWordsRows`, `ImportedWordsRows`) and the words-file review sheet use the same stock components/tokens; no hardcoded `R.color` or custom shapes remain in Compose settings surfaces.
- Settings › About is a compact single-page hub with stock cards: centered `ic_keyboard` mark, name, and `BuildConfig` version/version code; description; Privacy (in-app privacy policy document and libraries & licenses pages); Support (Buy Me a Coffee, GitHub Sponsor, more ways); More Material Apps (whole card links to `https://material-apps.github.io`); a four-icon Contact row (GitHub, X, Discord, Mail) using `FilledTonalIconButton`; and a centered copyright footer. Links open via implicit `ACTION_VIEW` (no new permission; failures are ignored). The About Material Apps mark is `drawable-nodpi/ic_material_apps.png`.
- About brand/contact icons (`ic_bmc`, `ic_github`, `ic_x`, `ic_discord`) are custom monochrome filled glyphs copied from Material Notes and tinted with Material color roles, recorded in `STYLE.md` §10. Utility glyphs (`ic_code`, `ic_menu_book`, `ic_open_in_new`, `ic_star`, `ic_mail`) are stock Material glyph shapes. No new Android permissions are declared.

## Keyboard chrome

- Keyboard chrome (key plane/key caps, suggestion strip/Action Bar, in-keyboard menus, clipboard/emoji panels) is custom Android Views inside the IME window, matching the IME constraints noted in `STYLE.md` §10; setup, settings, theme picker, and About are stock Compose Material3 surfaces.
- Labs › Key colors offers keyboard-specific `KeyColors` palettes (Automatic, Black, White, Navy, Forest, Ember, Burgundy) independent of the app theme roles.
- Keyboard and settings icons are custom outlined-stroke vectors (`app/src/main/res/drawable/ic_*.xml`); a Material Symbols Rounded swap is possible later.

## Fonts

- Latin text uses Inter Variable for Compose typography and native keyboard text; Arabic, Bengali, Hindi, Urdu, CJK, and Korean fall back to system Noto sans. No CJK font is bundled.
- Both bundled fonts are checksum-pinned in the `verifyInter` Gradle task: `inter_variable.ttf` (`4989…ccaf`) and `inter_bold.ttf` (`b372…019c`). Compose typography uses the variable font's real weight instances; the static Inter Bold file remains bundled and pinned, and the unused `interBold` font-family val was removed until a bold span needs it.

## Strings

- Theme, About, and settings strings were added to the default English `res/values/strings.xml`; other locales fall back to English until translations follow. About URLs are non-translatable string resources.
