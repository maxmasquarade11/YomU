<div align="center">
  <img src="assets/yomu-icon.svg" alt="YomU" width="104" />
  <h1>YomU</h1>
  <p>Читалка манги, манхвы и комиксов для Android на основе экосистемы Tachiyomi/Mihon.</p>
  <p>
    <a href="https://github.com/maxmasquarade11/YomU/releases/latest"><img src="https://img.shields.io/github/v/release/maxmasquarade11/YomU?style=flat-square&label=release&color=2563eb" alt="Релиз" /></a>
    <a href="https://github.com/maxmasquarade11/YomU/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/maxmasquarade11/YomU/ci.yml?style=flat-square&label=build" alt="Сборка" /></a>
    <a href="https://github.com/maxmasquarade11/YomU/releases"><img src="https://img.shields.io/github/downloads/maxmasquarade11/YomU/total?style=flat-square&color=059669" alt="Загрузки" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square" alt="Android 8.0+" /></a>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7f52ff?style=flat-square" alt="Kotlin 2.4" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-6b7280?style=flat-square" alt="Apache 2.0" /></a>
  </p>
  <p>
    <a href="https://github.com/maxmasquarade11/YomU/releases/latest"><img src="https://img.shields.io/badge/%D0%A1%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C-APK%20(Releases)-111827?style=for-the-badge" alt="Скачать APK" /></a>
  </p>
  <p>
    <a href="README.md">English</a> · <strong>Русский</strong>
  </p>
  <p>
    <a href="#возможности">Возможности</a> ·
    <a href="#производительность">Производительность</a> ·
    <a href="#добавление-расширений-keiyoushi">Расширения</a> ·
    <a href="#загрузка">Загрузка</a> ·
    <a href="#технические-детали">Сборка</a>
  </p>
</div>

---

YomU читает мангу, манхву и комиксы из источников, добавленных пользователем. Поддерживается формат репозиториев Keiyoushi (`index.pb`), локальные и удалённые резервные копии, загрузки, трекеры и статистика чтения.

## Возможности

| Раздел | Кратко |
|---|---|
| **Читалка** | Постраничные и вебтун-режимы, развороты, разделение, обрезка полей, фильтры, зоны нажатия, динамический акцент ползунка от обложки. |
| **Библиотека** | Сетка и список, категории и скрытые категории, обновлённая шапка манги, карточка продолжения чтения, настройка стороны кнопки быстрого чтения. |
| **Недавние и обновления** | Переключатель «История» / «Обновления», раскрываемые подглавы, действия свайпом, время последнего обновления. |
| **Источники и расширения** | Карточки Material 3, чипы сохранённых поисков, репозитории `index.pb` и JSON, пресет Keiyoushi в одно нажатие, копирование/вставка, подтверждение ссылок `tachiyomi://add-repo`. |
| **Темы** | Material 3 Expressive и MaterialKolor для светлой, тёмной, AMOLED и цветных палитр. |
| **Статистика** | Сетка карточек (Bento) с основными показателями и детализацией чтения. |
| **Обновления** | Ежедневная и ручная проверка GitHub Releases, выбор APK под ABI без 2-минутного таймаута, однократное окно изменений. |

## Производительность

| Холодный запуск (среднее) | Память на старте (`TOTAL PSS`) | Библиотека → Читалка (`p99`, 120 Гц) |
| :---: | :---: | :---: |
| `1140 мс` → **`899 мс`** (мин. `649 мс`) | `105.4 МБ` → **`79.7 МБ`** | `61 мс` → **`16 мс`** |

<details>
<summary>Подробные замеры и оптимизации</summary>

- **Запуск:** убрана искусственная задержка сплэш-скрина, инициализация логов и каналов уведомлений вынесена с главного потока, убран лишний `MultiDex.install`.
- **БД:** режим WAL, `synchronous = NORMAL`, `temp_store = MEMORY`, `cache_size = -8000`, `busy_timeout = 5000`.
- **Прокрутка 120 Гц:** убраны вызовы `bigTitleView.measure()` на каждом кадре и чтение настроек при скролле, включён `setItemViewCacheSize(20)` на основных списках, кэширование цветов/иконок/параметров в ViewHolder, ленивый инфлейт скрытых глав в «Недавних».
- **Память:** кэш обложек в памяти ограничен 10% heap; декодированные страницы читалки освобождаются при выходе из области видимости и закрытии.

