# Material Keyboard

A typing-only Android keyboard: tap and swipe typing with autocorrection
and next-word suggestions, clipboard history, and emoji — with no voice
input and no microphone permission. English is bundled; other language
packs download only when you choose.

## Features

- Tap typing with autocorrection and next-word predictions for English
  (bundled HXTM v3 word-pair model, memory-mapped from assets).
- Downloadable language packs for the other seven HXTM v3 languages:
  Spanish, German, French, Italian, Norwegian Bokmål, Polish and Portuguese
  (Polish's model comes from upstream Hex iOS).
  Each pack adds that language's HXTM v3 model, autocorrect, next-word
  suggestions and swipe typing; packs are listed in `typing-packs.json`
  and hosted as GitHub Releases assets under `lang-packs-4`.
- Every keyboard language has an HXTM v3 typing model (English is bundled;
  the other seven download on request). There are no layout-only languages
  without a model, and no Labs Arabic layout; Polish's standard QWERTY layout
  holds its nine diacritics on the base letters.
- Swipe typing on the bundled and downloaded models, with
  personal-dictionary words and imported word lists.
- Multi-language keyboards: turn installed/downloaded languages on in
  Settings › Keyboard languages and hold the space bar to switch between
  them; the space bar shows the active language. Uninstalled model
  languages are not selectable until their pack is installed, and
  deleting a pack clears its pinned layout and enabled entry.
- Settings › Download languages (the packs page) lists the built-in English
  keyboard and the seven downloadable packs with size,
  download/percentage/cancel, installed and delete states; deleting a pack
  asks "Delete <language>?" with Delete/Cancel first. Settings › Keyboard
  languages holds the active and enabled languages and ends with a row
  linking to Download languages; the keyboard menu's Languages chooser ends
  with Add languages…, which opens the packs page. The setup screen suggests
  a pack when the phone's system language matches one, stays silent for
  English or unsupported languages, and remembers a dismissal across fresh
  launches for that language code.
- Settings › Keyboard is grouped into Layout, Typing and Keys & feedback.
  New Typing toggles: Show suggestions (default on; off hides word
  suggestions and next words while the strip keeps its hint, menu, chevron,
  tools and Undo chip, and swipe typing still types), Double-space for
  period (default on; off, a second space adds a space), plus Swipe typing,
  Autocorrect, Personal dictionary, Words (opens the words-file review
  screen), and Clipboard history with Keep copied items for shown only while
  history is on. New Keys & feedback controls: Key click switch (default on;
  off silences key clicks, and the existing volume slider sets a custom level
  instead of the phone's while on), Key press vibration strength, Hold delay,
  Keyboard tools, emoji suggestions/search/favourites, key pop-ups and
  haptics. Labs keeps only experimental rows in grouped sections (Keyboard,
  Typing, Keys & feedback, Menu & strip). The keyboard rebuilds its views
  when rotated while open so strip heights, key rows and emoji sizes follow
  the new orientation.
- Number row: off by default, turned on in Settings › Keyboard.
- Action Bar: Keyboard › Action bar position offers Above suggestions
  (default: its own row above the suggestion strip, growing the keyboard
  upward while suggestions stay visible) and Overlay (inline over the
  strip, keyboard height unchanged). Mirrored to either side with a live
  Expand side switch (the chevron flips, and tool order, alignment and
  scrolling mirror). The expanded Action Bar stays open when the keyboard
  closes or the field changes; the expand button is a rotating chevron
  (the close X shows only while the Hex menu is choosing, and submenu titles
  show a back arrow). Menu is pinned outside the scrolling tool row on the
  chevron side; tools can be shown or hidden in the keyboard's Keyboard menu
  (an Action bar section, plus Keyboard settings, Clipboard and Languages
  rows; a separate Reorder tools page and Reset tools; while the Hex menu is
  choosing the Action Bar hides so the page title shows left-aligned beside
  the close X, and it returns when the menu closes). Undo, Redo, Copy and
  Paste dim when unavailable. Copy, clipboard, paste,
  one-handed and directional icons are redesigned (custom outline and
  Lucide-derived, ISC licensed; the one-handed icon is a hand holding a
  phone; see `docs/style-notes.md`).
- One-handed mode: an 80% floating panel snapped to either side with
  rounded corners, a control capsule vertically centred in the blank side
  with move-left, move-right and exit controls, a 200ms slide animation,
  tap the blank area to exit, automatic exit in landscape, and TalkBack
  announcements. Settings › Keyboard has "One-handed mode" and a "Side"
  picker (Right-handed default / Left-handed).
- Clipboard history (on by default; toggle in Settings › Keyboard › Typing)
  for copied texts and images: up to 20 recent items plus 20 pinned (pinned
  always stay; unpinned expire after 24 hours by default, with 1 hour,
  24 hours, 7 days or Never under Keep copied items for), pinned items always
  first then recent newest first (the current clip shows a quiet "Current"
  label and is named "Current" for TalkBack, not highlighted, and is never
  hoisted above pinned items), and a
  compact single-line list with pin/unpin and trash delete buttons
  (pinned rows highlighted in the modifier colour) plus Clear at the
  bottom; the live current row's delete says "Clear clipboard" and confirms
  before clearing Android's clipboard, while a stored row's delete removes
  only its history entry. Unpinning an old pinned item refreshes its copy time
  so it moves to the top of the recent list, above an older current
  clip, instead of expiring. Also
  includes an emoji panel with search and
  favourites, hardware-keyboard support, and inline autofill suggestions
  from password managers.
- Undo/Redo in the Action Bar backed by the keyboard's own IME-side edit
  history (paste included), with a fallback to the editor's undo action or
  Ctrl+Z / Ctrl+Y; history resets on field change, manual cursor move, and
  secure fields, and the tools dim when there is nothing to undo or redo.
  Autocorrection undo also appears as a compact strip Undo chip beside the
  menu label even when Keyboard tools are off or suggestions are showing.
- Material 3 Expressive setup/settings theme with HCT seed schemes
  (22 presets shown in a wrapping grid; swatches dim while Material You makes
  them unavailable), system/light/dark/black theme mode, Dynamic Color on
  Android 12+, Unbounded and Inter typography, and a text-size control with
  live preview. Black forces the dark scheme and overlays true-black pages
  and near-black elevated surfaces while keeping the generated dark accents.
  The Activity window background follows the resolved theme (including Black)
  from launch, and system bars match it. Settings › Theme opens with a live
  Keyboard preview card, drawn with the same palette and key-colour overrides
  as the IME and updating as the settings below change, and is grouped into
  four sections: App theme (Theme mode and Material You, then the 22-seed
  Theme color grid), Keyboard, Text size, and the practice card at the bottom.
- Keyboard under Settings › Theme: Keyboard theme offers Match
  app theme (default; draws the keyboard's Material You palette from the
  app's seed colour, Dynamic colour and light/dark/black mode) or its own
  neutral Light, Dark and Black palettes independent of the app's Theme mode
  (Light uses the day neutral colours, Dark the night colours, Black the
  night colours on a true-black keyboard and page). Key colors (moved from
  Labs) offers keyboard-only presets that override the keyboard theme. The
  keyboard background, keys, modifiers, suggestion strip, Action Bar, Hex
  menu, Clipboard page, popups, emoji search and panels all follow the
  palette; Black mode uses a true-black keyboard with near-black keys and
  modifiers. The emoji panel's theme follows the keyboard palette's dark
  state, so it matches forced dark and Black modes. The keyboard updates
  with the seed, Material You, theme mode, keyboard theme and system night
  mode.
- Stock Material 3 settings rows and a shared Compose UI kit (`ui/HexUi.kt`:
  scaffold/top bar, segmented 16dp cards, rows, switches, sliders, shared
  bottom-sheet choice pickers and the `HexPracticeCard` practice text box)
  used across Setup, every Settings page, About and the words review screen.
  The remade practice card is a tonal note card with a borderless multiline
  field, placeholder and clear button, shown on Setup's Try page, Settings
  Home/Keyboard and at the bottom of the Theme, Keyboard languages and
  Download languages pages. About has privacy, support, contact, and
  license links (a Toast says when no app can open a link). Licence files
  have friendly titles, and every settings top app bar title can wrap to two
  lines. Words files open in the review screen from Files, mail, the share
  sheet, or Settings › Keyboard › Typing › Words.
- 20 UI locales supported by the collection's locale infrastructure, with
  an in-app language picker (System default or any of the 20 languages).
  The 472 existing default translatable entries (460 strings and 12 plurals),
  including the action bar, one-handed mode, clipboard retention, menu,
  undo/redo, keyboard theme, onboarding, settings, language-pack and licence
  strings, are translated across all 20 locales; the new keyboard-theme,
  practice and preview default English strings fall back to English until
  translated.

There is no dictation: the app declares no `RECORD_AUDIO` permission.
Everything you type, your words, clipboard history and the bundled English
typing data stay on the device. The `INTERNET` permission is used only for
a language pack you choose to download; there are no analytics, ads,
tracking, accounts, or background network use.

## Language packs

English is bundled in the APK. The other seven HXTM v3 languages
(Spanish, German, French, Italian, Norwegian Bokmål, Polish and Portuguese)
are built from the source files in `typing-packs/<code>/` and published as
deterministic ZIP files by `.github/workflows/packs.yml` to the
`lang-packs-4` GitHub Release of this repository. The app lists them in
`app/src/main/assets/typing-packs.json` with each pack's size, SHA-256,
HTTPS release URL and `hxtm-v3` engine. Polish's `pl.hextm` and
`pl.capitals` come from upstream Hex iOS (`pl.validb`'s membership list is
converted to the Android newline-delimited `pl.valid`); its pack is about
9.8 MB because that validity list has 525k words, and it downloads only
when chosen.

Downloads are strictly user-initiated from Settings › Download languages or
the setup suggestion. Each download must match the index's size and SHA-256,
is unpacked from a flat whitelist of `<code>.hextm` (required) plus
optional `.valid`, `.capitals` and `.spellings`, and is stored in the app's
private `files/typing-packs/<code>/` directory. Deleting a pack removes its
files and cached model. `scripts/build-typing-packs.py` builds the packs
with stored (uncompressed) entries and fixed timestamps; `--verify`
rebuilds them and compares every index entry. The source model files are
the same HXTM v3 originals from upstream Hex.

## Known limitation

The bundled English typing data is about 4 MB; the APK is about 8 MB. The
other language models are downloaded only when chosen, so they stay
separate from the APK and the app can keep the collection's size target.

## Permissions

- `VIBRATE` — haptic key feedback.
- `INTERNET` — only user-initiated language-pack downloads from the
  `lang-packs-4` GitHub Release. No analytics, accounts, ads, or background
  network use; the app sends no personal data in the request.

## Requirements

Android 8.0 (API 26) or newer.

## Build

Releases are built by GitHub Actions only (`.github/workflows/release.yml`,
JDK 17, AGP 9.4.1, compileSdk 37, Compose BOM 2026.11.01,
`gradle assembleRelease bundleRelease`). This repository has no Gradle
wrapper; CI provisions Gradle 9.6.1. There is no local release build step.
Release signing uses CI secrets (`ANDROID_KEYSTORE_*`).

## Versioning and releases

Material Keyboard is pre-1.0 and uses the `0.1.x` version line. The version
name and code live at the top of `app/build.gradle.kts` (`appVersionName` and
`appVersionCode`); for `0.1.x`, `versionCode = 10000 + patch` (for example
`0.1.22` is code `10022`).

Pushing a `v0.1.x` tag (for example `v0.1.22`) runs the `Release` workflow,
which builds the signed release APK and AAB, checks sizes and signatures,
writes `SHA256SUMS`, and uploads them with the R8 mapping as the
`material-keyboard-release` workflow artifact. A public GitHub Release is
only created by manually dispatching the `Release` workflow from the tagged
commit with `publish=true`; its assets are the APK and `SHA256SUMS`, with
notes from `CHANGELOG.md`. The R8 mapping stays in the workflow artifact.
Language packs are published separately to the `lang-packs-4` release by
`.github/workflows/packs.yml`; they are not APK assets.

## License and upstream

This app is GPLv3 (see `LICENSE`). The Material Keyboard app icon and
branding are original to this project (not Hex's): the white-plate blue
key logo is user-supplied artwork, shipped as adaptive foreground and
monochrome layers (with a white plate in day and night); both glyph layers
are scaled to 0.86 around the viewport centre so the key cluster sits
comfortably inside the adaptive-icon safe zone. It is a typing-only
port of the Android app from upstream Hex
(https://github.com/anomalyco/hex), pinned at commit
`3c6589b3d9acc3aa86aa38c4d270c67f60186f84` — see `UPSTREAM.md`.
Upstream Hex is MIT licensed, Copyright (c) 2026 Christopher Langton;
the full MIT text is in `THIRD_PARTY_NOTICES.md` and
`licenses/hex-MIT.txt`. Retained third-party data/audio/font licenses
and the HXTM model corpus/data credits (Google Books Ngram Viewer,
Leipzig Corpora Collection, SCOWL, RLA-ES, Nasjonalbiblioteket, Norsk
ordbank, ParlaIbero, LDNOOBW) are under
`app/src/main/assets/licenses/` (see `credits.txt`).
