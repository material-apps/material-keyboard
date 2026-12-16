# Material Keyboard

A typing-only Android keyboard: tap and swipe typing with autocorrection
and next-word suggestions, clipboard history, and emoji — with no voice
input, no microphone permission, and no network use beyond user-initiated
language pack downloads.

## Features

- Tap typing with autocorrection and next-word predictions for English
  (bundled HXTM word-pair model, memory-mapped from assets), with Spanish,
  German, French, Italian, Norwegian Bokmål and Portuguese available as
  optional language packs.
- Swipe typing on the same models, with personal-dictionary words and
  imported word lists.
- Layouts for the seven languages above, plus layout-only keyboards
  (Russian, Hungarian, Swedish, Turkish, and Arabic as a Labs option)
  whose letters type as tapped.
- Clipboard history (Labs), emoji panel with search and favourites,
  hardware-keyboard support, and inline autofill suggestions from
  password managers.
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
  `lang-packs-1` GitHub release. No analytics, accounts, ads, or
  background network use; casting is not needed.

## Language packs

English is bundled in the APK (about 8.3 MB). The other six languages are hosted as
GitHub Releases assets under the tag `lang-packs-1`
(`https://github.com/material-apps/material-keyboard/releases/tag/lang-packs-1`,
one `<code>.zip` per language) and listed in
`app/src/main/assets/typing-packs.json`. Download packs from Settings ›
Languages, or accept the suggestion shown on the setup screen when the
phone's system language has a pack. Downloading is strictly
user-initiated, verified against the index's size and SHA-256, and once
installed the files live in the app's private
`files/typing-packs/<code>/` directory and are loaded instead of bundled
assets; deleting a pack removes it from the layout picker. The pack
source files live in `typing-packs/<code>/` in this (GPLv3) repository,
and `scripts/build-typing-packs.py` builds the deterministic zips.

## Build

Releases are built by GitHub Actions only (`.github/workflows/release.yml`,
JDK 17, `./gradlew assembleRelease bundleRelease`). There is no local
build step. Release signing uses CI secrets (`ANDROID_KEYSTORE_*`).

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
