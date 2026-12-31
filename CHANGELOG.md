# Changelog

Russian version: [CHANGELOG.ru.md](CHANGELOG.ru.md)

## 1.0.14 — 2026-12-31

### Optimized
- **Native Vulkan/CPU upscaler**: added zero-copy tightly packed RGBA input (skipping full-page `memcpy`), cached global `Bitmap`/`Bitmap$Config` JNI refs, combined NEON alpha and grayscale pre-scan with early exit, persistent process-lifetime Vulkan `PipelineCache` (skipped on drivers flagging `bug_corrupted_online_pipeline_cache`), reused `VkMat` input/output buffers capped at 32 MB with lazy tile-slot allocation, Auto GPU tile size (`0` default: `384`/`256`/`192 px` by heap budget and page dimensions), hoisted per-tile binding/constant vectors out of the tile loop, kept Vulkan `use_subgroup_ops` disabled after benchmarking showed slower shader compile and inference, added a shared lazy `nice +10` thread pool (`EnhanceThreadPool`), reused per-worker scratch planes and switched vertical `boxBlur` to row-major accumulation in `guided.cpp`, added NEON `resizeOpaque`/`isFullyOpaque` in `lanczos3.cpp`, and removed unused `nativeAreaDownscaleTo`.
- **Reader enhancement pipeline**: added async Vulkan prewarming on `ReaderActivity` entry (moving Vulkan probing and `nativeInit` off the first page), bounded byte-budgeted `UpscaledPageCache` (64–96 MB on 8–12 GB+ devices using `ImageSource.cachedBitmap` with no manual recycle on eviction), idle resume of interrupted webtoon strips (`SCROLL_STATE_IDLE` + 180 ms), single-decode progressive preview-to-enhanced swap in paged mode (reusing the preview bitmap for enhancement without a second decode, optional API 26+ hardware bitmap copy, safe deferred recycling, preserving zoom/pan state), in-memory installed model caching, single model lookup per page, and 1000 ms cached low-memory checks.
- **Whole-app startup, memory, and scroll**: added ART Baseline Profile and Startup Profile, capped cover thumbnail decode sizes (`512×768` grid, `256×384` list) across Library, Recents, Browse, Global Search, and Migration, replaced main-thread `runBlocking` in `LibraryPresenter.mangaIsInCategory` with an O(1) category index (including collapsed categories) and removed unused blocking wrappers (`LibraryPresenter.getFirstUnread`, `MangaDetailsPresenter.getCategories`), scaled `DeviceCapabilities` parallelism by RAM and core count, switched `PagerPageHolder` stream buffering from 16 B to 8192 B and moved downsampled `RGB_565` smart background calculation off the `setImage` critical path, cached theme stroke attributes and removed unconditional `title.post {}` churn in library/manga holders, throttled non-library cover `setLastModified` writes to once every 6 hours, and cached sanitized `defaultUserAgent` with a precompiled `Regex`.

### Tests
- Added `UpscaledPageCacheTest`, `DeviceCapabilitiesTest`, `PageImageEnhancerLowMemoryTest`, `NativeUpscalerTileSizeTest`, `LibraryCategoryIndexTest`, and installed-cache coverage in `UpscaleModelDownloaderTest`.

### Artifacts & Verification
- `versionCode`: `15` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.14-arm64-v8a.apk`: `36231748` bytes · SHA-256: `d89cbd4ec72e3fcd77005e9b7f5274a979596b1ee96cd1f930ddaf268c7fccc4`
- `YomU-1.0.14-universal.apk`: `79834155` bytes · SHA-256: `5e10066b1e5e999ad331e4c1b37e38dab4bcb0726a499662bf6b3c4612588ec3`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.13 — 2026-12-29

### Changed
- Replaced the 4 bundled `1.0.12` upscale models with 3 modern FP16 **SPAN** models: **NomosUni SPAN 2×** (default, ~810 KB, CC BY 4.0, BGR), **ModernSpanimation V1 2×** (~1.4 MB, MIT, RGB), and **HFA2k LUDVAE SPAN 2×** (~810 KB, CC BY 4.0, RGB), shrinking bundled model assets from 3.47 MB to 3.12 MB.
- Moved all previous `1.0.12` bundled models (`W2xEX AnimeVideo Mini v1.8`, `W2xEX Omni Mini v2`, `W2xEX Omni Turbo v1.5`, `Real-CUGAN Pro 2× Denoise 3×`) to SHA-256-verified on-demand downloads.
- Added **AnimeJaNai v2 UltraCompact 2×** (~1.2 MB, CC BY-NC-SA 4.0, RGB) and **sudo UltraCompact 2×** (~1.2 MB, CC BY-NC-SA 4.0, BGR) as optional on-demand downloads.
- Added `ATTRIBUTION.txt` inside bundled model assets and updated `NOTICE`.

### Technical & Security
- Added `ChannelOrder` (`BGR`/`RGB`) support across `waifu2x_fused_preproc.comp`, `waifu2x_fused_postproc.comp`, `waifu2x.cpp` staged fallback, `waifu2x_jni.cpp`, and `NativeUpscaler.LoadedConfig`.
- Switched dynamic tensor blob resolution to `net.input_indexes()[0]` and `net.output_indexes()[0]` with startup IO logging.
- Tightened `UpscaleModelDownloader.isAllowedUrl` to allow only pinned immutable raw commit prefixes, rejecting credentials, query strings, fragments, and `..` path segments.
- Bumped extracted bundled model cache to `upscale-models/v2` with safe one-time cleanup of `upscale-models/v1`.
- Added `UpscaleModelCatalogMigration` (version 14) and `UpscaleModelCatalog.resolveAvailableModelId` so upgrades from `1.0.12` automatically fall back to `nomosuni-span-2x` if a legacy model is not downloaded.
- Added `UpscaleModelCatalogTest` and updated `UpscaleModelDownloaderTest`.

### Artifacts & Verification
- `versionCode`: `14` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.13-arm64-v8a.apk`: `36129202` bytes · SHA-256: `53962358025f5fde1c649a2c4bb2ed0854ed94bcd4b994b0cae32972fbc4685a`
- `YomU-1.0.13-universal.apk`: `79698841` bytes · SHA-256: `de0629fbe7ce800eff183e0ba2f1f3fa083f49de2445dfe65738f5290dc88c7c`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.12 — 2026-12-29

