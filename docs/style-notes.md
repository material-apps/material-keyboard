# Style notes — Material Keyboard

App-specific supplement to the collection `STYLE.md`. Shared tokens, shapes, typography, motion, and component defaults follow `STYLE.md`; visual deviations are recorded in `STYLE.md` §10 Deviations under Material Keyboard.

## Theme and color

- Theme preferences live in their own `theme` SharedPreferences file: `theme_mode` (system/light/dark), `dynamic_color` (default on), `seed_color` (default `#FFC107` amber), and `text_scale_percent` (85–130, default 100).
- Schemes are built with Material Color Utilities HCT: `SchemeTonalSpot` for all seeds except the monochrome seed `#6F6B72`, which uses `SchemeMonochrome`; contrast level is standard 0.0. Light and dark schemes derive from the same seed.
- Dynamic Color is Android 12+ only and uses `dynamicLightColorScheme`/`dynamicDarkColorScheme`. Below Android 12 the Material You switch is shown disabled with a reason, and the seed scheme is used.
- The theme picker lives under Settings › Theme: theme mode in a stock `ModalBottomSheet` (no drag handle, `shapes.sheetTop`), the Material You switch, a horizontal row of the 12 spectrum seed presets (red, orange, amber, yellow, lime, green, teal, cyan, blue, purple, pink, monochrome), and a text-size slider with a live sample preview. Selecting a seed forces `dynamic_color=false`; the seed row is disabled while Material You is on.
- Text size applies to Compose UI (setup and settings) through `LocalDensity` font scale; the keyboard's custom Views keep their own sizing.

## Keyboard chrome

- Keyboard chrome (key plane/key caps, suggestion strip/Action Bar, in-keyboard menus, clipboard/emoji panels) is custom Android Views inside the IME window, matching the IME constraints noted in `STYLE.md` §10; setup, settings and theme picker are stock Compose Material3 surfaces.
- Labs › Key colors offers keyboard-specific `KeyColors` palettes (Automatic, Black, White, Navy, Forest, Ember, Burgundy) independent of the app theme roles.
- Keyboard and settings icons are custom outlined-stroke vectors (`app/src/main/res/drawable/ic_*.xml`); a Material Symbols Rounded swap is possible later.

## Fonts

- Latin text uses Inter Variable for Compose typography and native keyboard text, plus the bundled static Inter Bold for bold spans; Arabic, Bengali, Hindi, Urdu, CJK, and Korean fall back to system Noto sans. No CJK font is bundled.
- Both bundled fonts are checksum-pinned in the `verifyInter` Gradle task: `inter_variable.ttf` (`4989…ccaf`) and `inter_bold.ttf` (`b372…019c`).

## Strings

- Theme strings were added to the default English `res/values/strings.xml`; other locales fall back to English until translations follow.
