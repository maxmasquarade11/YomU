# Contributing to YomU

Русская версия ниже · [English](#english) · [Русский](#русский)

---

## English

Contributors are welcome. Bug fixes, UI/UX refinements, Jetpack Compose migrations, performance work, unit tests, and translations (`base`, `ru`, `uk`) are all appreciated.

### AI-Assisted Contributions

AI tools are welcome when they genuinely help. Please make sure that before opening a pull request:
- Every changed line has been reviewed and understood.
- The diff stays focused on the task without unnecessary rewrites or speculative changes.
- Relevant unit tests and builds have been run locally.

### Where Help Is Useful

- Migrating legacy XML/Conductor screens to Jetpack Compose with Material 3 Expressive.
- Fixing UI, layout, and accessibility issues across phone and tablet sizes.
- Hardening networking, backup/restore, updater, and storage paths.
- Expanding unit tests in `:domain` and `:app`.
- Improving translations in `Sources/YomU/i18n/src/commonMain/moko-resources/`.

### Project Layout

```text
Sources/YomU/
  app/            Main Android application, UI controllers, jobs, updater
  domain/         Use cases, models, repository interfaces
  data/           SQLDelight schema, migrations, repository implementations
  presentation/   Shared Jetpack Compose screens and theme components
  i18n/           moko-resources localization (base, ru, uk)
  core/           Shared utilities and preferences
  source/         Source API contracts
```

### Local Setup & Verification

Requirements: **JDK 25** and **Android SDK** with `compileSdk 37.2`.

```bash
cd Sources/YomU

# Run unit tests
./gradlew :domain:testDebugUnitTest :app:testStandardDebugUnitTest

# Build debug APK (installs alongside release as app.yomu.debug)
./gradlew :app:assembleStandardDebug

# Verify release compilation without private signing keys
./gradlew :app:assembleStandardRelease -PyomuAllowDebugReleaseSigning=true
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

### Pull Request Checklist

- Keep `applicationId = "app.yomu"` unchanged.
- Never commit keystores, `keystore.properties`, tokens, APKs, or crash logs.
- Keep commits small and descriptive in English.
- Add new user-facing strings to `base`, `ru`, and `uk` `strings.xml`.
- Add or update unit tests when changing business logic, parsing, or security checks.
- Verify that `:domain:testDebugUnitTest` and `:app:testStandardDebugUnitTest` pass.

---

## Русский

Участие в разработке приветствуется. Полезны исправления ошибок, улучшения UI/UX, перенос экранов на Jetpack Compose, оптимизации, модульные тесты и переводы (`base`, `ru`, `uk`).

### Использование ИИ

Использование ИИ-инструментов приветствуется, если они помогают решать задачу. Перед открытием pull request рекомендуется:
- просмотреть и понять все внесённые изменения;
- не добавлять лишних переписываний и не относящихся к задаче правок;
- проверить сборку и прогон тестов локально.

### Направления, где нужна помощь

- Перенос оставшихся XML/Conductor-экранов на Jetpack Compose и Material 3 Expressive.
- Исправление багов вёрстки и доступности на смартфонах и планшетах.
- Усиление безопасности сети, резервного копирования, обновлений и работы с хранилищем.
- Расширение модульных тестов в `:domain` и `:app`.
- Улучшение локализации в `Sources/YomU/i18n/src/commonMain/moko-resources/`.

### Структура модулей

```text
Sources/YomU/
  app/            Основное Android-приложение, экраны, фоновые задачи, обновления
  domain/         Интеракторы, модели и интерфейсы репозиториев
  data/           Схема SQLDelight, миграции и реализации репозиториев
  presentation/   Общие экраны Jetpack Compose и компоненты темы
  i18n/           Локализация moko-resources (base, ru, uk)
  core/           Общие утилиты и настройки
  source/         Контракты API источников
```

### Локальная сборка и проверка

Требования: **JDK 25** и **Android SDK** с `compileSdk 37.2`.

```bash
cd Sources/YomU

# Запуск модульных тестов
./gradlew :domain:testDebugUnitTest :app:testStandardDebugUnitTest

# Сборка debug APK (ставится рядом с релизом как app.yomu.debug)
./gradlew :app:assembleStandardDebug

# Проверка release-сборки без приватных ключей подписи
./gradlew :app:assembleStandardRelease -PyomuAllowDebugReleaseSigning=true
```

В Windows PowerShell используется `.\gradlew.bat`.

### Чек-лист перед pull request

- Не изменять `applicationId = "app.yomu"`.
- Не коммитить keystore, `keystore.properties`, токены, APK и логи падений.
- Оформлять понятные и компактные коммиты на английском языке.
- Добавлять новые пользовательские строки сразу в `base`, `ru` и `uk` `strings.xml`.
- Добавлять или обновлять модульные тесты при изменении логики, парсинга и проверок безопасности.
- Убедиться, что проходят `:domain:testDebugUnitTest` и `:app:testStandardDebugUnitTest`.