### Fixed
- Fixed tablet app bar positive `translationY` offset and top card clipping when opening Migration from Recents (`ExpandedAppBarLayout`, `ControllerExtensions.liftAppbarWith`, `MigrationListController`), covered by `ExpandedAppBarLayoutClampTest`.
- Guarded `ExpandedAppBarLayout.setTranslationY` during `View` construction to prevent a launch crash before Kotlin lazy delegates initialize.
- Fixed image enhancement settings resetting to Off and frozen summaries by prioritizing `preferenceStore` in `ListMatPreference` even when `isPersistent = false`, removing direct `summary` overrides in `SettingsReaderController`, adding live preference change sync in `ReaderFilterView`, and adding `ListMatPreferenceStoreTest`.

### Added
- Added native CPU (`Lanczos3`, `Catmull-Rom`, luminance-guided denoise) and Vulkan FP16 GPU (`ncnn`) image enhancement inside the reader for paged and webtoon modes.
- Added a strict, unified high-performance device gate (`UpscaleCapabilityChecker`) requiring `arm64-v8a`, `>= 8 GB` RAM class, Vulkan `1.1+`, explicit SoC allowlist/denylist (with high-spec fallback for future flagships), and lazy Vulkan FP16 probing. Ineligible devices keep the exact `1.0.11` reader path without loading native upscale libraries.
- Bundled 4 offline models (`W2xEX AnimeVideo Mini v1.8`, `W2xEX Omni Mini v2`, `W2xEX Omni Turbo v1.5`, `Real-CUGAN Pro 2× Denoise 3×`) and added SHA-256-verified HTTPS-only on-demand downloads for `Real-CUGAN Pro 2× (Conservative)`, `Real-CUGAN Pro 2× (No Denoise)`, and `Real-ESRGAN Anime v3 (2×)` with download/delete management in settings.
- Added scroll-burst guard (`EnhanceBurst`), per-page timing/skip/resume tracking (`EnhanceTimings`), grayscale screentone protection, diagnostic badge (with `Original HD` indicator), concise settings help card, and quick mode/model controls inside the reader filter sheet (EN/RU/UK).
- Removed legacy `BETA` labels from existing settings and display controls, and added a `BETA` label with a confirmation warning dialog before enabling image enhancement.

### Optimized
- Enabled `-O3` compilation for native `yomu-enhance` and `yomu-upscale-jni` libraries.
- Switched GPU tiling to balanced 16 px-aligned tiles (`128`, `192`, `256` default, and `384 px` options), raised adaptive Vulkan batching up to 6 tiles with a `120–280 ms` window (starting at batch size 2), removed the unused `bicubic_2x` Vulkan pipeline, and used strided (`stride = 2`) grayscale/alpha pre-scans (skipping alpha scanning on opaque bitmaps).
- Added a priority prefetch window for adjacent pages/webtoon strips (`NativeUpscaler`, `PagerViewer`, `WebtoonViewer`) with visible-page preemption, skipped redundant 2× AI upscaling on already-HD sources (`width >= 1.5×` viewport width), removed redundant post-GPU CPU downscaling, and restored interrupted webtoon strips after scrolling stops.

