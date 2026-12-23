# Material Keyboard

A typing-only Android keyboard: tap and swipe typing with autocorrection
and next-word suggestions, clipboard history, and emoji — with no voice
input, no microphone permission, and no network access.

## Features

- Tap typing with autocorrection and next-word predictions for English,
  Spanish, German, French, Italian, Norwegian Bokmål and Portuguese
  (bundled HXTM v3 word-pair models, memory-mapped from assets).
- Swipe typing on the same models, with personal-dictionary words and
  imported word lists.
- Layouts for the seven languages above, plus layout-only keyboards
  (Russian, Hungarian, Swedish, Turkish, and Arabic as a Labs option)
  whose letters type as tapped.
- Multi-language keyboards: turn several of those languages on in
  Settings › Keyboard languages and hold the space bar to switch between
  them; the space bar shows the active language.
- Number row: off by default, turned on in Settings › Keyboard.
- Action Bar placement: Above suggestions (default, its own row above the
  strip) or Over the suggestions, mirrored to either side with a live
  Expand side switch (the collapsed chevron flips, and tool order,
  alignment and scrolling mirror). Tools can be shown or hidden and reordered in the
  keyboard's Tools menu. Copy, clipboard, paste and one-handed icons are
  redesigned (Lucide-derived, ISC licensed; see `docs/style-notes.md`).
- Clipboard history (on by default; toggle in Labs) for copied texts and
  images: up to 20 recent items plus 20 pinned (pinned are permanent,
  unpinned expire after 1 hour), a current-clip tile showing typed text or
  image, and visible pin/unpin and delete buttons on each tile. Also
  includes an emoji panel with search and favourites, hardware-keyboard
  support, and inline autofill suggestions from password managers.
- Material 3 Expressive setup/settings theme with HCT seed schemes
  (22 presets), light/dark/system mode, Dynamic Color on Android 12+,
  Unbounded and Inter typography, and a text-size control with live preview.
- Stock Material 3 settings rows, shared bottom-sheet choice pickers, and
  an About page with privacy, support, contact, and license links.
- 20 UI locales supported by the collection's locale infrastructure, with
  an in-app language picker (System default or any of the 20 languages).
  Missing strings fall back to English.

There is no dictation: the app declares no `RECORD_AUDIO` permission and
makes no network requests. Everything — typing models, emoji data, your
words and clipboard history — stays on the device.

## Known limitation

The bundled typing data is about 35 MB (Hex's original seven bundled
languages), which makes the APK roughly 38 MB and exceeds the collection's
10 MB APK target. Trimming the models is planned later; functionality
comes first.

## Permissions

- `VIBRATE` — haptic key feedback.

The app declares no network permission and has no analytics, ads,
tracking, or background network use.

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
