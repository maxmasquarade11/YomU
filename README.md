# YomU

**A modern Android manga & comic reader.**

[![Version](https://img.shields.io/badge/version-1.0-blue)](CHANGELOG.md)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7f52ff)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/license-Apache%202.0-lightgrey)](LICENSE)

🇷🇺 Русская версия: [README.ru.md](README.ru.md)

YomU is an Android app for reading manga, manhwa and comics from your own sources. It combines a
clean, distraction-free reader with a library that remembers where you stopped, a modern Material 3
interface, and support for the current extension repository format.

## Features

### Reader
- Edge-to-edge pages with translucent top bar and a floating pill navigation bar.
- Page slider with per-page dots, a floating page label while dragging, and previous/next chapter buttons.
- Page indicator pill that stays bright for two seconds after a page change, then fades so it does not
  cover the artwork.
- Chapters sheet with a thin live progress bar for the chapter you are currently reading.
- Reliable last-page resume, including chapters that are already marked as read.
- Reading modes: right-to-left, left-to-right, vertical pager, long strip (webtoon) and continuous vertical.
- Double pages, page splitting, border cropping, colour filters, custom brightness, fullscreen mode,
  keep-screen-on, tap zones and volume-key navigation.

### Library
- **Continue reading** card that resumes the most recent unfinished chapter from your history.
- Grid and list layouts, categories, search, filters and sorting.
- History, library updates, downloads, tracking services and local/remote backups.
- Custom **Spread** adaptive launcher icon, light and dark themes.

### Sources and extensions
- Works with the current **Keiyoushi** repository layout (protobuf `index.pb` served directly, no
  `repo.json` required) as well as legacy JSON repositories.
- Add, refresh and manage extension repositories in-app; repository metadata is read from the
  protobuf index when `repo.json` is not published.
- Accurate obsolete status for installed extensions after a repository refresh.

### Adding Keiyoushi extensions

1. Open the **Browse** tab in the bottom navigation (Russian UI: **«Поисковик»**).
2. Open the **Extensions** panel (Russian UI: **«Расширения»**).
3. Tap the options button (**⋮**) and choose **Extension repos** (Russian UI: **«Хранилища расширений»**).
4. Tap **Add repo** (Russian UI: **«Добавить новый репозиторий»**) and paste:

   ```
   https://github.com/keiyoushi/extensions/raw/repo/index.pb
   ```

5. Confirm the dialog, go back to **Extensions** and wait for the repository to refresh. Available
   extensions and updates will appear; install the ones you need.

If the Keiyoushi repository is already listed, simply open **Extensions** and refresh. YomU reads the
`index.pb` index directly, so no `repo.json` or `index.min.json` is required.

### Performance
- Memory-conscious reader: fewer offscreen decoded pages, smaller pager/webtoon caches and capped
  parallel download/decode workers.
- Bounded in-memory cover cache (10% of heap); covers remain backed by the disk cache.
- Decoded page bitmaps are released deterministically when a page leaves the viewport or the reader
  is closed, instead of waiting for the next garbage collection.

## Download

Download the latest universal APK from [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).
The APK includes native libraries for all supported ABIs and runs on Android 8.0+ (minSdk 26).

```bash
adb install -r YomU-1.0-universal.apk
```

Or copy the APK to your device and open it from a file manager.

## Build from source

Requirements: JDK 25 and Android SDK with compileSdk 37.2. The Gradle wrapper is included.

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

Release signing uses a local keystore configuration that is intentionally **not** committed to the
repository. Provide your own keystore or configure signing in `app/build.gradle.kts`.

## Project structure

```
Sources/YomU/      Android application sources (Kotlin, Jetpack Compose and XML views)
CHANGELOG.md       Release notes
LICENSE, NOTICE    License and third-party notices
```

## Notes

- Package name: `app.yomu`.
- Some third-party native libraries still use 4 KB ELF alignment. They work on the tested devices,
  but 16 KB page-size devices are not yet qualified.
- YomU builds on the open-source Tachiyomi/Mihon ecosystem. Extensions and sources remain the work of
  their respective authors; see `LICENSE` and `NOTICE` for details.

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE) for the full text.
