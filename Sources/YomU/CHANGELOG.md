# Changelog

## 1.0

Initial release.

### Highlights
- Reader: modernized translucent controls, M3 pill navigation, a page indicator pill that fades
  after two seconds, seekbar dots with a floating page label, a chapter progress bar in the
  chapters sheet, and reliable last-page resume for read chapters.
- Performance: memory-conscious reader with fewer offscreen decoded pages, capped parallel
  fetch/decode workers, a bounded cover cache, and deterministic bitmap release on page detach
  and reader exit.
- Library: "Continue reading" card that resumes the most recent unfinished chapter.
- Manga details: restrained cover-color accent, cleaner genre chips and chapter rows.
- Sources: tighter source rows with a quieter "Latest" action.
- Extensions: support for the current Keiyoushi repository layout (`index.pb` served directly,
  without `repo.json`) as well as legacy JSON repositories, with repository metadata read from the
  protobuf index and accurate obsolete status after repo refresh.
- Toolchain: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.2.
