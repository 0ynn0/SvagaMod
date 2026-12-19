# Распространение SvagaTV

## Основной канал: GitHub Releases

Релизы собираются и публикуются автоматически через [.github/workflows/release.yml](../.github/workflows/release.yml) по пушу аннотированного/подписанного тега `v<версия>` (например, `v0.1.0`) на релизный коммит:

1. Workflow проверяет, что тег запушил владелец репозитория (`NekitTOP4IK`), версия тега совпадает с `versionName` в `app/build.gradle.kts`, а файл `docs/release-notes/<версия>.md` существует и заполнен.
2. Запускаются юнит-тесты и `lintDebug`.
3. Собирается и подписывается релизный APK ключом из GitHub Actions Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
4. Скрипт `scripts/release/verify-apk.sh` проверяет `applicationId` (`com.oleshaentertainment.svagatv`), `versionName`, `versionCode` и совпадение сертификата с запиненным отпечатком в `scripts/release/official-signing-certificate.sha256`.
5. Публикуется обычный GitHub Release (не prerelease — чтобы работала ссылка `releases/latest` для сайта Сваги+ и встроенного апдейтера) с тремя файлами:
   - `SvagaTV-<версия>.apk`
   - `SvagaTV-<версия>.apk.sha256`
   - `SvagaTV.apk` (стабильное имя для постоянной ссылки `https://github.com/NekitTOP4IK/svagatv/releases/latest/download/SvagaTV.apk`)

Проверка подписи и контрольной суммы описана в [APK_VERIFICATION.md](APK_VERIFICATION.md).

## Встроенные обновления

- В релизных сборках `BuildConfig.UPDATES_ENABLED = true`, а автопроверка обновлений включена по умолчанию (раз в 24 часа).
- В `dev`-сборке (`com.oleshaentertainment.svagatv.dev`) обновления отключены (`BuildConfig.UPDATES_ENABLED = false`), чтобы не предлагать релизный APK поверх дев-пакета.
- Отдельного канала пререлизов пока нет: на этапе беты выходят частые обычные релизы начиная с `0.1.0`.

## Возможные каналы в будущем (IzzyOnDroid / F-Droid)

- **IzzyOnDroid**: подхватывает подписанные разработчиком APK из GitHub Releases, но имеет ограничение на размер APK (~30 МБ) и пометку `NonFreeComp` для `play-services-cronet` и ML Kit. При желании выйти туда позже потребуются per-ABI APK splits (`arm64-v8a`) и обновление `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` перед каждым тегом.
  - Актуальный `AllowedAPKSigningKeys` для SvagaTV:
    ```text
    186814d374fe88b7866ea0a9dfb92a4000d798f74ddaf8038ecfa781ea0297c0
    ```
- **F-Droid (main)**: собирает из исходников без несвободных библиотек — потребует отдельного `foss`-флейвора без Play Services Cronet и ML Kit, а также выключенной по умолчанию автопроверки обновлений.

## Чеклист перед тегом

- Обновить `versionName` и `versionCode` в `app/build.gradle.kts`.
- Добавить/обновить `docs/release-notes/<версия>.md`, `app/src/main/res/raw/svagatv_changelog.md`, `CHANGELOG.md` и `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
- Прогнать `dev` → `beta` (зелёный CI) → `main`, и только затем ставить тег `v<версия>`.