### Artifacts & Verification
- `versionCode`: `13` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.12-arm64-v8a.apk`: `36448367` bytes · SHA-256: `f9f0dc8437855cb91028e8de5c2da15a4a07d0705d6492bdf4b593e4416dd27f`
- `YomU-1.0.12-universal.apk`: `80018006` bytes · SHA-256: `f47a3a2afe2400f287de585245b8b2564ed43447b1df84c8e487ad8dcf0592df`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.11 — 2026-12-29

### Added
- Selectable **Interface style** (**Stock** / **Minimal** / **Borderless**) under **Appearance → App theme**, orthogonal to color palettes and Light/Dark/AMOLED mode: **Minimal** uses crisp corners, flat surfaces, hairline borders, compact bottom navigation, sharp Compose `Shapes`, and `MotionScheme.standard()`; **Borderless** removes borders and strokes across cards, search bar, tabs, covers, badges, bottom sheets, buttons, chips, filters, and Compose cards with seamless surfaces matching the theme background and subtle accent-tinted pills (EN/RU/UK).

### Fixed
- Fixed atomic updates and immediate category summaries in `ListMatPreference` (`SettingsDownloadController` and `SettingsLibraryController`).
- Fixed `ManageCategoryDialog` coroutine cancellation in `onDestroyView` and added an `isSaving` guard against double-tap duplicate creation.
- Replaced stretching `LinearLayout(weight = 1f)` in the legacy backup restore dialog with a `ConstraintLayout` (`constrainedHeight = true`) so dialogs stay compact with 0/2 repos and scroll cleanly with long lists while keeping the checkbox pinned.
- Enforced unconditional `FLAG_SECURE` on `BaseOAuthLoginActivity`, stored and dismissed `confirmDialog` in `AnilistLoginActivity.onDestroy()`, and preserved confirmation state across orientation changes.
- Restored icon forwarding and horizontal `PrefsHorizontalPadding` in `SliderPreferenceWidget`.

### Cleanup & Optimization
- Removed the unused duplicate `presentation:widget` module, 24 verified-dead Kotlin files (including `core/src/iosMain/`), `AssistContentScreen`, 29 unused XML/drawable assets, 4 unreachable legacy migrations (retaining the 5 always-run migrations), dead preferences/methods/commented blocks, and dead ProGuard rules.
- Replaced `kotlin-reflect` in `SettingsSearchHelper` / `SettingsSearchHolder` with 10 constructor factories and dropped the `kotlin-reflect` dependency.
- Restricted `standard` flavor resources to `en`, `ru`, `uk`; re-encoded `updates_grid_widget_preview.webp` to lossy WebP (`q=82`) and rasterized the 5 largest vector flags (`sh`, `es`, `es_419`, `fa`, `all`) to compact `drawable-xxhdpi` WebP icons; removed overbroad Material ProGuard keep rules while retaining `-dontwarn`.
- Deferred `downloadManager` flow resolution in `MainActivity.onCreate`, parallelized `AppModule.initExpensiveComponents` warm-up, moved `GLUtil.DEVICE_TEXTURE_LIMIT` off the main thread, and skipped cancelling the incognito notification on cold start when inactive.
- Cached colors, flag IDs, badge signatures, and `MaterialShapeDrawable` instances in `LibraryBadge`; cached `startReadingButtonLeft` and `playLayout`; guarded layout/padding updates in `LibraryHeaderHolder`; added shared `RecycledViewPool` + prefetch in `GlobalSearchHolder`; offloaded `extensionIntentForText` in `WebViewScreenContent`; memoized prefs/maps in `SettingsDataScreen`.
- Capped shortcut cover decoding to `iconMaxWidth/Height` (`>= 192 px`); switched `ChapterCache.realSize` to `diskCache.size()` and removed redundant `diskCache.flush()` before `commit()`; switched `CoverCache.deleteOldCovers()` to `HashSet` and single-pass `listFiles()` in `deleteCachedCovers()`; added a dirty flag and `androidx.collection.LruCache(256)` to `MangaCoverMetadata`.
- Optimized SQLite views, queries, and indexes via migration `31.sqm` (`library_view`, `scanlators_view`, `history`, `chapters_date_fetch_index`, `mangas_source_index`, partial `mangas_filtered_scanlators_index`).
- Eliminated freezes when switching between Library, Recents, and Browse: added persistent tab first-page caching with background DB freshness checks, `queueState.drop(1)`, lazy `DownloadBottomSheet`, memoized `parseAltSourceHints`, and removed per-row `LayoutTransition` in Recents; made `FilterBottomSheet` tag inflation lazy with continue-reading/snapshot diff guards in Library; moved `SourcePresenter.getEnabledSources()` off the main thread with lazy `ExtensionBottomSheet` initialization and cached extension icons in Browse; skipped redundant bottom-nav alpha animations and cached overflow update badges in `MainActivity`; and moved `LibraryUpdateJob.isRunningFlow` onto `Dispatchers.IO`.

### Artifacts & Verification
- `versionCode`: `12` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.11-arm64-v8a.apk`: `23226729` bytes · SHA-256: `9cb1603d6925847d7ab18ed8741461665c0f0c2a7dc09458aa230c56cfdef233`
- `YomU-1.0.11-universal.apk`: `65763949` bytes · SHA-256: `2316fb68d623007f9789529a16f00b4c83159eca4cda531183ec2b1b93a196b2`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.10 — 2026-12-27

### Fixed & Improved
- Fixed Migration screen top clipping under the toolbar (`liftAppbarWith`), capped landscape cover widths, and converted `alt_source_migrate_all_confirm_title` to proper plurals (EN/RU/UK).
- Pinned the **Restore extension repositories** checkbox outside the scroll area in backup restore dialogs and made the invalid backup dialog scrollable.
- Fixed Reader Smart Page/Theme bar icon luminance, `ReaderErrorView` text contrast, tablet header constraint cycle, AMOLED borders, M3 progress indicators, fixed heights/text clipping, accessibility labels, `toggleable`/`Role.RadioButton` semantics, `48 dp` touch targets, `50/50` fill on 2-tab pill bars (`tabMode="fixed"`), transparent bottom-sheet headers preserving `24 dp` rounded corners and outline, and localized the WebView cookie-cleared toast (`cookies_cleared_for_url`).
- Fixed `DownloadProvider.findUnmatchedChapterDirs`, background `Toast` / WebView flag races, `ReaderViewModel.setAsCover` chapter ref lifetime, `ExtensionInstallerJob` / `ShizukuInstaller` state handling, `DelayedTrackingUpdateJob`, `LibraryUpdateJob.startNow` & `finishUpdates`, `UniFile.toTempFile` & `extension`, `DownloadCache`, `LocalSource`, `CoverCache` bitmap cleanup, `CategoryRepositoryImpl.insert` transaction, `MangaImpl.copyFrom`, `CancellationException` propagation, `RollingUniFileLogWriter`, `ChapterTrackSync`, `CustomMangaManager`, `ShikimoriApi`/`KavitaApi`, `UpdatesGridGlanceWidget`, `StorageInfo` zero-total `NaN` guard, and main-thread blocking calls.
- Deleted the unused `ExtensionDetailsController` stub in `presentation/extension`.

