# Changelog

All notable changes to Material Keyboard are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Pre-1.0 releases use the `0.1.x` line; `versionCode` is `10000 + patch` for `0.1.x`.

## [Unreleased]

No unreleased changes yet.

## [0.1.43] - 2026-12-29

### Added

- Live keyboard preview at the top of Settings › Theme (`ui/KeyboardPreview.kt`,
  `KeyboardThemePreview`): a miniature keyboard drawn with the current
  effective colours, resolved exactly as the IME does (`KeyboardPalettes.resolve`
  for the keyboard theme plus `KeyPaints` with the typed `drawnKeyColor`), so
  it follows the app theme mode, Material You, seed colour, keyboard theme and
  key-colour preset live as preferences change. It shows a rounded keyboard
  surface, a suggestion strip, QWERTY letter rows, modifier keys, a space bar
  and an accent Search enter key.
- New default English strings `theme_preview_title` ("Keyboard preview"),
  `theme_preview_supporting` ("The keyboard can look different from the app.")
  and `theme_app_title` ("App theme").
- Settings › Theme › Keyboard › Keyboard theme now offers
  independent neutral Light, Dark and Black keyboard palettes alongside
  Match app theme (default). Light uses the day neutral colours, Dark the
  night colours, and Black the night colours on a true-black keyboard and
  page, all ignoring the app's Theme mode; Match app theme still follows the
  app's seed, Material You, Theme mode and Black overlay. The legacy
  `classic` preference value falls back to Match app theme; the
  `keyboard_theme` preference key is unchanged.
- New default English strings `settings_keyboard_theme_light` ("Light"),
  `settings_keyboard_theme_dark` ("Dark"), `settings_keyboard_theme_black`
  ("Black"), `practice_supporting` ("Type here to see the keyboard") and
  `practice_clear` ("Clear text").
- Shared `HexPracticeCard` in the Compose UI kit: a tonal note card with a
  keyboard-mark title/supporting heading, borderless multiline field with
  placeholder, primary cursor, 88dp minimum height, title semantics and a
  clear button while text is present; disabled cards dim to 38% alpha with
  disabled semantics.
- Practice cards added to the bottom of Settings › Theme, Keyboard languages
  and Download languages.

### Changed

- Settings › Theme is simplified into four ordered sections: **Keyboard
  preview** (the live preview card), **App theme** (Theme mode and Material
  You in one segmented stack, with the 22-seed Theme color grid as the third
  card), **Keyboard** (Keyboard theme and Key colors) and **Text size**, with
  the practice card at the bottom. All preference keys, sheets, disabled-seed
  logic and accessibility semantics are unchanged. `theme_keyboard_title`
  default English is now "Keyboard" (was "Keyboard appearance") and
  `theme_keyboard_supporting` is shortened to "Match app theme follows the app
  theme. Light, Dark and Black give the keyboard its own neutral colors."
- Every practice field now uses `HexPracticeCard` instead of the framed
  `OutlinedTextField`: Settings Home/Keyboard, Setup's Try page (still gated
  on Material Keyboard being chosen, focusing the field when ready) and the
  new Theme, Keyboard languages and Download languages cards.
- `theme_keyboard_supporting` now explains that Light, Dark and Black give
  the keyboard its own colors whatever the app theme is (and a key colors
  preset still overrides the keyboard theme).
- Translations: all 479 default translatable keys (467 strings and 12
  plurals), including the new keyboard-theme, practice-card and preview
  strings, the updated `theme_keyboard_title` ("Keyboard") and
  `theme_keyboard_supporting`, are translated across all 20 locales (English
  default plus the 19 locale folders); the removed
  `settings_keyboard_theme_classic` string is gone from every locale file.

### Removed

- Default English string `settings_keyboard_theme_classic` ("Classic"),
  replaced by the independent Light/Dark/Black options (removed from the
  default English file and all 19 locale files).

### Fixed

- The adaptive launcher foreground and monochrome glyph layers are scaled to
  0.86 around the 108dp viewport centre so the key cluster no longer looks
  oversized in the launcher; the white plate, glyph colours and round icon
  sharing the foreground are unchanged.

## [0.1.42] - 2026-12-29

### Added

- Settings › Theme › Theme mode gained Black, which forces the dark scheme
  and overlays true-black pages and near-black elevated surfaces while
  keeping the generated dark accent roles, matching Material Notes. The
  keyboard follows it: Match app theme draws a true-black keyboard surface
  with near-black keys, modifiers and pop-ups, while Classic uses its night
  neutral keys on a true-black keyboard and page.
