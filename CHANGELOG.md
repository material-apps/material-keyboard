# Changelog

All notable changes to Material Keyboard are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Pre-1.0 releases use the `0.1.x` line; `versionCode` is `10000 + patch` for `0.1.x`.

## [Unreleased]

No unreleased changes yet.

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

[Unreleased]: https://github.com/material-apps/material-keyboard/compare/v0.1.23...HEAD
[0.1.23]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.23
[0.1.22]: https://github.com/material-apps/material-keyboard/releases/tag/v0.1.22