### Security
- Enforced HTTPS-only no-redirect fetches and normalized 64-hex SHA-256 validation in `ExtensionRepoService` and `TrustExtension`.
- Enforced origin matching on `TachideskApi`, disabled redirects/caching on tracker clients, switched `BangumiInterceptor` to synchronized refresh with `Authorization: Bearer`, tightened `OAuthStateManager` state-less TTL to 2 minutes with an explicit AniList account confirmation dialog, and fixed `openInBrowser` scheme checks and inverted `processName` logic.
- Added `RedactingLogWriter` for platform logging, expanded `LogRedactor`, redacted sensitive Chucker headers, stripped `\r`/`\n` in `NetworkHelper.defaultUserAgent`, added `FLAG_SECURE` to `BaseOAuthLoginActivity`, guarded assist content in incognito, restricted WebView schemes, protected additional backup keys and `__PRIVATE_*` entries, and added explicit `android:exported="false"` on internal activities.

### Dependencies
- Updated Gradle Wrapper to `9.9.4`, `conscrypt-android` (`2.10.0`), `libarchive` (`1.1.7`), `androidx.biometric` (`1.4.0`), `activity` (`1.13.1`), `annotation` (`1.11.0`), `constraintlayout` (`2.2.2`), `core-ktx` (`1.20.0`), `palette` (`1.1.0`), `kermit` (`2.2.1`), `okio` (`3.19.0`), `mockk` (`1.14.13`), `taptargetview` (`1.15.0`), `compose-bom` (`2026.12.00`), and `coil-bom` (`3.7.0`).
- Deduplicated `androidx.sqlite` to `2.7.1` and aligned `kotlinx-coroutines-test` in `:domain` with `coroutines-bom`.

### Artifacts & Verification
- `versionCode`: `11` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.10-arm64-v8a.apk`: `26108332` bytes · SHA-256: `4bf3d7d107044fda8a4657b189a41c66ba952d46133fdcd634b00ec5360b7ab9`
- `YomU-1.0.10-universal.apk`: `68645552` bytes · SHA-256: `377b4f20e1765a4d7c4234a09601f5ef99ed8fc549d49dcc2845543511f3d017`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.9 — 2026-12-26

### Added & Fixed
- Added an opt-in **Restore extension repositories** checkbox (disabled by default) in both Compose and legacy backup restore dialogs, showing each repository's URL and SHA-256 fingerprint (or an explicit missing-key warning) in a scrollable preview and passing the choice to `BackupRestoreJob.start`.
- Added a safe read-only legacy source download directory fallback in `DownloadProvider.findSourceDir` for existing folders with special characters while strictly blocking empty names, `.`/`..`, path separators (`/`, `\`), `..` substrings, and null bytes. New directories continue to use sanitized names.

### Security
- Tightened `PreferenceBackupCreator` source-preference secret filtering to use substring matching for `password|passwd|token|cookie|secret|session|bearer|jwt|credential|api_?key|private_?key|access_?key|oauth|authorization` (catching `authtoken`, `accesstoken`, `sessionid`, `cookies`, `tokens`), keeping word boundaries strictly for `auth` so `author` settings remain preserved.
- Added `requireFlags="clientSideEncryption"` to both `<include>` entries in `backup_rules.xml` for Android 11 and below.
- Preserved strict `signingKey` enforcement when installing extensions: extensions without a pinned `signingKey` in the repository/index or with a mismatched APK signature remain blocked and now show an explicit localized error message.

### Artifacts & Verification
- `versionCode`: `10` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.9-arm64-v8a.apk`: `24485267` bytes · SHA-256: `9ee1d4820a9c18762df557858d430d456c14a851e27be6ea37544d460c758f26`
- `YomU-1.0.9-universal.apk`: `62811799` bytes · SHA-256: `57c6f2671f4020f065d6683214e4074cdcefd9c01468fa6d80d1c8c6a27b0d28`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.8 — 2026-12-26

### Crash & Stability Fixes
- Fixed `RecentsController` `NullPointerException` when restoring swipe-refresh state on detached views and `BrowseSourceController` `IllegalArgumentException` from duplicate stable IDs across paginated source responses.
- Fixed `ReaderViewModel` / `ReaderActivity` chapter lifecycle races, `BackupRestoreJob` and `LibraryUpdateJob` error/cancellation handling, `BaseCoroutineController` view-job cleanup, `MigrationProcessAdapter` main-thread snapshots, `LibraryCategoryAdapter` main-thread cache synchronization, and resource leaks across Coil snapshots, OkHttp responses, streams, `VelocityTracker`, and `blurBehindWindow`.
- Standardized locale-safe/UTC date formatting (`KitsuDateHelper`, `Downloader`, `MangaDex`, `HttpSource`, `EpubFile`, `AboutController`, `Backup`, `RollingUniFileLogWriter`) and `ThreadLocal` `DecimalFormat` in `ChapterUtil`.

### Security
- Hardened `ShizukuInstaller` command execution (direct argument array, numeric `SESSION_ID` validation, queue synchronization, stream cleanup), app updater URL/SHA-256/cancellation checks, HTTPS-only extension verification, and path-traversal guards in `DownloadProvider` / `LocalSource`.
- Required encrypted Android cloud backups (`requireFlags="clientSideEncryption"`) and removed `tachiyomi.db-shm` from cloud backup rules; excluded sensitive camelCase/snake_case keys during backup/restore.
- Hardened app lock / biometrics (`BiometricActivity`), WebView/tracker cache isolation, and shared `LogRedactor` log sanitization.

