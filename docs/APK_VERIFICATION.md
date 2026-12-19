# Проверка официальных APK SvagaTV

Каждый официальный релизный APK SvagaTV подписывается одним и тем же релизным ключом и публикуется на [GitHub Releases](https://github.com/NekitTOP4IK/svagatv/releases). Эта инструкция позволяет убедиться, что скачанный файл — подлинная, неизменённая сборка SvagaTV.

## Официальные реквизиты

| Поле | Значение |
|---|---|
| Идентификатор пакета (`applicationId`) | `com.oleshaentertainment.svagatv` |
| SHA-256 сертификата подписи | `18:68:14:D3:74:FE:88:B7:86:6E:A0:A9:DF:B9:2A:40:00:D7:98:F7:4D:DA:F8:03:8E:CF:A7:81:EA:02:97:C0` |

Тот же отпечаток без разделителей (формат для утилит проверки и репозиториев вроде F-Droid / IzzyOnDroid):

```text
186814d374fe88b7866ea0a9dfb92a4000d798f74ddaf8038ecfa781ea0297c0
```

Все официальные обновления SvagaTV подписываются этим ключом. Если ключ когда-нибудь придётся сменить, об этом будет явно объявлено в заметках к релизу.

> Сборки для разработки (`com.oleshaentertainment.svagatv.dev` и `com.oleshaentertainment.svagatv.debug`) подписываются отладочным ключом и **не** совпадают с этим отпечатком.

## Проверка сертификата подписи

### Через `apksigner` (Android SDK build-tools)

```bash
apksigner verify --print-certs SvagaTV-X.Y.Z.apk
```

В выводе должна быть строка:

```text
Signer #1 certificate SHA-256 digest: 186814d374fe88b7866ea0a9dfb92a4000d798f74ddaf8038ecfa781ea0297c0
```

### Через `keytool` (любой JDK)

```bash
keytool -printcert -jarfile SvagaTV-X.Y.Z.apk
```

Сравните строку `SHA256:` с отпечатком выше.

### Через AppVerifier (прямо на телефоне)

[AppVerifier](https://github.com/soupslurpr/AppVerifier) умеет проверять и установленное приложение, и APK-файл. Используйте эти данные:

```text
com.oleshaentertainment.svagatv
18:68:14:D3:74:FE:88:B7:86:6E:A0:A9:DF:B9:2A:40:00:D7:98:F7:4D:DA:F8:03:8E:CF:A7:81:EA:02:97:C0
```

## Проверка контрольной суммы файла

К каждому релизу на GitHub приложены `SvagaTV-X.Y.Z.apk`, файл контрольной суммы `SvagaTV-X.Y.Z.apk.sha256` и стабильная копия `SvagaTV.apk`.

```bash
# Linux / macOS:
sha256sum -c SvagaTV-X.Y.Z.apk.sha256

# Windows PowerShell:
Get-FileHash SvagaTV-X.Y.Z.apk -Algorithm SHA256
```

## Если Android пишет «Приложение не установлено» / конфликт подписи

- **Обновляетесь с предыдущего официального SvagaTV?** Все релизы подписаны одним ключом и ставятся поверх друг друга. Если установка сорвалась — перекачайте APK (чаще всего файл битый) и сверьте SHA-256.
- **Стояла локальная или чужая самособранная версия с тем же `applicationId`?** У неё другая подпись — сначала удалите старую сборку (локальные данные и статистика при этом сбросятся).
- **Стоит `.dev` сборка, ThystTV или Xtra?** У SvagaTV отдельный пакет `com.oleshaentertainment.svagatv`, поэтому он спокойно ставится рядом без конфликтов.
- **Отпечаток не совпадает с указанным выше?** Не устанавливайте такой APK. Скачивайте SvagaTV только с [github.com/NekitTOP4IK/svagatv/releases](https://github.com/NekitTOP4IK/svagatv/releases).
