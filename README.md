<div align="center">
  <img src="assets/yomu-icon.svg" alt="YomU" width="104" />
  <h1>YomU</h1>
  <p>Open-source Android manga, manhwa, and comics reader — a Material 3 Expressive Tachiyomi/Mihon alternative.</p>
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
    <a href="#screenshots">Screenshots</a> ·
    <a href="#adding-keiyoushi-extensions">Extensions</a> ·
    <a href="#download">Download</a> ·
    <a href="#faq--privacy">FAQ</a> ·
    <a href="#technical-details">Build</a>
  </p>
</div>

---

YomU is an Android manga, manhwa, and comics reader built as an independent Tachiyomi/Mihon alternative with Material 3 Expressive UI, direct support for Keiyoushi `index.pb` extension repositories, local and remote backups, downloads, tracking, and reading statistics.

## Overview

| Area | Summary |
|---|---|
| **Reader** | Paged (RTL/LTR/vertical) and webtoon modes, spreads, splitting, border crop, filters, tap zones, dynamic cover-accent slider, optional native CPU/Vulkan GPU image enhancement (`BETA`, high-performance devices only). |
| **Library** | Grid/list views, categories and hidden categories, redesigned manga header, continue reading card, configurable quick-read button side, customizable update intervals (`1–168 h`), optional extra-source update checks. |
| **Recents & Updates** | Two-tab History/Updates switcher, expandable sub-chapters, swipe actions, last-updated timestamp. |
| **Sources & Extensions** | Compact 2/3-column tile grid with long-press menu, better-source suggestions, saved search chips, `index.pb` and JSON repos, one-tap Keiyoushi preset, copy/paste, confirmation for `tachiyomi://add-repo` links. |
| **Themes & Display** | Material 3 Expressive and MaterialKolor across light, dark, AMOLED, and colored palettes, selectable interface styles (`Stock`, `Minimal`, `Borderless`), plus display refresh rate control (`System`, `60 Hz`, `120 Hz`). |
| **Statistics** | Bento grid layout with key reading metrics and breakdown cards. |
| **Updates** | Silent background/launch GitHub Releases checks, one-time update prompts, ask-before-downloading mode, ABI-aware APK selection, and SHA-256 verification. |

## Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center"><img src="assets/screenshots/library.png" alt="Library" width="240" /><br /><sub><b>Library</b></sub></td>
      <td align="center"><img src="assets/screenshots/manga.png" alt="Manga details" width="240" /><br /><sub><b>Manga details</b></sub></td>
    </tr>
    <tr>
      <td align="center"><img src="assets/screenshots/browse.png" alt="Browse" width="240" /><br /><sub><b>Browse</b></sub></td>
      <td align="center"><img src="assets/screenshots/appearance.png" alt="Themes &amp; Display" width="240" /><br /><sub><b>Themes &amp; Display</b></sub></td>
    </tr>
  </table>
</div>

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

Latest release: **YomU 1.0.14** (`2026-12-31`, `versionCode 15`) — [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest)

| File | Size | SHA-256 | Notes |
|---|---|---|---|
| `YomU-1.0.14-arm64-v8a.apk` | `36,231,748` bytes | `d89cbd4ec72e3fcd77005e9b7f5274a979596b1ee96cd1f930ddaf268c7fccc4` | Recommended for modern 64-bit ARM devices |
| `YomU-1.0.14-universal.apk` | `79,834,155` bytes | `5e10066b1e5e999ad331e4c1b37e38dab4bcb0726a499662bf6b3c4612588ec3` | All ABIs (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) |

Verify downloads against `SHA256SUMS.txt` attached to the release and the signing certificate documented in [SECURITY.md](SECURITY.md) (V2 SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`).

```bash
adb install -r YomU-1.0.14-universal.apk
```

Release history: [CHANGELOG.md](CHANGELOG.md) · [CHANGELOG.ru.md](CHANGELOG.ru.md)

## FAQ & Privacy

<details>
<summary><b>How is YomU related to Tachiyomi, Mihon, TachiyomiJ2K, and Keiyoushi?</b></summary>

YomU is an independent open-source fork in the Tachiyomi, [Mihon](https://mihon.app), and [TachiyomiJ2K](https://github.com/Jays2Kings/tachiyomiJ2K) lineage. It is **not affiliated with, endorsed by, or maintained by** Tachiyomi, Mihon, TachiyomiJ2K, or Keiyoushi, nor related to other apps or repositories named "Yomu". Extensions and third-party sources belong to their respective authors.

</details>

<details>
<summary><b>Does YomU include built-in manga sources or content?</b></summary>

No. YomU is a reader only and ships with no bundled manga hosts or copyrighted content. Users read local files or add third-party extension repositories themselves.

</details>

<details>
<summary><b>Does YomU collect telemetry or send analytics?</b></summary>

No. There are no ads, no Firebase Analytics/Crashlytics, and no tracking telemetry. Network requests are made only to user-configured sources, extension repositories, optional tracker services, and optional GitHub Releases update checks.

</details>

<details>
<summary><b>How can I verify that an APK is an official YomU build?</b></summary>

Official releases use package ID `app.yomu` and are signed with a single certificate (V2 SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`). Verification instructions are listed in [SECURITY.md](SECURITY.md).

</details>

## Technical details

<details>
<summary>Stack</summary>

| Component | Version / Detail |
|---|---|
| Package | `app.yomu` |
| Minimum Android | 8.0 (API 26) |
| Compile SDK | 37.2 |
| Kotlin / Gradle / AGP | 2.4.21 / 9.9.4 / 9.5.3 |
| UI | Jetpack Compose (`Material 3 Expressive`, `MaterialKolor 6.1.0`), XML Views |
| Images | Coil 3 (`coil-compose`) |
| DI | Koin 4.2.2 |
| Key AndroidX | `appcompat 1.8.0`, `constraintlayout 2.2.2`, `recyclerview 1.4.0`, `swiperefreshlayout 1.2.0`, `browser 1.10.0`, `window 1.5.1` |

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

Release signing uses a local keystore configuration outside the repository. Release builds require `-PyomuSigningDir=<path>` (or `-PyomuAllowDebugReleaseSigning=true` for local debug-signed release testing).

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
.github/                       CI workflow, issue/PR templates
assets/                        App icon and README screenshots
CHANGELOG.md, CHANGELOG.ru.md  Release notes (EN / RU)
CONTRIBUTING.md, SECURITY.md   Contributor guide and security policy
LICENSE, NOTICE                License and third-party notices
```

</details>

> [!NOTE]
> - AI and neural-network tools are openly used in the development of YomU; this is not hidden, and changes are reviewed and tested before release.
> - Some third-party native libraries use 4 KB ELF alignment. 16 KB page-size devices are not qualified.
> - YomU is built on the open-source Tachiyomi/Mihon ecosystem. Extensions and sources belong to their respective authors; see [LICENSE](LICENSE) and [NOTICE](NOTICE).

## Contributing

Contributors are welcome — AI-assisted PRs included, as long as the diff is reviewed and verified locally. See [CONTRIBUTING.md](CONTRIBUTING.md) for module layout, build commands, and the pull request checklist.

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE).