- New default English string `theme_black` ("Black"), translated across all
  20 locales.
- Shared Compose UI kit (`ui/HexUi.kt`): one `HexScaffold`/`HexTopBar`
  (720dp cap, 16dp padding, 24dp section rhythm, optional bottom action bar),
  `HexSection`/`HexIntro`, segmented `HexCard`/`HexCards` stacks that compute
  card corners from the rows actually shown, `HexRow`/`HexClickableRow`,
  `HexSwitchRow`/`HexRadioRow`/`HexCheckboxRow`, `HexSlider`, the shared
  `ChoiceSheet`, `HexInfoCard`, `HexPreviewSurface` and `HexDocument`.

### Changed

- Setup and every Settings page now use the shared UI kit for one coherent
  look: Labs, App language, Privacy labs and the licence-file list moved from
  single cards with in-card dividers to the same segmented 16dp card stacks as
  Keyboard/Theme; page intros use one paragraph style; Theme drops its nested
  column and Text size gains a preview surface above the slider; Setup uses
  the kit scaffold with 16dp padding, a framed practice field, a grouped
  welcome status block, a kit-styled language-pack suggestion card and
  consistent bottom actions, with auto-advance shortened from 800 ms to
  600 ms.
- Disabled settings rows (last enabled keyboard language, unavailable dynamic
  color, Material You seed swatches) dim uniformly to 38% alpha and expose
  disabled semantics instead of using colour alone.
- About, the words-file review screen (`WordsSheet`) and the Key click,
  Keypress vibration, Delete words when held and SwiftKey words row files now
  use the shared Compose UI kit: About replaces its 28dp cards with
  `HexSection`/`HexCards` 16dp segmented cards and a `HexInfoCard`
  description, kit link rows and an RTL-safe 48dp contact row; the words
  review screen uses `HexScaffold` with kit switches, rows, sections and
  info cards, RTL-safe clash radios and end-aligned wrapping buttons; the row
  files use `HexSwitchRow`, `HexSlider` and `HexRow`/`HexClickableRow` with
  consistent 16dp padding and no in-card dividers. All states, links,
  preference wiring and strings are unchanged; no new strings.
- Translations: all 472 default translatable keys (460 strings and 12
  plurals) are translated across all 20 locales (English default plus the 19
  locale folders), including `theme_black` ("Black").

### Fixed

- Keyboard › Typing no longer breaks its rounded card corners when Autocorrect
  or Clipboard history (and their conditional rows) change: the card stack
  computes card positions from the actual rows, removing the `typingCount`
  arithmetic precedence bug. Conditional dividers in Labs are gone.
- The Classic keyboard palette now follows Settings › Theme mode instead of
  only the phone's night setting, and the emoji panel's theme follows the
  keyboard palette's dark state, so forced dark and Black no longer show a
  light picker inside a dark keyboard.
- The app window background and system-bar polarity follow the resolved
  theme from launch (including Black and forced dark/light), avoiding a
  system-palette flash on cold start.

## [0.1.41] - 2026-12-28

### Added

- Settings › Keyboard gained the standard controls that had lived in Labs:
  Show suggestions and Double-space for period switches in Typing; Clipboard
  history with Keep copied items for (shown only while history is on), the
  Words row (opens the words-file review screen explicitly), Key click
  switch with its volume slider shown only while on, Keypress vibration
  strength, Hold delay, Keyboard tools, and Emoji suggestions/search/favourites
  in Keys & feedback. Labs is now grouped into Keyboard, Typing, Keys &
  feedback, and Menu & strip sections and keeps only experimental rows; all
  preference keys are unchanged.
- New preferences: `suggestions` (default true; off hides word suggestions
  and next words while the strip keeps its hint, menu, chevron, tools and
  Undo chip, and swipe typing still types), `doubleSpacePeriod` (default
  true; off, a double space is just spaces), and `keySound` (default true;
  off silences key clicks while `keyClickVolume`/`keyClickPercent` stay as
  before, and moving the volume slider chooses a custom level).
- Settings › Theme › Keyboard appearance now holds the Keyboard theme row
  and the Key colors switch and Color row moved from Labs, with a supporting
  line explaining that Match app theme follows Theme color, Material You and
  Theme mode while a key colors preset overrides the keyboard theme. Theme is
  grouped into Theme, Theme color, Keyboard appearance and Text size.
- Settings › Keyboard languages ends with a row opening Download languages,
  the packs page; the packs page and rows opening it are now named
  "Download languages" (`settings_languages`), while Keyboard languages and
  the keyboard menu's Languages chooser use "Keyboard languages".
