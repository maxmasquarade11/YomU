# YomU

Android manga reader built on the Tachiyomi/Mihon ecosystem.

[![Version](https://img.shields.io/badge/version-1.0.1-blue)](CHANGELOG.md)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7f52ff)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/license-Apache%202.0-lightgrey)](LICENSE)

Russian version: [README.ru.md](README.ru.md)

YomU reads manga, manhwa and comics from user-added sources. It supports the current Keiyoushi
extension repository format and includes a reader, library, history, downloads and local backups.

## Features

### Reader
- Reading modes: right-to-left, left-to-right, vertical pager, long strip (webtoon) and continuous
  vertical.
- Double pages, page splitting, border cropping, colour filters, custom brightness, fullscreen
  mode, keep-screen-on, tap zones and volume-key navigation.
- Top bar and bottom navigation overlay in the reader.
- Page slider with page dots, page label and previous/next chapter buttons.
- Page indicator is shown for two seconds after a page change and then fades.
- Chapters sheet shows the reading progress of the current chapter.
- The last read page is restored, including for chapters marked as read.

### Library
- Continue reading item opens the most recent unfinished chapter from history.
- Grid and list layouts, categories, search, filters and sorting.
- History, library updates, downloads, tracking services and local/remote backups.
- Launcher icon variants, light and dark themes.

### Sources and extensions
- Supports the current Keiyoushi repository format (`index.pb` served directly, no `repo.json`
  required) and legacy JSON repositories.
- Add, refresh and remove extension repositories in the app.
- Extensions signed by the Keiyoushi repository key are trusted automatically, including after a
  fresh install or backup restore.
- Installed extensions are marked obsolete when they are no longer listed in the refreshed
  repository index.

### Adding Keiyoushi extensions
1. Open **Browse** (Russian UI: **Поисковик**).
2. Open **Extensions** (Russian UI: **Расширения**).
3. Tap the options button and select **Extension repos** (Russian UI: **Репозитории расширений**).
4. Tap **Add repo** (Russian UI: **Добавить репозиторий**) and paste:

   ```
   https://github.com/keiyoushi/extensions/raw/repo/index.pb
   ```

5. Confirm the dialog, return to **Extensions** and wait for the repository refresh. Available
   extensions and updates appear in the list.

If the Keiyoushi repository is already listed, open **Extensions** and refresh. YomU reads the
`index.pb` index directly; `repo.json` and `index.min.json` are not required.

### Performance
- Reader memory usage: fewer offscreen decoded pages, smaller pager and webtoon caches, capped
  parallel fetch/decode workers.
- Cover memory cache is limited to 10% of the heap; covers remain in the disk cache.
- Decoded page bitmaps are released when a page leaves the viewport or the reader is closed.

## Download

Download the latest universal APK from [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).
The APK includes native libraries for `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. Minimum
Android version: 8.0 (API 26).

```bash
adb install -r YomU-1.0.1-universal.apk
```

Or copy the APK to the device and open it from a file manager.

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

Release signing uses a local keystore configuration that is not committed to the repository.
Configure your own signing key in `app/build.gradle.kts`.

## Project structure

```
Sources/YomU/      Android application sources (Kotlin, Jetpack Compose and XML views)
CHANGELOG.md       Release notes
LICENSE, NOTICE    License and third-party notices
```

## Notes

- Package name: `app.yomu`.
- Some third-party native libraries use 4 KB ELF alignment. 16 KB page-size devices are not
  qualified.
- YomU uses the open-source Tachiyomi/Mihon ecosystem. Extensions and sources belong to their
  respective authors; see `LICENSE` and `NOTICE` for details.

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE) for the full text.
