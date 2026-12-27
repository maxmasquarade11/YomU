# Security Policy

Русская версия ниже · [English](#english) · [Русский](#русский)

---

## English

### Supported Versions

Security fixes are released for the latest version on [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).

| Version | Supported |
|---|---|
| `1.0.10` (latest) | Yes |
| `< 1.0.10` | No |

### Reporting a Vulnerability

Do not open a public issue for security vulnerabilities. Report them privately using [GitHub Security Advisories](https://github.com/maxmasquarade11/YomU/security/advisories/new) with:
- Affected version and Android version.
- Steps to reproduce or proof of concept.
- Potential impact.

### Verifying Official APK Releases

Official YomU builds use package name `app.yomu` and are signed with the following certificate. Verify any downloaded APK before installing:

```bash
apksigner verify --print-certs YomU-1.0.10-universal.apk
sha256sum -c SHA256SUMS.txt
```

Expected V2 signing certificate SHA-256 digest:

```text
1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e
```

Release checksums (`YomU-1.0.10-arm64-v8a.apk`, `YomU-1.0.10-universal.apk`) are published in `SHA256SUMS.txt` on the release page and mirrored in `README.md` / `CHANGELOG.md`.

### Extension Trust Model

Extensions run inside the YomU application process and have access to app data. Only add extension repositories from trusted sources. Extensions signed with a configured repository's `signingKey` are trusted automatically. The Keiyoushi extension signing certificate SHA-256 (`9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2`) is built-in trusted so Keiyoushi-signed extensions continue working across fresh installs and restored backups; this built-in trust can be toggled in **Browse → Trust built-in Keiyoushi signing key**.

---

## Русский

### Поддерживаемые версии

Исправления безопасности выпускаются только для последней версии в [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).

| Версия | Поддержка |
|---|---|
| `1.0.10` (последняя) | Да |
| `< 1.0.10` | Нет |

### Сообщение об уязвимости

Уязвимости безопасности не следует публиковать в открытых Issues. Для приватного сообщения используется [GitHub Security Advisories](https://github.com/maxmasquarade11/YomU/security/advisories/new). Желательно указать:
- затронутую версию YomU и версию Android;
- шаги воспроизведения или PoC;
- возможное влияние.

### Проверка официальных сборок APK

Официальные сборки YomU используют идентификатор пакета `app.yomu` и подписываются одним сертификатом. Проверить скачанный APK перед установкой можно командой:

```bash
apksigner verify --print-certs YomU-1.0.10-universal.apk
sha256sum -c SHA256SUMS.txt
```

Ожидаемый SHA-256 отпечаток сертификата подписи V2:

```text
1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e
```

Контрольные суммы (`YomU-1.0.10-arm64-v8a.apk`, `YomU-1.0.10-universal.apk`) публикуются в файле `SHA256SUMS.txt` на странице релиза и дублируются в `README.ru.md` / `CHANGELOG.ru.md`.

### Модель доверия расширениям

Расширения исполняются в процессе приложения YomU и получают доступ к его данным, поэтому добавлять рекомендуется только проверенные репозитории. Расширения, подписанные ключом `signingKey` добавленного репозитория, доверяются автоматически. SHA-256 сертификата подписи Keiyoushi (`9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2`) включён в список встроенного доверия для корректной работы расширений после чистой установки и восстановления резервных копий; встроенное доверие можно переключить в **Поисковик → Доверять встроенному ключу Keiyoushi**.
