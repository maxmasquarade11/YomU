# Changelog

## 1.0.1

### Fixed
- Themes: Material 3 surface containers, cards, dialogs, menus and snackbars now use the selected
  theme colors on light, dark, AMOLED and colored themes.
- Theme contrast: corrected text and icon contrast on Flat Lime, Teal/Sapphire, Lavender, Tako,
  Yotsuba and Doki.
- About: removed the divider line inside the version card.
- Extensions: Keiyoushi-signed extensions are trusted automatically after a fresh install or backup
  restore.

### Added
- GitHub update checks: automatic daily check, manual check in About, update dialog, APK download
  and install.
- GitHub repository and Releases links in About.
- Localized update notes on the "Updated to" sheet (English, Russian, Ukrainian).

## 1.0

Initial release.

### Changes
- Reader: paged and continuous modes, double pages, page splitting, border cropping, colour filters,
  brightness, fullscreen, tap zones and volume-key navigation; top bar and bottom navigation overlay;
  page slider with dots and page label; page indicator that fades after two seconds; chapter progress
  in the chapters sheet; last-page resume for read chapters.
- Performance: fewer offscreen decoded pages, capped parallel fetch/decode workers, cover memory
  cache limited to 10% of heap, deterministic bitmap release.
- Library: "Continue reading" item for the most recent unfinished chapter.
- Manga details: cover-color accent, genre chips, chapter rows.
- Sources: compact source rows and Latest action.
- Extensions: support for the current Keiyoushi repository layout (`index.pb` without `repo.json`)
  and legacy JSON repositories; obsolete status cleared after repository refresh.
- Toolchain: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.2.