### UI, Themes & Accessibility
- Fixed scrolled content overlapping status bar icons on Android 15+ edge-to-edge (`status_bar_scrim` synced across `MainActivity`, controllers, `MangaDetailsController`, and Compose screens).
- Fixed Migration screen top clipping, unified lifted app bar M3 surface tokens (`colorSurfaceContainer` / `colorSurfaceContainerHigh`) across dark/AMOLED themes, aligned Migration covers to uniform `2:3` portrait ratio, fixed pre-migration bottom sheet scrolling (`NestedScrollView`), synced Compose/XML M3 theme tokens, and improved accessibility labels, 48 dp touch targets, RTL support, and plurals.

### Performance
- Optimized cold start (`-20.6%` median `TotalTime`) and memory usage (`-21.9%` post-scenario PSS) via two-stage extension discovery (`GET_CONFIGURATIONS` first), O(1) extension icon lookup reusing preloaded icons, eliminating redundant cover bitmap re-decodes and recycling `Palette` bitmaps, skipping redundant hot RecyclerView binder updates, removing main-thread `runBlocking` in `MangaDetailsPresenter.onCreateLate`, and indexing download-queue lookups.
- Eliminated stutters on rapid **Recents → History ↔ Updates** tab switching (`99th` frame time `150 ms → 30 ms`) by reusing inflated sub-chapter views in `RecentMangaHolder`, caching first-page tab snapshots with stale-generation guards, and coalescing rapid consecutive tab taps.

### Build Hygiene
- Disabled Jetifier (`android.enableJetifier=false`), scoped JitPack dependency resolution via `includeGroup` allowlist, and removed unused legacy dependencies and build tasks.

### Artifacts & Verification
- `versionCode`: `9` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.8-arm64-v8a.apk`: `24478727` bytes · SHA-256: `3f32ccc66ec161e9fb1aee0be881d8281e37b9b98798483edcf9071a105d02e5`
- `YomU-1.0.8-universal.apk`: `62805259` bytes · SHA-256: `1df698350eb061489d78ea616ed6799eaaa8ecae5ff90ed6546ecc1f1eb6930a`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.7 — 2026-12-26

### Added
- One-tap batch **Migrate all (most ch.)** action with confirmation dialog in **Recents → Updates** targeting each manga's highest-chapter alternative source.
- Configurable **Trust built-in Keiyoushi signing key** toggle in **Browse** settings (enabled by default), SHA-256 signing-key fingerprints on extension repo cards, and trust confirmation dialog when adding repositories manually.

### Security
- Hardened app lock across `ReaderActivity`, `SearchActivity` pending locked intents, and `SecureActivityDelegate` authentication state.
- Enforced fail-closed SHA-256 verification for app updates, switched default auto-update action to `Ask before downloading`, cancelled pending download jobs on mode change or Ignore, and protected updater/hint keys and sensitive source preference keys (`password`/`token`/`cookie`/`secret`/`api_key`/`auth`) during backup/restore.
- Included SQLite `tachiyomi.db-wal` alongside `tachiyomi.db` in Android cloud backup and device transfer rules for WAL consistency (note: `tachiyomi.db-shm` was also listed in 1.0.7 and is removed in 1.0.8 alongside requiring encrypted cloud backups).
- Enforced HTTPS-only extension APK URLs, pre-install APK package-name verification before signer checks, blocked `https → http` index downgrades, capped `repo.json` reads at `2 MiB`, and propagated `signingKey` across fallback JSON indexes.
- Retained live pending OAuth `state` on mismatched callbacks and redacted URL query strings, `Authorization`/`Cookie` headers, and secret parameters from crash logs.

### Fixed & Improved
- Auto-cleared alternative-source banners after migrating or removing manga from the library.
- Unified Migration screen cards with responsive cover widths, fixed doubled top toolbar inset, aligned covers to the top, prevented `"No alternatives found"` truncation, and fixed the `Migrate` FAB overlapping the header label in the pre-migration options sheet.
- Fixed `StatsDetailsPresenter` sources filter after concurrent load, `ReaderChapter` ref-counting and `ReaderViewModel` chapter-ref cleanup, `ChapterLoader` ref-counted mutex map, Better Source Incognito guard and `25 s` lookup budget with non-blocking tracker loading, alt-source notification deduplication (`200_000..299_999`, respecting hidden sources/languages and persisted only on delivery), serialized `BackupRestoreJob` queueing, and removed `runBlocking` from `LibraryCategoryAdapter`.

### Artifacts & Verification
- `versionCode`: `8` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.7-arm64-v8a.apk`: `24470644` bytes · SHA-256: `e1eb53dee8cd61c828d9623538efaf6efff2e7f708d5925e87580e17375ad7ce`
- `YomU-1.0.7-universal.apk`: `62797176` bytes · SHA-256: `c7e096a84ffe827890a02a02ea63736ad3afa0284320a4dcf7dec427eacb65ee`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.6 — 2026-12-25

### Added
- In-app indicators for available app updates: More menu badge dot, Settings update row, and reactive `About` update button.
- Alternative-source chapter mentions under manga cards and an interactive Migrate/Open/Dismiss source picker in **Recents → Updates** (without inserting into the DB before opening).
- Typed `tachiyomix 1.6` manifest metadata parsing (`tachiyomix.extensionLib`, `tachiyomix.contentWarning` integer `0`/`1`/`2` and enum strings) and Keiyoushi `index.json` repository fallback.
- Repository social preview banner (`assets/social-preview.png`, `1280×640`).

