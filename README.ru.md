<div align="center">
  <img src="assets/yomu-icon.svg" alt="YomU" width="104" />
  <h1>YomU</h1>
  <p>Открытая читалка манги, манхвы и комиксов для Android — альтернатива Tachiyomi/Mihon на Material 3 Expressive.</p>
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
    <a href="#скриншоты">Скриншоты</a> ·
    <a href="#добавление-расширений-keiyoushi">Расширения</a> ·
    <a href="#загрузка">Загрузка</a> ·
    <a href="#частые-вопросы-и-приватность">FAQ</a> ·
    <a href="#технические-детали">Сборка</a>
  </p>
</div>

---

YomU — читалка манги, манхвы и комиксов для Android, независимая альтернатива Tachiyomi/Mihon с интерфейсом Material 3 Expressive, прямой поддержкой репозиториев Keiyoushi (`index.pb`), локальными и удалёнными резервными копиями, загрузками, трекерами и статистикой чтения.

## Возможности

| Раздел | Кратко |
|---|---|
| **Читалка** | Постраничные и вебтун-режимы, развороты, разделение, обрезка полей, фильтры, зоны нажатия, динамический акцент ползунка от обложки, опциональное нативное улучшение изображения CPU/Vulkan GPU (`BETA`, для производительных устройств). |
| **Библиотека** | Сетка и список, категории и скрытые категории, обновлённая шапка манги, карточка продолжения чтения, настройка стороны кнопки быстрого чтения, свой интервал обновлений (`1–168 ч`), проверка выбранных доп. источников. |
| **Недавние и обновления** | Переключатель «История» / «Обновления», раскрываемые подглавы, действия свайпом, время последнего обновления. |
| **Источники и расширения** | Компактная сетка плиток 2/3 колонки с меню по долгому нажатию, подсказки источников с большим числом глав, чипы сохранённых поисков, репозитории `index.pb` и JSON, пресет Keiyoushi в одно нажатие, подтверждение ссылок `tachiyomi://add-repo`. |
| **Темы и экран** | Material 3 Expressive и MaterialKolor для светлой, тёмной, AMOLED и цветных палитр, выбор стиля интерфейса (`Стоковый`, `Минимализм`, `Без обводки`), выбор частоты обновления экрана (`Системная`, `60 Гц`, `120 Гц`). |
| **Статистика** | Сетка карточек (Bento) с основными показателями и детализацией чтения. |
| **Обновления** | Тихая фоновая проверка GitHub Releases, разовое предложение новой версии, режим «Спрашивать перед загрузкой», выбор APK под ABI и проверка SHA-256. |

## Скриншоты

<div align="center">
  <table>
    <tr>
      <td align="center"><img src="assets/screenshots/library.png" alt="Библиотека" width="240" /><br /><sub><b>Библиотека</b></sub></td>
      <td align="center"><img src="assets/screenshots/manga.png" alt="Карточка манги" width="240" /><br /><sub><b>Карточка манги</b></sub></td>
    </tr>
    <tr>
      <td align="center"><img src="assets/screenshots/browse.png" alt="Поисковик" width="240" /><br /><sub><b>Поисковик</b></sub></td>
      <td align="center"><img src="assets/screenshots/appearance.png" alt="Темы и экран" width="240" /><br /><sub><b>Темы и экран</b></sub></td>
    </tr>
  </table>
</div>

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

Последний релиз: **YomU 1.0.14** (`2026-12-31`, `versionCode 15`) — [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest)

| Файл | Размер | SHA-256 | Примечание |
|---|---|---|---|
| `YomU-1.0.14-arm64-v8a.apk` | `36 231 748` байт | `d89cbd4ec72e3fcd77005e9b7f5274a979596b1ee96cd1f930ddaf268c7fccc4` | Рекомендуется для современных 64-битных ARM-устройств |
| `YomU-1.0.14-universal.apk` | `79 834 155` байт | `5e10066b1e5e999ad331e4c1b37e38dab4bcb0726a499662bf6b3c4612588ec3` | Все архитектуры (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) |

