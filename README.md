# Material Keyboard

A typing-only Android keyboard: tap and swipe typing with autocorrection
and next-word suggestions, clipboard history, and emoji — with no voice
input, no microphone permission, and no network use beyond user-initiated
language pack downloads.

## Features

- Tap typing with autocorrection and next-word predictions for English
  (bundled MTKB v1 word-pair model, memory-mapped from assets), with 16
  more typing languages available as optional language packs: Spanish,
  German, French, Italian, Norwegian Bokmål, Portuguese, Arabic,
  Indonesian, Dutch, Polish, Russian, Turkish, Vietnamese, Hindi,
  Bengali and Urdu. Next-word suggestions backfill with common unigrams,
  cover sentence and clause starters in every language, and use the
  rebuilt denser `lang-packs-3` bigram models for the ten newer packs.
- Multi-language keyboards: turn several languages on in Settings ›
  Keyboard languages and hold the space bar to switch between them; the
  space bar shows the active language and deleting a pack removes it from
  the enabled languages.
- Swipe typing on the same models, with personal-dictionary words and
  imported word lists.
- Layouts for the 17 typing languages above (English plus the 16 packs),
  including Arabic, Russian, Turkish, Hindi, Bengali and Urdu; Hungarian
  and Swedish layouts type as tapped.
- Clipboard history (Labs), emoji panel with search and favourites,
  hardware-keyboard support, and inline autofill suggestions from
  password managers.
- Material 3 Expressive setup/settings theme with HCT seed schemes
  (22 presets), light/dark/system mode, Dynamic Color on Android 12+,
  Unbounded and Inter typography, and a text-size control with live preview.
- Stock Material 3 settings rows, shared bottom-sheet choice pickers, and
  an About page with privacy, support, contact, and license links.
- 20 UI locales supported by the collection's locale infrastructure, with
  an in-app language picker (System default or any of the 20 languages).
  Translations beyond the existing locales are being completed in
  follow-up updates; missing strings fall back to English.

There is no dictation: the app declares no `RECORD_AUDIO` permission.
No analytics, ads, tracking or background network use are included.
The `INTERNET` permission is declared only for user-initiated language
pack downloads in Settings › Languages (or the setup suggestion); all
typing data, your words and clipboard history stay on the device.

## Permissions

- `VIBRATE` — haptic key feedback.
- `INTERNET` — only user-initiated language pack downloads from the
  `lang-packs-1` and `lang-packs-3` GitHub releases. No analytics,
  accounts, ads, or background network use; casting is not needed.

## Language packs

English is bundled in the APK (about 8.3 MB). The other 16 languages are
hosted as GitHub Releases assets, one `<code>.zip` per language, and listed
in `app/src/main/assets/typing-packs.json`:

- The original six (Spanish, German, French, Italian, Norwegian, Portuguese)
  are under the `lang-packs-1` tag of this repository.
- The ten newer model-only packs (Arabic, Bengali, Hindi, Indonesian, Dutch,
  Polish, Russian, Turkish, Urdu, Vietnamese) are rebuilt with denser
  bigrams under the `lang-packs-3` tag of the
  `material-apps/material-keyboard-models` repository (replacing the
  earlier `lang-packs-2` packs).

Download packs from Settings › Languages, or accept the suggestion shown
on the setup screen when the phone's system language has a pack.
Downloading is strictly user-initiated, verified against the index's size
and SHA-256, and once installed the files live in the app's private
`files/typing-packs/<code>/` directory and are loaded instead of bundled
assets; deleting a pack removes it from the layout picker and the enabled
keyboard languages. The six original
pack source files live in `typing-packs/<code>/` in this (GPLv3) repository,
and `scripts/build-typing-packs.py` builds the deterministic zips; `--verify`
checks every index entry and rebuilds those local six byte-for-byte. Models
use the Material Keyboard `.mtkb` format (MTKB v1, not AOSP-compatible).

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
notes taken from `CHANGELOG.md`. The R8 mapping stays in the workflow
artifact.

## License and upstream

This app is GPLv3 (see `LICENSE`). The Material Keyboard app icon and
branding are original to this project (not Hex's). It is a typing-only
port of the Android app from upstream Hex
(https://github.com/anomalyco/hex), pinned at commit
`3c6589b3d9acc3aa86aa38c4d270c67f60186f84` — see `UPSTREAM.md`.
Upstream Hex is MIT licensed, Copyright (c) 2026 Christopher Langton;
the full MIT text is in `THIRD_PARTY_NOTICES.md` and
`licenses/hex-MIT.txt`. Retained third-party data/audio/font licenses
are under `app/src/main/assets/licenses/`.