Замеры при 120 Гц (бюджет кадра `8.33 мс`), сравнение базовой и финальной сборок `1.0.2`:

| Метрика | Базовая | Финальная `1.0.2` |
|---|---|---|
| Холодный запуск (среднее, 3 прогона) | `1140 мс` | `899 мс` (мин. `649 мс`) |
| Память на старте (`TOTAL PSS`) | `105.4 МБ` | `79.7 МБ` |
| Скролл источников (CPU `p50 / p90 / p95 / p99`) | `8 / 15 / 16 / 65 мс` | `5 / 8 / 12 / 44 мс` |
| Скролл недавних (CPU `p99`) | `125 мс` | `69 мс` |
| Библиотека → Читалка (CPU `p50 / p90 / p95 / p99`) | `6 / 14 / 15 / 61 мс` | `5 / 7 / 8 / 16 мс` |

</details>

## Добавление расширений Keiyoushi

1. Откройте **Поисковик** (английский интерфейс: **Browse**).
2. Разверните **Расширения** (английский интерфейс: **Extensions**).
3. Нажмите иконку **Репозитории расширений** в верхней панели (английский интерфейс: **Extension repos**).
4. Выберите пресет Keiyoushi в одно нажатие или нажмите **Добавить репозиторий** и вставьте:

   ```text
   https://github.com/keiyoushi/extensions/raw/repo/index.pb
   ```

5. Подтвердите, вернитесь в **Расширения** и дождитесь обновления.

> [!TIP]
> YomU читает `index.pb` напрямую; `repo.json` и `index.min.json` не требуются. Репозиторий Keiyoushi также можно добавить в одно нажатие на экране репозиториев.

## Загрузка

Универсальный APK доступен в [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest) (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`).

```bash
adb install -r YomU-1.0.4-universal.apk
```

История изменений: [CHANGELOG.ru.md](CHANGELOG.ru.md) · [CHANGELOG.md](CHANGELOG.md)

## Технические детали

<details>
<summary>Стек</summary>

| Компонент | Версия / значение |
|---|---|
| Пакет | `app.yomu` |
| Минимальный Android | 8.0 (API 26) |
| Compile SDK | 37.2 |
| Kotlin / Gradle / AGP | 2.4.21 / 9.9.3 / 9.5.3 |
| UI | Jetpack Compose (`Material 3 Expressive`, `MaterialKolor 6.1.0`), XML Views |
| Изображения | Coil 3 (`coil-compose`) |
| DI | Koin 4.2.2 |
| Ключевые AndroidX | `appcompat 1.8.0`, `constraintlayout 2.2.1`, `recyclerview 1.4.0`, `swiperefreshlayout 1.2.0`, `browser 1.10.0`, `window 1.5.1` |

</details>

<details>
<summary>Сборка из исходников и тесты</summary>

Требования: JDK 25 и Android SDK с compileSdk 37.2.

```bash
cd Sources/YomU
./gradlew :app:assembleStandardRelease -PyomuSigningDir=/path/to/signing
```

В Windows:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-25"
cd Sources\YomU
.\gradlew.bat :app:assembleStandardRelease -PyomuSigningDir=C:\path\to\signing
```

Выходной файл: `Sources/YomU/app/build/outputs/apk/standard/release/app-standard-universal-release.apk`.

Конфигурация подписи релиза хранится локально вне репозитория. Для release-сборки укажите `-PyomuSigningDir=<путь>` (или `-PyomuAllowDebugReleaseSigning=true` для локальной тестовой сборки).

Запуск модульных тестов:

```bash
cd Sources/YomU
./gradlew :app:testStandardDebugUnitTest
```

</details>

<details>
<summary>Структура проекта</summary>

```text
Sources/YomU/                  исходники Android-приложения (Kotlin, Jetpack Compose, XML)
.github/workflows/ci.yml       workflow непрерывной интеграции
CHANGELOG.md, CHANGELOG.ru.md  список изменений (EN / RU)
LICENSE, NOTICE                лицензия и уведомления сторонних компонентов
```

</details>

> [!NOTE]
> - Некоторые сторонние нативные библиотеки используют выравнивание ELF 4 КБ. Устройства с размером страницы 16 КБ не проверялись.
> - YomU использует открытую экосистему Tachiyomi/Mihon. Расширения и источники принадлежат их авторам; подробности в [LICENSE](LICENSE) и [NOTICE](NOTICE).

## Лицензия

Apache License 2.0. Полный текст: [LICENSE](LICENSE).