### Security
- Extension APK signing-certificate SHA-256 verification against repository `signingKey` before installation (mismatched APKs are deleted and rejected).
- Persisted MyAnimeList OAuth PKCE verifier across process death.

### Fixed & Improved
- Fixed Better Source banner visibility across tablet layouts (`sw600dp`), detached ViewHolders, filtered chapter lists, non-enabled same-language sources, and flaky network responses (raised timeout to `12 s` and avoided negative caching on failures).
- Fixed `SearchActivity` startup crash (`IllegalStateException: Fragment AndroidXLifecycleHandlerImpl not attached to Activity`) in `GlobalSearchController.onViewCreated`, skipped redundant extension intent resolution when `extensionFilter` is set, and ignored blank/schemeless URIs in `extensionIntentForText`.
- Tightened vertical spacing between genre chips in the manga details header and compacted the `Less` button padding.
- Added SQLite indexes migration `30.sqm` (`mangas_categories`, `chapters.url`, `history.history_last_read`).
- Pruned `ChapterLoader` mutex map when exceeding 32 entries, fixed `.nomedia` creation in the renamed download directory, and prevented display resolution downgrades when switching refresh rates.
- Removed the `Beta` tag from `Source repos`, polished Russian localization strings (`Поиск: %1$s`, `Обновлено до v%1$s`), updated Conductor to `4.0.0-preview5`, and fixed the broken Tachiyomi link in READMEs.

### Artifacts & Verification
- `versionCode`: `7` · `applicationId`: `app.yomu` · `minSdk`: `26` · `targetSdk`: `35`
- `YomU-1.0.6-arm64-v8a.apk`: `24445208` bytes · SHA-256: `3282da911b09f21320070a276f362ddff22257dabe564aeed34009b2487ca021`
- `YomU-1.0.6-universal.apk`: `62771740` bytes · SHA-256: `5fe8e62e40c6782f7d30d7d9ce98b20bc0724b87a1cb7ae1aa1400c15e9cea87`
- V2 signing certificate SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`

## 1.0.5

### Added
- Multi-select picker for additional sources checked during library updates (`Browse → Additional sources for update checks`), disabled by default, with a concurrency cap, 8-second timeout, notification deduplication, and respect for hidden notification content.
- Expanded library update frequency presets (`Manual`, `Every hour`, `Every 3 hours`, `Every 6 hours`, `Every 12 hours`, `Daily`, `Every 2 days`, `Every 3 days`, `Weekly`) and a `Custom interval…` dialog accepting `1–168` hours.
- Silent background and launch app-update checks (`About → Auto-check for app updates`) with one-time update prompts per version, an `Ask before downloading` mode, and SHA-256 digest propagation across notifications and install jobs.
- Accessibility descriptions and long-press actions on Browse source tiles.

### Security
- Unified app-lock verification on resume and across `SearchActivity` intent entry points.
- Excluded trust, app-state, and app-lock preference keys (`trusted_extensions`, `trusted_signatures`, `__APP_STATE_*`, `use_biometrics`, `lock_after`, `last_unlock`) from backup creation and restoration.
- Separated fatal and recovered crash report files (`last_crash.txt`, `last_recovered_error.txt`).
- Restricted WebView source header forwarding to exact-origin (`scheme + host + port`) matches.
- Enforced bounded response reads (`2 MiB` JSON, `32 MiB` protobuf) when fetching extension repositories and hardened `network_security_config.xml` with HTTPS-only, system-CA rules for GitHub and tracker domains.

### Fixed & Improved
- Fixed extension card badge overlap (`18+ • OBSOLETE`) on narrow screens by moving the warning row below the version line and constraining its width.
- Fixed `ReaderChapter` image recycling race with atomic reference counting and synchronous pre-IO `ref()` in save/share actions.
- Added SQL migration `29.sqm` fixing `scanlators_view` to filter out null `filtered_scanlators`.
- Hardened `BackupRestoreJob` with serialized staging, unique temp filenames, and 24-hour cleanup; added non-overwriting HTTPS-only extension repository backup/restore (`Backup` field `106`).
- Fixed full migration cancellation in `MigrationListController` and prevented premature database writes in the better-source picker before user confirmation.
- Added BOM/whitespace-aware JSON and protobuf extension index handling with relative URL resolution.
- Removed blocking `runBlocking` calls from `LibraryCategoryAdapter` and `StatsDetailsPresenter`.

## 1.0.4

### Added
- Browse sources screen redesigned into a compact responsive tile grid (2 columns on phones, 3 on tablets) with full-width single-item sections, section counts when greater than 1, neutral `Last used` card with a history icon, and a long-press `MaterialMenuSheet` for Pin/Unpin, Latest, and Hide.
- Display refresh rate selector (`System default`, `60 Hz`, `120 Hz`) under Appearance → Display.
- Better-source suggestions on Manga Details when another enabled source has more chapters (inline banner, picker sheet, open/migrate dialog, 15-minute TTL cache, and Browse settings toggle).
- Chapter-count priority sorting and chapter count badges in Global Search (with a Browse settings toggle).
- Support for extension repository metadata (`tachiyomix.name`, `tachiyomix.contentWarning`, icon URLs, `shortName`, and duplicate package resolution by highest `versionCode`).

### Security
- Added single-use cryptographic `state` validation (10-minute TTL) across OAuth flows (`Anilist`, `MyAnimeList`, `Shikimori`, `Bangumi`) and prevented tracker logout on login failures.
- Enforced app-lock verification across all `SearchActivity` shortcut branches.
- Disabled WebView file/content URL access, restricted source header forwarding to same-host main-frame GET requests, and limited `blob:` handling to `blob:https:`.
- Added exact ABI token matching and SHA-256 digest verification with atomic `.part` download replacement in the app updater.
- Added streaming byte limits (64 MiB for backups, 32 MiB for extension repositories), split `ExtensionInstallReceiver` into exported system and non-exported internal receivers, and configured `data_extraction_rules.xml`.

### Fixed & Improved
- Fixed late-init crash guards in `BrowseSourceController` and `MainActivity`, empty migration source handling and category/history/track merging, `AndroidArchiveInputStream.read(b, off, len)`, Mullvad DoH URL whitespace, cookie name parsing, `RecentsController` tab jumping and duplicate reloads, library hidden categories/filters/tag picker loop, `MaterialSpinnerView` bounds, off-main backup restore copying, `DownloadCache`/`Downloader` locking and rename checks, and `ExtensionLoader` signature verification.
- Fixed settings `viewScope` leaks, `SettingsSearchHelper` live controller retention, `StatsPresenter` `runBlocking`, and Compose coroutine scopes in preference rows.
- Fixed reader `Channel.BUFFERED` events, `MutableStateFlow.update` side effects, per-chapter `Mutex` in `ChapterLoader`, `PagerViewer` page holder lookup, and theme color/contrast/accessibility roles.
- Removed unused `multidex`, `play-services-gcm`, and `google-services.json`; updated `.github/workflows/ci.yml` (`fetch-depth: 0`, `:domain:testDebugUnitTest`, release build verification), restored `gradlew` executable mode, and optimized scanlator query and `ChapterSourceSync`.

## 1.0.3

### Security
- Added a confirmation dialog before adding a repository from `tachiyomi://add-repo?url=...` deep links; fixed warm deep-link handling in `MainActivity` by limiting the `!isTaskRoot` finish guard to `ACTION_MAIN` + `CATEGORY_LAUNCHER`.
- Removed automatic tracker logout (`Anilist`, `Bangumi`, `MyAnimeList`, `Shikimori`) on empty or invalid OAuth callbacks.
- Validated external URLs in `ReaderActivity` (`Intent.ACTION_VIEW`, `http`/`https` scheme, non-blank host).
- Restricted `DisableIncognitoReceiver` (`RECEIVER_NOT_EXPORTED`, `setPackage`), set `CrashActivity` to `android:exported="false"`, and enabled `android.webkit.WebView.EnableSafeBrowsing`.