- Deleting an installed language pack now asks "Delete <language>?" with
  Delete/Cancel first. Licence pages show friendly titles for known licence
  files (raw file name fallback), and Settings top app bar titles can wrap to
  two lines. About external links show a toast instead of failing silently
  when no app can open them. Settings › Keyboard › Typing › Words opens the
  words-file review screen (with a guidance card when opened without a file;
  external VIEW/SEND filters unchanged).
- Keyboard menu root rows: Keyboard settings (opens Settings › Keyboard), Clipboard
  and Languages, with Back returning to the root; the Languages chooser ends with
  Add languages…, which opens Settings › Languages (language packs) via a new
  `PAGE_LANGUAGES` launch extra. The root page title is now "Keyboard menu"
  (default string `keyboard_menu_tools` updated). The strip's closed-menu label is
  now tappable/focusable and opens the keyboard menu root directly, and submenu
  titles show a small back arrow (the root title is plain non-tappable text).
- Strip Undo chip: while an autocorrection can be reverted, a compact Undo button
  appears beside the menu label regardless of the Keyboard tools lab or the
  suggestions showing, and disappears when no undo is available.
- Clipboard page: the current clip gets a quiet visible "Current" label; deleting
  the live current row now reads "Clear clipboard" and asks for confirmation at
  the bottom before clearing the system clipboard, while stored rows still delete
  immediately from history only. Empty and limit notes now say unpinned items
  expire automatically and pins stay (no hardcoded retention time).
- 48dp touch targets: strip tool/slot/close/expand controls and Action Bar cells
  expand their touch areas (including a vertical band below the strip/Action Bar
  rows and hit-rect expansion) without changing the drawn layout or height.
- Polish language pack: Polski downloads as an HXTM v3 pack (`lang-packs-4/pl.zip`,
  listed in `typing-packs.json`), built from upstream Hex iOS `pl.hextm` and
  `pl.capitals` plus `pl.valid` converted from iOS's `pl.validb` word list.
  Polish's standard QWERTY layout holds its nine diacritics on the base letters
  (a→ą, c→ć, e→ę, l→ł, n→ń, o→ó, s→ś, z→ź/ż); setup suggests the pack for Polish
  phones, and Polish appears in Settings › Languages, Keyboard languages and
  the language chooser once its pack is installed.

### Changed

- Settings › Theme seed presets now wrap in a FlowRow grid so all 22 seeds are
  visible across lines; while Material You disables seeds, each swatch itself
  dims along with its label and the selected ring stays.
- Setup language-pack suggestion: dismissal is persisted per language code in
  the setup preferences so it does not return on every fresh launch, and its
  action row wraps with FlowRow at 320dp or large fonts. Keyboard tools'
  supporting copy now names Clipboard.
- Action bar: Menu is pinned outside the horizontally scrollable tool row on the
  chevron's side (left-anchored pinned left; mirrored pinned right), so the nine
  default tools no longer hide Menu/Settings off-screen; the remaining tools still
  scroll with fading edges and mirror order. Undo, Redo, Copy and Paste now dim
  (alpha 0.45) and stop taking taps while unavailable, refreshing on history,
  selection and primary-clipboard changes. Copy needs a selection; Paste needs a
  primary clip.
- Setup and settings copy: replaced the leftover dictation wording in setup
  (welcome title, try step) and settings (expand button, SwiftKey layout,
  hardware keyboard) with typing-only wording; the welcome title is now
  "Type in any app, privately." and the try step invites typing or swiping.
- Setup flow: a normal launch opens Home once setup is complete; setup pages
  are no longer stored, so "Run setup again" cannot leave the next launch in
  setup. On a ready first page Done is the primary button and Try it is
  secondary, the enable step keeps advancing when the keyboard is already
  enabled (but Back from Try stays on the first page), and Back/Up work on
  every page (first page returns Home when setup was re-run, otherwise leaves
  the app).
- Setup practice: the try field has a label, isn't focused and doesn't bring up
  the keyboard until Material Keyboard is chosen, shows a prominent Choose
  Material Keyboard button with a supporting line otherwise, and is disabled
  until then; the settings practice field is now labelled instead of only
  showing a placeholder.
- Copy consistency: Hold space and language-switching lines no longer imply a
  space-bar hold always switches languages, clipboard retention text no longer
  hard-codes 24 hours (it stays the default), the privacy policy now says
  clipboard history is on by default while the other Labs are off, and the
  Labs learning lines name Reset touch learning instead of a removed row.
