# Material Keyboard

A typing-only Android keyboard: tap and swipe typing with autocorrection
and next-word suggestions, clipboard history, and emoji — with no voice
input, no microphone permission, and no network use.

## Features

- Tap typing with autocorrection and next-word predictions for English,
  Spanish, German, French, Italian, Norwegian Bokmål and Portuguese
  (bundled HXTM word-pair models, memory-mapped from assets).
- Swipe typing on the same models, with personal-dictionary words and
  imported word lists.
- Layouts for the seven languages above, plus layout-only keyboards
  (Russian, Hungarian, Swedish, Turkish, and Arabic as a Labs option)
  whose letters type as tapped.
- Clipboard history (Labs), emoji panel with search and favourites,
  hardware-keyboard support, and inline autofill suggestions from
  password managers.

There is no dictation: the app declares no `RECORD_AUDIO` permission and
makes no network requests. Everything — typing models, emoji data, your
words and clipboard history — stays on the device.

## Known limitation

The bundled typing data is about 35 MB, which currently exceeds the
collection's 10 MB APK target. Trimming the models is planned later;
functionality comes first.

## Build

Releases are built by GitHub Actions only (`.github/workflows/release.yml`,
JDK 17, `./gradlew assembleRelease bundleRelease`). There is no local
build step. Release signing uses CI secrets (`ANDROID_KEYSTORE_*`).

## License and upstream

This app is GPLv3 (see `LICENSE`). It is a typing-only port of the
Android app from upstream Hex
(https://github.com/anomalyco/hex), pinned at commit
`3c6589b3d9acc3aa86aa38c4d270c67f60186f84` — see `UPSTREAM.md`.
Upstream Hex is MIT licensed, Copyright (c) 2026 Christopher Langton;
the full MIT text is in `THIRD_PARTY_NOTICES.md` and
`licenses/hex-MIT.txt`. Retained third-party data/audio/font licenses
are under `app/src/main/assets/licenses/`.