### Fixed
- Removed the forced `< 141` migration version reset in `App.kt`.
- Removed the 2-minute `callTimeout` during update downloads in `AppDownloadInstallJob`, fixed stream/session cleanup, handled unknown `contentLength`, and abandoned install sessions on error.
- Made `GithubRelease.info` nullable and added ABI-aware APK selection (`arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64` -> `universal` -> first `.apk`); fixed `-rc` and `-beta` prerelease ordering in `Version.kt` and expanded unit tests (`AppUpdateCheckerTest`, `GithubReleaseTest`).
- Stopped `ExtensionManager` from clearing available extensions and update count on network failures, fixed `isObsolete` overwrite, and reduced private extension matching to O(n) on `Dispatchers.IO`.
- Migrated `ReaderViewModel` to `viewModelScope` with cancellable chapter loading, fixed directory creation when saving or sharing spreads, and recycled intermediate `Bitmap` instances.
- Added crash report persistence for background `LinkageError` in `GlobalExceptionHandler` and cached category names in `LibraryCategoryAdapter`.

### Changed
- Redesigned the manga details header (`manga_header_item.xml`, `MangaHeaderHolder.kt`): blurred backdrop, `118dp` cover with `16dp` corners, status/source pills, full-width primary reading button under the hero, balanced action row, and synopsis card with gradient fade.
- Redesigned the extension repositories screen: localized title, paste/clear actions, one-tap Keiyoushi preset, and repository cards with copy URL and delete actions.
- Redesigned the extensions bottom sheet and cards: removed the clipped double border when collapsed, faded the translucent `tabHighlightBackground` indicator with sheet progress, offset the update dot away from tab text, added tonal `Update all` and sort pills, `OBSOLETE`/`18+` badges, and an always-visible repositories toolbar action.
- Removed unused Firebase Analytics/Crashlytics plugins, dependencies, and `CrashlyticsLogWriter`.
- Hardened release signing in `app/build.gradle.kts` (requires `-PyomuSigningDir` or `-PyomuAllowDebugReleaseSigning=true`).
- Moved the GitHub Actions CI workflow to the repository root (`.github/workflows/ci.yml`) and bumped the version to `1.0.3` (`versionCode 4`).

## 1.0.2

### Changed
- Updated dependencies: AndroidX (`appcompat 1.8.0`, `browser 1.10.0`, `constraintlayout 2.2.1`, `swiperefreshlayout 1.2.0`, `recyclerview 1.4.0`, `window 1.5.1`), `kotlinx-collections-immutable 0.5.2`, `koin 4.2.2`, `chucker 4.4.0`, `androidx.test.ext:junit 1.3.0`.
- Replaced deprecated `accompanist-themeadapter-material3` with `material-kolor-material3 6.1.0` and added `coil3-compose` from the existing Coil 3 BOM.
- Migrated the Compose theme to MaterialKolor and Material 3 Expressive (`MotionScheme.expressive()`) with smooth color-scheme transitions and updated theme picker cards.
- Redesigned source and extension cards with rounded Material 3 surfaces, icon containers, language/status subtitles, tonal `Latest` button, and distinct styling for pinned and last-used sources.
- Separated `colorSurfaceContainer*` and `colorOutlineVariant` theme roles across light, dark, AMOLED, and colored themes.
- Updated screen transitions to emphasized decelerate and added press feedback on cards and pin buttons.