- Keyboard languages are now only those with an HXTM v3 typing model: English
  (bundled) plus the downloadable Spanish, German, French, Italian, Norwegian
  Bokmål, Polish and Portuguese packs. Removed the layout-only Russian, Hungarian,
  Swedish and Turkish layouts and the Labs Arabic layout option, along with the
  Labs Hungarian QWERTY and Arabic layout toggles; those letters no longer type
  as tapped without a model.

- Translations: all 471 default translatable keys (459 strings and 12 plurals)
  are translated across all 20 locales (English default plus the 19 locale
  folders), including the onboarding, chrome, settings, language-pack, licence
  and Polish strings added or changed since 0.1.40.

### Removed

- Removed the default strings `arabic_layout`, `arabic_layout_detail`,
  `hungarian_qwerty`, `hungarian_qwerty_detail`, `keyboard_numbers_label_arabic`
  and `keyboard_letters_label_arabic`; translated copies in the locale files stay
  for a later locale cleanup.
- Removed the default string `setup_skip` ("Skip for now"); Done replaces it on
  the try page. Locale copies stay for the later locale cleanup.

### Fixed

- Rotating the phone while the keyboard is open now rebuilds the input view
  so orientation-dependent sizes (strip height, key rows, emoji sizing) follow
  the new configuration instead of keeping the construction-time orientation.

## [0.1.40] - 2026-12-27

### Added

- Keyboard theme: Settings › Theme › Keyboard theme chooses Match app
  theme (default) or Classic. Match app theme draws the keyboard in a
  Material You palette from the app theme (seed colour, Dynamic colour
  approximated from the system accent on Android 12+, light/dark/system
  theme mode), applied across the keyboard background, keys and modifiers,
  the action (enter) key, popups, suggestion strip, Action Bar, Hex menu,
  Clipboard page, emoji search, emoji panels and one-handed mode, and the
  navigation bar matches it. Classic keeps the previous neutral light/dark
  colours. Labs › Keyboard › Key colors presets still override the key
  colours. The in-keyboard views rebuild live when the theme preferences
  or the system night mode change.

### Fixed

- Clipboard ordering: the unpinned (recent) group is sorted by copy time
  newest first, with the current clip winning equal timestamps and a live
  clip without a timestamp last, while pinned items still always come
  first; an old pinned item that is unpinned (copy time refreshed) now
  sorts above an older live current clip instead of sitting below it.

## [0.1.39] - 2026-12-27

### Changed

- Launcher icon: new white-plate blue key logo (user-supplied artwork),
  with adaptive foreground and monochrome layers and a round icon.
- Hex menu: the page title is left-aligned while choosing regardless of
  which side the expand button is on.
- Expand button: the close X shows only while the Hex menu is choosing;
  with the Action Bar open the button stays the rotating chevron.
- Action Bar: Keyboard › Action bar position works again. "Above
  suggestions" (default) gives the Action Bar its own row above the
  suggestion strip and grows the keyboard upward; "Overlay" slides it
  inline over the strip with the keyboard height unchanged.
- Clipboard: pinned items always come before the current/latest clip:
  pinned rows keep their stored order, then recent rows newest first, and
  the current clip is marked in its own group.

## [0.1.38] - 2026-12-27

### Changed

- Action Bar: now shown inline in the suggestion strip's row, on the
  strip side of the expand button (mirrored with the chevron), in both
  placement modes, so opening or closing it never changes the keyboard's
  height and its background no longer pops. The expand button becomes an
  X while the bar is open or the Hex menu is choosing. Opening the Hex
  menu hides the inline bar while choosing and restores the stored state
  when it closes.
- Hex menu: the current page's title (e.g. Clipboard) shows inline with
  the close X, in Unbounded medium; tapping the title goes back a page,
  and the menu label uses the same style.
- Clipboard: pinned rows are highlighted in the modifier colour; the
  current/latest clip is no longer highlighted (still ordered first and
  announced as Current).

## [0.1.37] - 2026-12-25

### Changed

- Action Bar tools no longer show a circle pill around the icons: the
  icons are bare, with only a transient pressed circle, and the active
  one-handed tool shows a small underline bar.
- Opening the keyboard menu no longer hides the expanded Action Bar.
- Removed the Clipboard and Keyboard languages rows from the menu root.
- Removed the "Done" label while the menu is open (the chevron and Back
  close it) and removed the voice/mic placeholder from the strip.
- One-handed mode: blank-side controls (move left, move right, exit) are
  now actually visible. The capsule had been clipped by the root padding;
  the blank side is now a real panel margin with a centered capsule at
  higher elevation. New hand-holding-phone one-handed icon.
