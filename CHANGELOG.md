# Changelog

## 1.0.2

### Changed
- Обновил зависимости: AndroidX (`appcompat 1.8.0`, `browser 1.10.0`, `constraintlayout 2.2.1`, `swiperefreshlayout 1.2.0`, `recyclerview 1.4.0`, `window 1.5.1`), `kotlinx-collections-immutable 0.5.2`, `koin 4.2.2`, `chucker 4.4.0`, `androidx.test.ext:junit 1.3.0`.
- Заменил устаревший `accompanist-themeadapter-material3` на `material-kolor-material3 6.1.0` и добавил `coil3-compose` из существующего BOM Coil 3.
- Перевёл Compose-тему на MaterialKolor и Material 3 Expressive (`MotionScheme.expressive()`) с плавной анимацией смены цветовой схемы и карточек выбора тем.
- Переработал карточки выбора манга-парсеров и расширений: добавил скруглённые M3-карточки, подложки под иконки, подпись языка/статуса, тональную кнопку `Latest`, выделение закреплённых и последних источников.
- Разнёс роли `colorSurfaceContainer*` и `colorOutlineVariant` в теме для корректного разделения карточек, диалогов и шторок на светлой, тёмной, AMOLED и цветных темах.
- Обновил анимации переходов экранов на emphasized decelerate и добавил отклик нажатия на карточках и кнопке закрепления.

### Fixed
- Восстановил `Project.generatedBuildDir` в `buildSrc`, чтобы чистый клон собирался без ошибок в `:i18n`.
- Убрал жёстко заданный `LayoutDirection.Rtl` и небезопасный `!!` в теме Compose.
- Исправил гонку иконок в `SourceHolder` при переиспользовании ViewHolder и некорректные `android:src` у текста свайп-подложки в `source_item.xml`.
- Скрыл свайп-подложки `start_view` / `end_view` в `source_item.xml` до начала свайпа и сделал фон карточек непрозрачным, чтобы красный фон не просвечивал вокруг карточек.
- Добавил отдельные роли `colorSurfaceContainer*` и `colorOutlineVariant` для AMOLED-темы и подложку статус-бара при прокрутке, чтобы заголовки секций не наезжали на часы и системные иконки.
- Убрал дублирующую подпись у локального источника в списке парсеров.
- Убрал метку «Бета» у настройки «Показывать контент в области выреза», старых настроек выреза и «Автодобавление id».
- Переработал цвет строки поиска на AMOLED: заменил серый фон на тёмный с лёгким оттенком акцента темы и тонкой обводкой.
- Переработал блоки дополнительной информации в настройках (`preference_info_yomu.xml`) в аккуратные M3-карточки без лишнего отступа.
- Обновил оформление читалки: скруглённую панель навигации, шторку глав, строки глав и индикатор страницы.
- Переработал экран статистики и карточки детальной статистики в сетку из M3-карточек (Bento) с выделением основных метрик и графиков.
- Исправил выравнивание языка, версии, даты и бейджа `18+` в карточках расширений по одной базовой линии.
- Переработал экран «Доп. информация»: перенёс карточку версии наверх, перевёл её на тёмную поверхность с нейтральной обводкой, убрал подпись «Персональная сборка» и добавил иконки ко всем пунктам.
- Переработал экран «Недавние» и «Обновления»: обновил карточки глав, раскрытые подглавы и заголовки секций в стиле M3.
- Убрал разделитель между карточками в «Недавних», перенёс строку времени последнего обновления под заголовок секции без обрезания и лишних отступов.
- Убрал вкладки «Группировать» и «Все» в «Недавних» (оставил «История» и «Обновления»).
- Сделал показ окна «Обновлено до vX» строго один раз при обновлении версии.
- Убрал дублирующий заголовок в шторке расширений и упростил экран добавления репозиториев (кнопка вставки из буфера обмена и карточки M3).
- Добавил скрытые категории в настройках библиотеки.
- Добавил выбор стороны кнопки быстрого чтения на обложках в библиотеке (слева/справа).
- Добавил динамический акцент ползунка в читалке от цвета обложки (с переключателем в настройках читалки).
- Добавил чипы сохранённых поисков в каталоге парсера.
- Убрал замедления интерфейса: кешировал цвета карточек в `SourceAdapter`, убрал лишние touch-анимации при скролле, убрал полноэкранный `scale` в `CrossFadeChangeHandler` и `animateColorScheme` при монтировании Compose-экранов.
- Исправил утечку корутин в `SourcePresenter.onDestroy()` и кеширование `enabledLanguages` в `SourceAdapter`.
- Исправил возможный отрицательный `duration` и сброс `alpha`/`scale` в `CrossFadeChangeHandler`.
- Добавил `recycle()` для `TypedArray` и защиту от рекурсии в `ThemeUtil`, зажал `appBar.alpha` в `BrowseController` в диапазоне `0f..1f`.
- Исправил наложение чёрного AMOLED-фона на светлую тему при включённом системном тёмном режиме (`ThemeUtil.isDarkMode` / `isPitchBlack`).
- Доработал оформление карточки манги, списка глав, библиотеки (карточка продолжения чтения, сетка, заголовки категорий), строки поиска в парсере и экранов настроек.
- Убрал разделительную линию между карточками в «Расширениях» (`RecyclerWithScrollerView`).
- Выровнял сегментированный переключатель вкладок в «Недавних» (симметричная концентрическая обводка пилюли) и убрал лишний пустой отступ над заголовком даты (`DateItem`).
- Ускорил холодный запуск (среднее время на `RMX3851` снизилось с `1140 мс` до `899 мс`, минимум `649 мс`): убрал искусственную задержку сплэш-скрина, вынес инициализацию логов и каналов уведомлений с главного потока, убрал лишний `MultiDex.install`.
- Ускорил работу с БД (`temp_store = MEMORY`, `cache_size = -8000`) и прокрутку 120 Гц: убрал `bigTitleView.measure()` на каждый кадр скролла, закэшировал чтение настроек при прокрутке, добавил `setItemViewCacheSize(20)`, кэширование параметров/иконок/цветов в `LibraryGridHolder`, `RecentMangaHolder`, `ExtensionHolder`, `ChapterUtil` и ленивую загрузку скрытых глав в «Недавних».
- Снизил потребление памяти на старте (`TOTAL PSS`: `105.4 МБ → 79.7 МБ`).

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