Контрольные суммы указаны в файле `SHA256SUMS.txt` релиза, а ожидаемый сертификат подписи — в [SECURITY.md](SECURITY.md) (V2 SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`).

```bash
adb install -r YomU-1.0.14-universal.apk
```

История изменений: [CHANGELOG.ru.md](CHANGELOG.ru.md) · [CHANGELOG.md](CHANGELOG.md)

## Частые вопросы и приватность

<details>
<summary><b>Как YomU связан с Tachiyomi, Mihon, TachiyomiJ2K и Keiyoushi?</b></summary>

YomU — независимый форк с открытым исходным кодом в линейке Tachiyomi, [Mihon](https://mihon.app) и [TachiyomiJ2K](https://github.com/Jays2Kings/tachiyomiJ2K). Проект **не аффилирован и не поддерживается** командами Tachiyomi, Mihon, TachiyomiJ2K или Keiyoushi, а также не связан с другими приложениями или репозиториями под названием «Yomu». Расширения и сторонние источники принадлежат их авторам.

</details>

<details>
<summary><b>Есть ли в YomU встроенные источники манги или контент?</b></summary>

Нет. YomU — только приложение для чтения без встроенных каталогов и защищённого контента. Пользователь добавляет локальные файлы или сторонние репозитории расширений самостоятельно.

</details>

<details>
<summary><b>Собирается ли телеметрия или аналитика?</b></summary>

Нет. В приложении отсутствуют реклама, Firebase Analytics/Crashlytics и телеметрия. Сетевые запросы выполняются только к источникам, репозиториям расширений, трекерам (если подключены) и при проверке обновлений на GitHub Releases.

</details>

<details>
<summary><b>Как проверить подлинность скачанного APK?</b></summary>

Официальные сборки используют пакет `app.yomu` и подписываются одним сертификатом (V2 SHA-256: `1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e`). Команда проверки указана в [SECURITY.md](SECURITY.md).

</details>

## Технические детали

<details>
<summary>Стек</summary>

| Компонент | Версия / значение |
|---|---|
| Пакет | `app.yomu` |
| Минимальный Android | 8.0 (API 26) |
| Compile SDK | 37.2 |
| Kotlin / Gradle / AGP | 2.4.21 / 9.9.4 / 9.5.3 |
| UI | Jetpack Compose (`Material 3 Expressive`, `MaterialKolor 6.1.0`), XML Views |
| Изображения | Coil 3 (`coil-compose`) |
| DI | Koin 4.2.2 |
| Ключевые AndroidX | `appcompat 1.8.0`, `constraintlayout 2.2.2`, `recyclerview 1.4.0`, `swiperefreshlayout 1.2.0`, `browser 1.10.0`, `window 1.5.1` |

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

Конфигурация подписи релиза хранится локально вне репозитория. Для release-сборки укажите `-PyomuSigningDir=<путь>` (или `-PyomuAllowDebugReleaseSigning=true` для локальной release-сборки с debug-подписью).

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
.github/                       CI workflow, шаблоны issue/PR
assets/                        иконка приложения и скриншоты для README
CHANGELOG.md, CHANGELOG.ru.md  список изменений (EN / RU)
CONTRIBUTING.md, SECURITY.md   руководство контрибутора и политика безопасности
LICENSE, NOTICE                лицензия и уведомления сторонних компонентов
```

</details>

> [!NOTE]
> - При разработке YomU открыто используются нейросети и ИИ-инструменты — это не скрывается; изменения проверяются и тестируются перед релизом.
> - Некоторые сторонние нативные библиотеки используют выравнивание ELF 4 КБ. Устройства с размером страницы 16 КБ не проверялись.
> - YomU использует открытую экосистему Tachiyomi/Mihon. Расширения и источники принадлежат их авторам; подробности в [LICENSE](LICENSE) и [NOTICE](NOTICE).

## Участие в разработке

Участие в разработке приветствуется — в том числе с использованием ИИ-инструментов, если изменения проверены и протестированы локально. Подробности о структуре модулей, сборке и требованиях к PR указаны в [CONTRIBUTING.md](CONTRIBUTING.md).

## Лицензия

Apache License 2.0. Полный текст: [LICENSE](LICENSE).