- Clipboard: trash-can delete icon (the backspace erase icon stays on the
  key). Unpinning an old pinned item now keeps it and moves it to the top
  of the recent list with its timestamp refreshed, instead of deleting it.
- Translations cleaned: 442 keys across all 20 locales.
- Removed the Fluent UI credit and license (`licenses/fluent.txt`).

## [0.1.36] - 2026-12-24

### Fixed

- Selected Action Bar tool pill not drawing (GradientDrawable state
  drawables were built empty through a shadowed helper) — the one-handed
  tool icon was invisible when active; the pressed pill now draws too.

### Changed

- Clearer one-handed icon (keyboard outline with keys on one side; the
  concept is adapted from Fluent UI System Icons, MIT, credited in
  `licenses/credits.txt` with `licenses/fluent.txt`).
- Clipboard page Clear moved to the very bottom (its confirm question and
  Cancel/Clear actions are at the bottom too), and pinned rows are tinted
  with the sheet colour so they stand apart from recent rows.
- Action Bar above-suggestions show/hide is now a simple clipped 180ms
  slide-up (collapsing slides back down) with no fade.

## [0.1.35] - 2026-12-24

### Added

- One-handed mode: redesigned icon (shifted keyboard with thumb); the
  controls capsule now sits at the bottom of the blank side with Move
  keyboard left (`ic_arrow_left`), Move right (`ic_arrow_right`) and Exit,
  a high-contrast modifier fill and rim, the button for the current side
  disabled, and a 300ms tap guard after entering. Fixed the one-handed
  tool icon becoming invisible when active (explicit selected state on the
  button, pill and icon, with `state_selected` first in the state lists).
- IME-side undo/redo history: edits are recorded at the engine edit
  primitives (batched commit/delete/replace; paste is undoable) and
  undo/redo apply through delete + commit with validation, falling back to
  the context-menu action and then Ctrl+Z / Ctrl+Y. History is invalidated
  on field change, manual selection, compose path and secure fields, and
  the Action Bar undo/redo tools dim when unavailable.
- Settings › Labs gains "Keep copied items for" (1 hour / 24 hours / 7 days
  / Never) with immediate purge and refresh.
- Keyboard menu root page with navigation rows (Keyboard languages,
  Clipboard), an "Action bar" section with simple tool toggle rows, a
  separate Reorder tools subpage with 48dp arrows, Reset tools, and
  parent-aware Back. Removes the repeated header and the dead Feedback
  page; toggles update in place.
- Translations updated across all 20 locales (444 keys; 9 new, 3 changed,
  6 removed).

### Changed

- Action Bar expanded state persists across keyboard close, field change
  and rebuild (`actionBarOpen` preference); opening the menu or emoji
  hides it only temporarily and closing restores the saved state. Row-mode
  expand/collapse now uses a single 200ms decelerating animator driving
  translationY, alpha and the chevron, starting after the row is laid out,
  on a hardware layer, hidden at the end, with no animation while hiding.
- Clipboard page decluttered to compact single-row tiles (48dp, one-line
  preview, 40dp inline image thumbnails, 48dp pin/delete buttons, current
  tile highlighted; hint, counts, badges and footer removed). Default
  retention is now 24 hours (was 1 hour); pinned items are always kept.

## [0.1.34] - 2026-12-23

### Added

- One-handed mode redesigned: an 80% floating panel with rounded corners,
  rim, elevation and a bottom gap, a single control capsule with
  switch-side and expand icons at 48dp, a 200ms slide animation, tap the
  blank area to exit, automatic exit in landscape, and TalkBack
  announcements. Settings › Keyboard gains "One-handed mode" and a "Side"
  picker; new `ic_switch_side` and `ic_expand` icons (Lucide, ISC).
- Downloadable HXTM language packs for the six original Hex languages:
  English is bundled by default and Spanish, German, French, Italian,
  Norwegian Bokmål and Portuguese download as HXTM v3 zips from the
  `lang-packs-4` GitHub Release. Settings › Languages lists Download,
  Cancel, Delete and Retry with progress; the setup screen suggests a
  matching pack for the phone's system language; the keyboard language
  picker and chooser are availability-aware; deleting a pack prunes its
  pinned and enabled layout. `INTERNET` is declared only for
  user-initiated downloads; the privacy policy and README are updated.
- Translations updated for all new and changed strings across the 20 UI
  locales (441 keys).

### Changed

