# Security Policy

Русская версия ниже · [English](#english) · [Русский](#русский)

---

## English

### Supported Versions

Security fixes are released for the latest version on [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).

| Version | Supported |
|---|---|
| `1.0.5` (latest) | Yes |
| `< 1.0.5` | No |

### Reporting a Vulnerability

Do not open a public issue for security vulnerabilities. Report them privately using [GitHub Security Advisories](https://github.com/maxmasquarade11/YomU/security/advisories/new) with:
- Affected version and Android version.
- Steps to reproduce or proof of concept.
- Potential impact.

### Verifying Official APK Releases

Official YomU builds use package name `app.yomu` and are signed with the following certificate. Verify any downloaded APK before installing:

```bash
apksigner verify --print-certs YomU-1.0.5-universal.apk
```

Expected V2 signing certificate SHA-256 digest:

```text
1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e
```

---

## Русский

### Поддерживаемые версии

Исправления безопасности выпускаются только для последней версии в [GitHub Releases](https://github.com/maxmasquarade11/YomU/releases/latest).

| Версия | Поддержка |
|---|---|
| `1.0.5` (последняя) | Да |
| `< 1.0.5` | Нет |

### Сообщение об уязвимости

Уязвимости безопасности не следует публиковать в открытых Issues. Для приватного сообщения используется [GitHub Security Advisories](https://github.com/maxmasquarade11/YomU/security/advisories/new). Желательно указать:
- затронутую версию YomU и версию Android;
- шаги воспроизведения или PoC;
- возможное влияние.

### Проверка официальных сборок APK

Официальные сборки YomU используют идентификатор пакета `app.yomu` и подписываются одним сертификатом. Проверить скачанный APK перед установкой можно командой:

```bash
apksigner verify --print-certs YomU-1.0.5-universal.apk
```

Ожидаемый SHA-256 отпечаток сертификата подписи V2:

```text
1f25c59988ce44057de4014de3560209c8941fe322bcedff74a2fc1d9ca5900e
```