### Fixed
- Restored `Project.generatedBuildDir` in `buildSrc` so clean clones build `:i18n` without errors.
- Removed hardcoded `LayoutDirection.Rtl` and unsafe `!!` in the Compose theme.
- Fixed icon race conditions in `SourceHolder` during ViewHolder reuse and invalid `android:src` attributes on swipe-backdrop text in `source_item.xml`.
- Hid `start_view` / `end_view` swipe backdrops in `source_item.xml` until swipe starts and made card backgrounds opaque.
- Added distinct `colorSurfaceContainer*` and `colorOutlineVariant` roles for AMOLED and a status-bar scrim on scroll so section headers do not clash with system icons.
- Removed duplicate subtitle text on the local source item.
- Removed Beta labels from display cutout settings and auto-ID settings.
- Replaced the grey AMOLED search bar background with a dark surface subtly tinted by the theme accent and outlined.
- Redesigned settings info cards (`preference_info_yomu.xml`) into compact Material 3 cards.
- Updated reader chrome: rounded navigation bar, chapters sheet, chapter rows, and page indicator.
- Redesigned statistics and detailed statistics screens into a Material 3 Bento card grid.
- Baseline-aligned language, version, date, and `18+` badge on extension cards.
- Redesigned the About screen: moved the version card to the top on a dark surface with a neutral stroke, removed the personal build label, and added icons to all rows.
- Redesigned Recents and Updates screens: updated chapter cards, expanded sub-chapters, and section headers.
- Removed the divider between Recents cards and moved the last-updated timestamp under the section header without clipping or excess spacing.
- Removed the Group and All tabs in Recents, keeping History and Updates.
- Restricted the "Updated to vX" sheet to appear once per version.
- Removed the duplicate header in the extensions bottom sheet and simplified adding repositories with clipboard paste and Material 3 cards.
- Added hidden categories in library settings.
- Added quick-read button side selection (left/right) on library covers.
- Added dynamic cover-accent tinting for the reader slider with a toggle in reader settings.
- Added saved search chips in parser browse.
- Reduced UI jank: cached card colors in `SourceAdapter`, removed redundant touch animations during scroll, removed full-screen `scale` in `CrossFadeChangeHandler`, and avoided `animateColorScheme` on Compose screen mount.
- Fixed a coroutine leak in `SourcePresenter.onDestroy()` and cached `enabledLanguages` in `SourceAdapter`.
- Fixed potential negative `duration` and `alpha`/`scale` resets in `CrossFadeChangeHandler`.
- Added `TypedArray.recycle()` and recursion guards in `ThemeUtil`; clamped `appBar.alpha` in `BrowseController` to `0f..1f`.
- Fixed AMOLED black backgrounds bleeding into light themes when system dark mode is enabled (`ThemeUtil.isDarkMode` / `isPitchBlack`).
- Polished manga details, chapter list, library (continue reading card, grid, category headers), parser search bar, and settings screens.
- Removed the divider line between extension cards (`RecyclerWithScrollerView`).
- Aligned the segmented tab switcher in Recents with concentric pill borders and removed extra top spacing above `DateItem`.
- Improved cold start time (`1140 ms` -> `899 ms` avg, `649 ms` min): removed the artificial splash delay, moved log directory and notification channel initialization off the main thread, and removed redundant `MultiDex.install`.
- Sped up SQLite (`temp_store = MEMORY`, `cache_size = -8000`) and 120 Hz scrolling: eliminated per-frame `bigTitleView.measure()`, cached scroll-time preference reads, set `setItemViewCacheSize(20)`, cached params/icons/colors in `LibraryGridHolder`, `RecentMangaHolder`, `ExtensionHolder`, and `ChapterUtil`, and deferred hidden sub-chapter inflation in Recents.
- Reduced idle startup memory (`TOTAL PSS`: `105.4 MB` -> `79.7 MB`).

## 1.0.1

### Fixed
- Themes: Material 3 surface containers, cards, dialogs, menus and snackbars now use the selected theme colors on light, dark, AMOLED and colored themes.
- Theme contrast: corrected text and icon contrast on Flat Lime, Teal/Sapphire, Lavender, Tako, Yotsuba and Doki.
- About: removed the divider line inside the version card.
- Extensions: Keiyoushi-signed extensions are trusted automatically after a fresh install or backup restore.

### Added
- GitHub update checks: automatic daily check, manual check in About, update dialog, APK download and install.
- GitHub repository and Releases links in About.
- Localized update notes on the "Updated to" sheet (English, Russian, Ukrainian).

## 1.0

Initial release.

### Changes
- Reader: paged and continuous modes, double pages, page splitting, border cropping, colour filters, brightness, fullscreen, tap zones and volume-key navigation; top bar and bottom navigation overlay; page slider with dots and page label; page indicator that fades after two seconds; chapter progress in the chapters sheet; last-page resume for read chapters.
- Performance: fewer offscreen decoded pages, capped parallel fetch/decode workers, cover memory cache limited to 10% of heap, deterministic bitmap release.
- Library: "Continue reading" item for the most recent unfinished chapter.
- Manga details: cover-color accent, genre chips, chapter rows.
- Sources: compact source rows and Latest action.
- Extensions: support for the current Keiyoushi repository layout (`index.pb` without `repo.json`) and legacy JSON repositories; obsolete status cleared after repository refresh.
- Toolchain: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.2.