- The Action Bar row now sits above the suggestion strip, with its own row
  between the strip and the keys (the overlay option is unchanged in
  Settings › Keyboard).

## [0.1.33] - 2026-12-23

### Added

- Action Bar mirrors to the other side of the keyboard, with an Expand side
  option: when placed on the right the chevron shows `<` in the collapsed
  state, tool order, alignment and scrolling are mirrored, and the side can
  be switched live.
- Tool strip polish: selected tool pill, divider, and edge fade.
- Redesigned icons for copy, clipboard, paste and one-handed mode
  (Lucide-derived, ISC licensed and credited) plus a new pin icon.
- Clipboard history now keeps copied texts and images (up to 20 recent and
  20 pinned): pinned items are permanent, unpinned items expire after 1 hour.
  Each tile has visible pin/unpin and delete buttons, and the current clip
  tile shows the typed text or image.
- Clipboard limit note and clearer plurals/counts, with updated empty and
  off states.

### Changed

- Clipboard history is on by default, with a Labs toggle; the first copy
  after enabling history is kept.
- Fixed image clip paste and coercion, and reset the secure/no-learning
  field state when leaving the field.
- Translations updated for the action bar and clipboard strings in all UI
  locales.

## [0.1.32] - 2026-12-21

### Added

- Action Bar placement setting (Settings › Keyboard › Action bar position):
  Above the keyboard (default, its own row between the suggestion strip and
  the keys) or Over the suggestions (slides over the strip as before).
- Keyboard languages row in the Tools menu, opening the language chooser
  for the enabled languages (including nested in Tools).

### Changed

- Restored Hex's original bundled typing models: the seven HXTM v3 languages
  (English, Spanish, German, French, Italian, Norwegian Bokmål, Portuguese)
  ship in the APK again, with layout-only keyboards for Russian, Hungarian,
  Swedish and Turkish and the Arabic layout as a Labs option. The added
  language packs, pack downloads, the Language packs settings page, the
  setup pack suggestion and the MTKB model format are removed; `INTERNET` is
  no longer declared (the app requests only `VIBRATE`).
- Number row is off by default; turn it on in Settings › Keyboard.
- Action Bar tools can be shown or hidden and reordered (↑/↓) from the
  Tools menu, with a reset to the default order and visibility.
- Icon set normalized: 24dp outlined vectors with a consistent 1.8dp
  stroke (copy, lock, check, cancel, keyboard, shift, caps lock and the
  rest of the action/utility set), plus accessibility fixes.
- Full app UI overhaul to the collection Material 3 Expressive spec: new
  startup and onboarding screens, settings shell and every page, segmented
  settings cards, About hub, Words review sheet, motion tokens, 720dp
  maximum content width, and auto-mirrored RTL icons.
- Prediction improvements: unigram backfill, frequent-unigram and dynamic
  starter fallbacks for unknown previous words, Devanagari danda and
  Arabic/Urdu punctuation handling, and Turkish-aware casing and
  previous-word handling.
- Translations updated for the action bar, UI overhaul and new strings in
  all 20 UI locales; dead language-pack strings removed.

### Fixed

- Action Bar chevron overlapping the suggestion text in the overlay
  placement.
- Keyboard menu Done/Back button leaving the wrong page.
- One-handed mode long-press handling.
- About description no longer mentions downloading language packs.

### Removed

- Language pack manager, pack installer, `typing-packs.json` index, the
  `packs.yml` workflow, the `settings_languages` string and the unused
  settings page entry.

## [0.1.31] - 2026-12-21

### Added

- Multi-language selection: several keyboard languages can be enabled at
  once (`enabled_layouts`), with a Keyboard languages settings page showing
  the active language, per-language enabled switches, and a guard keeping
  at least one language on. Holding the space bar opens a language chooser
  that cycles or picks among the enabled languages, and deleting an
  installed language pack prunes it from the enabled languages.
- Translations for the new keyboard language selection strings in all 19
  UI locales.

### Changed

- Rebuilt the ten model-only language packs as `lang-packs-3` (Arabic,
  Bengali, Hindi, Indonesian, Dutch, Polish, Russian, Turkish, Urdu,
  Vietnamese) with denser bigrams: the gain filter was removed, minimum
  pair count is 5, and word pairs are roughly 3–5× larger with higher
  successor coverage (for example Dutch 26.5%, Polish 46.5%).
- Improved next-word predictions: unigram backfill up to 3 suggestions,
  frequent-unigram fallback for an unknown previous word, dynamic
  sentence/clause starters for every language, Devanagari danda and
  Arabic/Urdu punctuation handling, and Turkish-aware letter casing.

