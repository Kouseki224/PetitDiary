<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="PetitDiary" width="120" height="120" />

<h1>PetitDiary</h1>

[简体中文](README.md) · **English**

A local-first harvest diary and collection companion for *Petit Planet* (星布谷地)

[![License](https://img.shields.io/badge/license-AGPL--3.0--only-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%2010%2B%20%C2%B7%20PC%20planned-informational.svg)](#requirements)
[![Downloads](https://img.shields.io/github/downloads/Kouseki224/PetitDiary/total?label=downloads&color=2ea44f)](https://github.com/Kouseki224/PetitDiary/releases)
![QQ Group](https://img.shields.io/badge/QQ%20Group-1134472532-12B7F5)

</div>

---

## About

**PetitDiary** is an unofficial, local-first companion app for *Petit Planet* players. The Android version ships first, and a desktop version is planned. With screen-capture permission, it recognizes harvest notifications, keeps a local catalog and diary, and builds stats, history, and radiant screenshots.

> Unofficial fan-made project. Not affiliated with, authorized by, or endorsed by the game's developer or publisher. Game names, catalog data, icons, characters, and other game assets remain the property of their respective rights holders.

## Quick Facts

- Package: `io.github.kouseki224.petitdiary`
- Current platform: Android 10+ (API 29+), `arm64-v8a`; desktop version planned (see [Desktop version](#desktop-version-still-cooking))
- Local-first: recognition and storage run on-device by default
- License: AGPL-3.0-only
- Scope: screen recognition and local records only; no auto-clicking, no reading, injecting, or modifying game process memory or network packets

## Download

Current Android builds are published on [GitHub Releases](https://github.com/Kouseki224/PetitDiary/releases), with an `arm64-v8a` (Android 10+) APK, SHA-256 and release notes. To build from source, see [docs/BUILD.md](docs/BUILD.md).

## Desktop version: planned

The Android app remains the priority. A Windows desktop version is planned, but development has not started yet — there is no timeline, download, or installer available.

We plan to bring the same local recognition, catalog, stats, and radiant collection experience to desktop, tailored to capture from the PC game client. If you have ideas or use cases, let us know via [GitHub Issues](https://github.com/Kouseki224/PetitDiary/issues) or the QQ group `1134472532`.

> The desktop version is only planned for now and is not scheduled or committed.

## Features

- **Local recognition & records**
  - Offline PP-OCRv6 text recognition with catalog matching
  - Frame merging, deduplication, and a pending list for low-confidence/conflicting results
  - Optional HUD, shore-target, and icon fallback models; failures fall back gracefully
- **Catalog & statistics**
  - Backpack catalog, quality sorting, radiant records, and showcase
  - Today / 7-day / monthly / all-time / per-session stats
  - History editing, manual entry, and deletion
  - History profit overview: all-time / monthly / 7-day / custom ranges with estimated coins and average value across fishing, bug catching, and shore gathering
- **Radiant screenshots**
  - Manual entry and OCR-assisted screenshot upload
  - Edit, delete, choose time, and link to harvest events
  - Collection and share cards
- **Profiles & permissions**
  - Multiple UID profiles isolated locally (profile matching uses a salted local hash; full UID is stored on-device for display only and never uploaded)
  - Permission onboarding, notifications, and a floating quick-control window
- **Data & backup**
  - Local Room database; JSON export/import for harvest records (source UID included; import preview and source-profile mismatch prompts)
  - No login, ads, analytics, or crash-reporting SDKs; lightweight cached announcements; updates are silently checked at launch at most once every 24 hours and only prompt when a newer version is available, or checked manually in Settings
- **Privacy**
  - All recognition runs locally; see [PRIVACY.md](PRIVACY.md)

## Screenshots

| Home | Detailed stats | Backpack & showcase | Session history |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-home.jpg" width="170" alt="Home"> | <img src="docs/screenshots/02-stats.jpg" width="170" alt="Detailed stats"> | <img src="docs/screenshots/03-backpack.jpg" width="170" alt="Backpack and showcase"> | <img src="docs/screenshots/04-session.jpg" width="170" alt="Session history"> |

## Requirements

- JDK 17
- Android SDK Platform 37 / Build Tools 37.0.0
- Gradle 9.6.1 (wrapper included)
- Python 3 (repository asset/encoding verification script)

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
./gradlew :app:regressionTest
```

See [docs/BUILD.md](docs/BUILD.md) for signing, release builds, CI, and test details.

## Open Source & Safety

- Independent fan project with no affiliation to the game's rights holders, MaaPetit, or PetitMeow.
- Screen recognition and local recording only; no simulated input, auto-play, or reading/injecting/modifying game process memory or network packets.
- Local-first by default; no ads, online account system, analytics, or crash reporting SDK. Announcements are fetched from a static GitHub JSON file on launch or manual refresh; GitHub Releases is checked silently at launch at most once every 24 hours and only prompts when a newer version is available, with no background polling; you can also tap "Check for updates" in Settings.
- Free and open source under AGPL-3.0-only; please do not pay third parties for the app.
- Bundled catalog data, icons, theme images, and sample screenshots come from game/community sources and are **not** covered by the project's AGPL license. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Documentation

- [docs/BUILD.md](docs/BUILD.md) — build, signing, and CI
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — modules, data flow, and permissions
- [docs/RECOGNITION.md](docs/RECOGNITION.md) — OCR and auxiliary model pipeline
- [docs/TESTING.md](docs/TESTING.md) — automated tests and device checklist
- [docs/RELEASE.md](docs/RELEASE.md) — release, CI, and pre-release testing workflow
- [docs/ANNOUNCEMENTS.md](docs/ANNOUNCEMENTS.md) — lightweight announcement JSON schema and publishing
- [PRIVACY.md](PRIVACY.md) — privacy and permission notes
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — third-party code, models, and assets
- [CONTRIBUTING.md](CONTRIBUTING.md) — contribution guide

## Community & Feedback

- QQ group: `1134472532`
- Issues: [GitHub Issues](https://github.com/Kouseki224/PetitDiary/issues)

When reporting recognition issues, include device model, Android version, app version, and reproduction steps. **Mask UIDs, nicknames, chat content, and other personal information before uploading screenshots or logs.**

## Acknowledgements

- [PetitMeow](https://github.com/huanxin886/PetitMeow) (AGPL-3.0-only): HUD, shore-target, and icon fallback model assets
- [MaaPetit](https://github.com/architect9331/MaaPetit) (AGPL-3.0-only) and PetitMeow: public recognition references
- [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) (Apache-2.0) / [MaaCommonAssets](https://github.com/MaaXYZ/MaaCommonAssets) (MIT): PP-OCRv6 models and dictionary
- [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT)
- AndroidX / Jetpack Compose / Material 3 / Room / Kotlin (Apache-2.0)

## License

Source code is licensed under **[AGPL-3.0-only](LICENSE)**. Third-party notices are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
