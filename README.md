<div align="center">
  <img src="assets/yomu-icon.svg" alt="YomU" width="104" />
  <h1>YomU</h1>
  <p>Android manga, manhwa, and comics reader built on the Tachiyomi/Mihon ecosystem.</p>
  <p>
    <a href="https://github.com/maxmasquarade11/YomU/releases/latest"><img src="https://img.shields.io/github/v/release/maxmasquarade11/YomU?style=flat-square&label=release&color=2563eb" alt="Release" /></a>
    <a href="https://github.com/maxmasquarade11/YomU/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/maxmasquarade11/YomU/ci.yml?style=flat-square&label=build" alt="Build" /></a>
    <a href="https://github.com/maxmasquarade11/YomU/releases"><img src="https://img.shields.io/github/downloads/maxmasquarade11/YomU/total?style=flat-square&color=059669" alt="Downloads" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square" alt="Android 8.0+" /></a>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7f52ff?style=flat-square" alt="Kotlin 2.4" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-6b7280?style=flat-square" alt="Apache 2.0" /></a>
  </p>
  <p>
    <a href="https://github.com/maxmasquarade11/YomU/releases/latest"><img src="https://img.shields.io/badge/Download-Latest%20APK-111827?style=for-the-badge" alt="Download latest APK" /></a>
  </p>
  <p>
    <strong>English</strong> · <a href="README.ru.md">Русский</a>
  </p>
  <p>
    <a href="#overview">Overview</a> ·
    <a href="#performance">Performance</a> ·
    <a href="#adding-keiyoushi-extensions">Extensions</a> ·
    <a href="#download">Download</a> ·
    <a href="#technical-details">Build</a>
  </p>
</div>

---

YomU reads manga, manhwa, and comics from user-added sources, with direct support for Keiyoushi `index.pb` extension repositories, local and remote backups, downloads, tracking, and reading statistics.

## Overview

| Area | Summary |
|---|---|
| **Reader** | Paged (RTL/LTR/vertical) and webtoon modes, spreads, splitting, border crop, filters, tap zones, dynamic cover-accent slider. |
| **Library** | Grid/list views, categories and hidden categories, redesigned manga header, continue reading card, configurable quick-read button side. |
| **Recents & Updates** | Two-tab History/Updates switcher, expandable sub-chapters, swipe actions, last-updated timestamp. |
| **Sources & Extensions** | Material 3 cards, saved search chips, `index.pb` and JSON repos, one-tap Keiyoushi preset, copy/paste, confirmation for `tachiyomi://add-repo` links. |
| **Themes** | Material 3 Expressive and MaterialKolor across light, dark, AMOLED, and colored palettes. |
| **Statistics** | Bento grid layout with key reading metrics and breakdown cards. |
| **Updates** | Daily and manual GitHub Releases checks, ABI-aware APK selection without a 2-minute timeout, one-time changelog sheet. |

## Performance

| Cold start (avg) | Idle memory (`TOTAL PSS`) | Library → Reader (`p99`, 120 Hz) |
| :---: | :---: | :---: |
| `1140 ms` → **`899 ms`** (min `649 ms`) | `105.4 MB` → **`79.7 MB`** | `61 ms` → **`16 ms`** |

<details>
<summary>Detailed benchmarks and optimizations</summary>

- **Startup:** splash screen holds removed, log directory and notification channel initialization moved off the main thread, redundant `MultiDex.install` removed.
- **Database:** WAL mode with `synchronous = NORMAL`, `temp_store = MEMORY`, `cache_size = -8000`, and `busy_timeout = 5000`.
- **120 Hz scrolling:** eliminated per-frame `bigTitleView.measure()` and scroll-time preference reads, set `setItemViewCacheSize(20)` on primary lists, cached theme colors/icons/layout params in ViewHolders, and deferred hidden chapter inflation in Recents.
- **Memory:** cover memory cache capped at 10% of heap; decoded reader page bitmaps released offscreen and on close.

Measured at 120 Hz (`8.33 ms` frame budget), comparing `1.0.2` baseline vs final build:

| Metric | Baseline | Final `1.0.2` |
|---|---|---|
| Cold start (avg, 3 runs) | `1140 ms` | `899 ms` (min `649 ms`) |
| Idle memory (`TOTAL PSS`) | `105.4 MB` | `79.7 MB` |
| Browse scroll (CPU `p50 / p90 / p95 / p99`) | `8 / 15 / 16 / 65 ms` | `5 / 8 / 12 / 44 ms` |
| Recents scroll (CPU `p99`) | `125 ms` | `69 ms` |
| Library → Reader (CPU `p50 / p90 / p95 / p99`) | `6 / 14 / 15 / 61 ms` | `5 / 7 / 8 / 16 ms` |

</details>

## Adding Keiyoushi extensions

1. Open **Browse** (Russian UI: **Поисковик**).
2. Expand **Extensions** (Russian UI: **Расширения**).
3. Tap the **Extension repos** icon in the toolbar (Russian UI: **Репозитории расширений**).
4. Use the one-tap Keiyoushi preset or tap **Add repo** and paste:

   ```text
   https://github.com/keiyoushi/extensions/raw/repo/index.pb
   ```

5. Confirm, return to **Extensions**, and wait for refresh.

> [!TIP]
> YomU reads `index.pb` directly; `repo.json` and `index.min.json` are not required. You can also add Keiyoushi with one tap from the Extension repos screen.

## Download

Download the universal APK from [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest) (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`).

```bash
adb install -r YomU-1.0.4-universal.apk
```

Release history: [CHANGELOG.md](CHANGELOG.md) · [CHANGELOG.ru.md](CHANGELOG.ru.md)

## Technical details

<details>
<summary>Stack</summary>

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

</details>

<details>
<summary>Build from source and tests</summary>

Requirements: JDK 25 and Android SDK with compileSdk 37.2.

```bash
cd Sources/YomU
./gradlew :app:assembleStandardRelease -PyomuSigningDir=/path/to/signing
```

On Windows:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-25"
cd Sources\YomU
.\gradlew.bat :app:assembleStandardRelease -PyomuSigningDir=C:\path\to\signing
```

Output: `Sources/YomU/app/build/outputs/apk/standard/release/app-standard-universal-release.apk`.

Release signing uses a local keystore configuration outside the repository. Release builds require `-PyomuSigningDir=<path>` (or `-PyomuAllowDebugReleaseSigning=true` for local unsigned testing).

Run unit tests with:

```bash
cd Sources/YomU
./gradlew :app:testStandardDebugUnitTest
```

</details>

<details>
<summary>Project structure</summary>

```text
Sources/YomU/                  Android application sources (Kotlin, Jetpack Compose, XML)
.github/workflows/ci.yml       Continuous integration workflow
CHANGELOG.md, CHANGELOG.ru.md  Release notes (EN / RU)
LICENSE, NOTICE                License and third-party notices
```

</details>

> [!NOTE]
> - Some third-party native libraries use 4 KB ELF alignment. 16 KB page-size devices are not qualified.
> - YomU is built on the open-source Tachiyomi/Mihon ecosystem. Extensions and sources belong to their respective authors; see [LICENSE](LICENSE) and [NOTICE](NOTICE).

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE).