## [0.1.30] - 2026-12-20

### Fixed

- Combining marks (Devanagari, Bengali and Urdu vowel signs, nukta, halant,
  anusvara and other Mn/Mc/Me marks) now count as word characters in typing
  tokens, key gating, predictions, autocorrect, previous-word context,
  delete-slide boundaries, adaptive-touch labels, personal/imported word
  lists and hardware typing, so normal words no longer reset the word or
  lose suggestions. Digits keep their previous word-boundary behavior.
- Indonesian's legacy system locale code `in` is now aliased to `id` in the
  automatic layout and the setup language-pack suggestion.
- Deleting the installed language pack that is pinned as the keyboard
  layout now clears the layout preference back to Automatic.
- Changing Keyboard › Keyboard layout now reconfigures the visible keyboard
  rows, language and suggestions immediately instead of waiting for refocus.

### Changed

- Corrected changelog and style notes to match Material You behavior: the
  seed row is disabled while Material You (dynamic color) is on, so a seed
  can only be selected with Material You off and keeps it off.

## [0.1.29] - 2026-12-20

### Added

- Unbounded Variable typography for display, headline, and titleLarge slots
  (and their Emphasized counterparts); Inter remains for titleMedium/titleSmall,
  body, and label slots, and native keyboard chrome stays Inter.
- Ten new theme seed presets (sepia, olive, ocean, rose, lavender, paper,
  moss, slate, wisteria, sand), bringing the picker to the collection's 22
  presets; yellow is the default `#FFC107` seed and amber `#FFB300`.
- Translated names for all 22 seed presets in all 19 UI locales.

### Changed

- `compileSdk` uses the AGP 9 DSL (`release(37)` with minor API level 1).
- Docs: icon inventory, Unbounded/Inter typography, and 22 seed presets.

## [0.1.28] - 2026-12-16

### Added

- Bundled privacy policy document (`app/src/main/assets/privacy-policy.txt`),
  shown in the in-app privacy policy page instead of the fallback statement.

### Changed

- Completed theme and About translations for all 19 UI locales.

## [0.1.27] - 2026-12-16

### Added

- Settings › About page: centered app mark, name, and version; description,
  Privacy (in-app privacy policy and libraries & licenses), Support
  (Buy Me a Coffee, GitHub Sponsor, more ways), whole-card More Material
  Apps link, four-icon Contact row, and copyright footer. Links open with
  an implicit view intent and need no new permissions.
- Shared stock `ModalBottomSheet` choice sheet (no drag handle,
  `shapes.sheetTop`) for theme mode, keyboard layout, keyboard height, key
  color, hold delay, and hold space.

### Changed

- Settings rewritten to stock Material 3 components: `ListItem` rows in
  stock cards, stock `Switch`, `Slider` (no color overrides),
  `HorizontalDivider`, stock `AlertDialog` confirmations, and M3 type scale
  section headers. Removed the legacy custom row/card/text helpers.
- Labs row files (key click, vibration, held delete words, imported words)
  and the words-file review sheet migrated to the same stock components and
  theme tokens.
- App language and Languages pack pages keep full-page `ListItem` layouts;
  the Languages download/progress actions use stock buttons.
- Removed the unused `interBold` font-family val; the static Inter Bold
  file remains bundled and checksum-pinned by `verifyInter`.
- Recorded about brand/contact icons in `STYLE.md` §10 and documented the
  settings/About patterns in `docs/style-notes.md`.

## [0.1.26] - 2026-12-16

### Added

- Material 3 Expressive theme foundation for setup and settings: HCT
  schemes generated with Material Color Utilities (`SchemeTonalSpot`,
  `SchemeMonochrome` for monochrome), light/dark/system theme mode,
  Dynamic Color on Android 12+, 12 spectrum seed presets (default amber
  `#FFC107`), and a text-size control with a live sample preview.
- Settings › Theme page with a stock `ModalBottomSheet` theme-mode picker,
  Material You switch, horizontally scrolling seed swatches, and text-size
  slider. The seed row is disabled while Material You is on; selecting a
  seed (possible only with Material You off) keeps Material You off.
- Full M3 type scale with all 15 Emphasized variants on Inter, plus the
  bundled static Inter Bold font (both fonts checksum-pinned by
  `verifyInter`).

### Changed

- Setup screen restyled with stock Material 3 components and typography
  tokens instead of custom 14dp-shape buttons and 34sp headings.
- Settings, words-file sheet, and labs slider chrome use theme roles so the
  dark and seed schemes apply across Compose surfaces.
