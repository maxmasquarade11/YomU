<div align="center">
  <img src="assets/yomu-icon.svg" alt="YomU" width="104" />
  <h1>YomU</h1>
  <p>Android manga reader built on the Tachiyomi/Mihon ecosystem.</p>
  <p>
    <a href="CHANGELOG.md"><img src="https://img.shields.io/badge/version-1.0.3-blue" alt="Version" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84" alt="Android" /></a>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7f52ff" alt="Kotlin" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-lightgrey" alt="License" /></a>
  </p>
  <p>Russian version: <a href="README.ru.md">README.ru.md</a></p>
</div>

YomU reads manga, manhwa and comics from user-added sources. It supports the current Keiyoushi
extension repository format (`index.pb`) and includes a reader, library, history, updates,
downloads, statistics and local/remote backups.

## Overview

| Area | Summary |
|---|---|
| **Reader** | Paged (RTL/LTR/vertical) and continuous/webtoon modes, double pages, splitting, border crop, colour filters, custom brightness, tap zones, volume keys, dynamic cover-accent slider, rounded navigation bar and chapters sheet. |
| **Library** | Grid and list layouts, categories, hidden categories, search, filters, sorting, continue reading card, redesigned manga details header, configurable quick-read button side (left/right). |
| **Recents & Updates** | Two-tab segmented switcher (History and Updates), grouped sub-chapters, swipe actions, library update timestamp. |
| **Sources & Extensions** | Material 3 source and extension cards, clean collapsed peek bar and M3 pill tab highlight, saved search chips in parser browse, Keiyoushi `index.pb` and legacy JSON repositories, automatic trust for Keiyoushi-signed extensions, redesigned repositories screen (one-tap Keiyoushi preset, copy/paste, confirmation prompt for `tachiyomi://add-repo` links). |
| **Themes** | Material 3 Expressive and MaterialKolor schemes across light, dark, AMOLED and colored themes with separated surface container and outline roles. |
| **Statistics** | Bento grid layout with key reading metrics and breakdown cards. |
| **Updates** | Automatic daily and manual GitHub Releases check, ABI-aware APK selection and download without a 2-minute timeout, one-time changelog sheet per version. |

## Stack

| Component | Version / Detail |
|---|---|
| Package | `app.yomu` |
| Minimum Android | 8.0 (API 26) |
| Compile SDK | 37.2 |
| Kotlin / Gradle / AGP | 2.4.21 / 9.9.3 / 9.5.3 |
| UI | Jetpack Compose (`Material 3 Expressive`, `MaterialKolor 6.1.0`), XML Views |
| Images | Coil 3 (`coil-compose`) |
| DI | Koin 4.2.2 |
| Key AndroidX | `appcompat 1.8.0`, `constraintlayout 2.2.1`, `recyclerview 1.4.0`, `swiperefreshlayout 1.2.0`, `browser 1.10.0`, `window 1.5.1` |

## Adding Keiyoushi extensions

1. Open **Browse** (Russian UI: **Поисковик**).
2. Open **Extensions** (Russian UI: **Расширения**).
3. Open the menu and select **Extension repos** (Russian UI: **Репозитории расширений**).
4. Tap **Add repo** (Russian UI: **Добавить репозиторий**) and paste:

   ```text
   https://github.com/keiyoushi/extensions/raw/repo/index.pb
   ```

5. Confirm, return to **Extensions** and wait for refresh.

YomU reads `index.pb` directly; `repo.json` and `index.min.json` are not required.

## Performance

- **Startup:** splash screen holds removed, log directory and notification channel initialization moved off the main thread, redundant `MultiDex.install` removed.
- **Database:** WAL mode with `synchronous = NORMAL`, `temp_store = MEMORY`, `cache_size = -8000` and `busy_timeout = 5000`.
- **120 Hz scrolling:** eliminated per-frame `bigTitleView.measure()` and scroll-time preference reads, set `setItemViewCacheSize(20)` on primary lists, cached theme colors/icons/layout params in ViewHolders, deferred hidden chapter inflation in Recents.
- **Memory:** cover memory cache capped at 10% of heap; decoded reader page bitmaps released offscreen and on close.

Measured at 120 Hz (`8.33 ms` frame budget), comparing `1.0.2` baseline vs final build:

| Metric | Baseline | Final `1.0.2` |
|---|---|---|
| Cold start (avg, 3 runs) | `1140 ms` | `899 ms` (min `649 ms`) |
| Idle memory (`TOTAL PSS`) | `105.4 MB` | `79.7 MB` |
| Browse scroll (CPU `p50 / p90 / p95 / p99`) | `8 / 15 / 16 / 65 ms` | `5 / 8 / 12 / 44 ms` |
| Recents scroll (CPU `p99`) | `125 ms` | `69 ms` |
| Library -> Reader (CPU `p50 / p90 / p95 / p99`) | `6 / 14 / 15 / 61 ms` | `5 / 7 / 8 / 16 ms` |

## Download

Download the universal APK from [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).
Included ABIs: `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`.

```bash
adb install -r YomU-1.0.3-universal.apk
```

## Build from source

Requirements: JDK 25 and Android SDK with compileSdk 37.2.

```bash
cd Sources/YomU
./gradlew :app:assembleStandardRelease
```

On Windows:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-25"
cd Sources\YomU
.\gradlew.bat :app:assembleStandardRelease
```

Output: `Sources/YomU/app/build/outputs/apk/standard/release/app-standard-universal-release.apk`.

Release signing uses a local keystore configuration outside the repository. Release builds require `-PyomuSigningDir=<path>` (or `-PyomuAllowDebugReleaseSigning=true` for local unsigned testing).

Run unit tests with:

```bash
cd Sources/YomU
./gradlew :app:testStandardDebugUnitTest
```

## Project structure

```text
Sources/YomU/      Android application sources (Kotlin, Jetpack Compose, XML)
CHANGELOG.md, CHANGELOG.ru.md  Release notes (EN / RU)
LICENSE, NOTICE    License and third-party notices
```

## Notes

- Some third-party native libraries use 4 KB ELF alignment. 16 KB page-size devices are not qualified.
- YomU is built on the open-source Tachiyomi/Mihon ecosystem. Extensions and sources belong to their respective authors; see `LICENSE` and `NOTICE`.

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE).
