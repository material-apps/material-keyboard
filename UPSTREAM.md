# Upstream

This repository is an Android typing-only port derived from the upstream
Hex project:

- Upstream repository: https://github.com/anomalyco/hex
- Upstream branch: `dev`
- Pinned commit: `3c6589b3d9acc3aa86aa38c4d270c67f60186f84`
- Pinned commit date: 2026-12-12

Android typing-only port; voice excision completed (stage 2). The
imported tree is the upstream `android/` subtree, renamed and
repackaged as `com.materialapps.keyboard` (formerly packaged
upstream). Stage 1 removed the standalone voice, native, feedback and
preview code mechanically; stage 2 completed the excision in the
retained code: the `Spoken` layout enum moved to the typing package,
the voice bar, speech menu, diagnostics and dictation-insert paths
were removed from the IME, settings and tests, and the words-file
import keeps its terms/replacements storage without any speech
application. No retained Kotlin file references the deleted speech
classes.

Excluded from the import (not vendored):

- `android/benchmark/`
- `android/play/`
- `android/scripts/`

Only `app/src/main` and `app/src/test` are kept from the upstream
source sets.

## License

Upstream Hex is MIT licensed:

Copyright (c) 2026 Christopher Langton

The full upstream MIT license text is included in
`THIRD_PARTY_NOTICES.md` and copied to `licenses/hex-MIT.txt`.
This port as a whole is distributed under GPLv3 (see `LICENSE`),
with the retained third-party notices under `app/src/main/assets/licenses/`.

## Model format

The bundled typing models remain in the upstream HXTM v3 format (`.hextm`).

The Polish pack (`typing-packs/pl/`) comes from upstream Hex iOS
(`ios/HEXKeyboard/TypingModel/`): `pl.hextm` and `pl.capitals` are copied
unmodified from the upstream `dev` branch (HXTM v3, language `pl`), and
`pl.valid` is converted from iOS's `pl.validb` HXVB v1 membership list
(525,089 sorted unique words) to the Android newline-delimited `.valid`
sidecar; it carries no numeric costs, like English's. `pl.spellings` is
absent. The pack is repackaged as `pl.zip` by our packs workflow alongside
the Android languages.