- Recorded the collection-required Material Color Utilities dependency in
  `DESIGN.md`, and documented Material Keyboard's custom keyboard chrome,
  key color palettes, and outlined icon set as deviations in `STYLE.md` §10
  and `docs/style-notes.md`.

## [0.1.25] - 2026-12-16

### Added

- Three new language packs listed in `typing-packs.json` and available
  from Settings › Languages: Hindi (`hi`), Bengali (`bn`) and Urdu (`ur`),
  model-only MTKB v1 packs hosted in the `material-keyboard-models`
  `lang-packs-2` release. All 16 packs are now listed in the index.
- Devanagari (हिन्दी), Bengali (বাংলা) and Urdu (اردو) keyboard layouts:
  three 12/11/10 letter rows for each, with the common consonants and all
  vowel signs on the keys and the remaining alphabet letters, independent
  vowels, nukta forms, hamza seats and signs in long-press hold families.
- Setup suggests the pack matching the phone's system language for Hindi,
  Bengali and Urdu (`hi`, `bn`, `ur`).
- All 17 typing languages (English plus 16 packs) now have layouts.

## [0.1.24] - 2026-12-16

### Added

- Seven new language packs listed in `typing-packs.json` and available from
  Settings › Languages: Arabic (`ar`), Indonesian (`id`), Dutch (`nl`),
  Polish (`pl`), Russian (`ru`), Turkish (`tr`) and Vietnamese (`vi`). They
  are model-only MTKB v1 packs hosted in the `material-keyboard-models`
  `lang-packs-2` release (the existing six packs stay in `lang-packs-1`).
- Typing models for Russian, Turkish and Arabic, and Arabic is now a normal
  always-available layout instead of a Labs option; the obsolete Arabic
  layout Labs toggle was removed.
- Indonesian, Dutch, Polish and Vietnamese QWERTY layouts, with Polish
  diacritics and Vietnamese `đ`/tone holds; long Vietnamese vowel holds split
  into readable pop-up rows.
- Setup suggests the pack matching the phone's system language for the new
  languages (`id`, `nl`, `pl`, `vi`, `ru`, `tr`, `ar`) as well as the
  existing ones.
- `scripts/build-typing-packs.py --verify` validates all index entries and
  verifies the locally sourced packs, skipping remote-only packs.

## [0.1.23] - 2026-12-16

### Changed

- Renamed the typing model format from HXTM v3 (`.hextm`) to MTKB v1
  (`.mtkb`): magic `MTKB` and version 1, with the rest of the binary layout
  unchanged. The reader accepts MTKB v1 only.
- Rebuilt the six downloadable language packs as `<code>.mtkb` plus their
  existing sidecar files, with new sizes and SHA-256 checksums in
  `typing-packs.json` and refreshed `SHA256SUMS`.
- The pack installer accepts model-only packs and requires `<code>.mtkb`;
  missing `.valid`, `.capitals` and `.spellings` sidecars are optional.

## [0.1.22] - 2026-12-16

### Changed

- Toolchain modernization: Android Gradle Plugin 9.4.1, Gradle 9.6.1,
  Compose compiler plugin 2.2.10 with AGP built-in Kotlin, Compose BOM
  2026.11.01, activity-compose 1.13.0, compileSdk 37 (minor API 2),
  targetSdk 37, and Java 17.
- The Gradle wrapper was removed; CI provisions Gradle 9.6.1.
- Minimum supported Android version lowered from Android 12 (API 31) to
  Android 8.0 (API 26), with compatibility fallbacks for typeface
  fallback, window insets, navigation-bar appearance, and vibration.
- Release workflow follows the collection contract: tag-triggered release
  builds, validated version and `versionCode`, apkanalyzer size summary,
  APK/AAB signature checks, SHA-256 checksums, and optional manual GitHub
  Release publishing from `CHANGELOG.md` notes.

### Added

- `SHA256SUMS` alongside the release APK and AAB.
- `CHANGELOG.md`.

[Unreleased]: https://github.com/material-apps/material-keyboard/compare/v0.1.43...HEAD
[0.1.43]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.43
[0.1.42]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.42
[0.1.41]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.41
[0.1.40]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.40
[0.1.39]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.39
[0.1.38]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.38
[0.1.37]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.37
[0.1.36]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.36
[0.1.35]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.35
[0.1.34]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.34
[0.1.33]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.33
[0.1.32]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.32
[0.1.31]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.31
[0.1.25]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.25
[0.1.24]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.24
[0.1.23]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.23
[0.1.22]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.22
