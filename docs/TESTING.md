# Тестирование SvagaTV

## Базовые проверки перед релизом и мержем

Для изменений в Android-коде (в Windows PowerShell используйте `.\gradlew.bat`, на Linux/macOS — `./gradlew`):

```powershell
.\gradlew.bat test
.\gradlew.bat lintDebug
```

Для проверки релизных скриптов и контрактов апдейтера:

```powershell
node --test .github/workflows/release.test.mjs scripts/release/*.test.mjs
python scripts/check-updater-contracts.py
```

Релизная сборка (`assembleRelease`) без ключа подписи собирает неподписанный APK и не заменяет подписанный релиз из GitHub Actions (`.github/workflows/release.yml`).

## Локальные сборки и dev-инструменты Сваги+

Для разработки есть два варианта сборки с dev-инструментами:

- **`installDev` (`.dev`)** — R8-сборка без флага `debuggable` (как релиз, поэтому ART компилирует её заранее — работает быстро и плавно). Включает dev-меню и Chucker из `src/debug`, без LeakCanary, подписывается отладочным ключом, обновления отключены (`UPDATES_ENABLED = false`). Ставится рядом с релизным SvagaTV.
- **`installDebug` (`.debug`)** — отладочная сборка с LeakCanary (на телефоне работает медленнее из-за JIT, используется для отладчика и поиска утечек памяти).

### Настройка окружения

- Нужен **JDK 21** (`jvmToolchain(21)`). Если `JAVA_HOME` указывает на более старую версию, компиляция Hilt упадёт с `invalid source release: 21`.
- В `local.properties` (не коммитится) лежат `sdk.dir` и опциональный `svaga.stagingUrl=https://...`. Адрес staging попадает в `BuildConfig` только в `debug`/`dev` сборках — в CI и релизные APK он никогда не включается.

### Отладка на телефоне с локальным сервером Сваги+

1. Включите беспроводную отладку на Android 11+, подключитесь через `adb pair` / `adb connect` и поставьте сборку (`.\gradlew.bat installDev`).
2. Для локального бэкенда Сваги+ запустите API (порт `5016`) и Vite dev server (порт `5170`), пробросьте порт:
   ```powershell
   adb reverse tcp:5170 tcp:5170
   ```
   и выберите «Local» в dev-меню. В `debug`/`dev` сборках HTTP без TLS разрешён только для `localhost` и `127.0.0.1` (`app/src/debug/res/xml/network_security_config.xml`).

### Что есть в dev-меню

Открывается через Настройки → Свага+ → Инструменты разработчика или нажатием на жёлтую плашку `DEV · <backend>` сверху (долгое нажатие скрывает плашку):

- выбор бэкенда: Prod / Staging (если задан в `local.properties`) / Local / свой URL — у каждого бэкенда отдельное хранилище токена;
- аккаунт: декодированный JWT зрителя, проверка токена на сервере, «испортить токен» (проверка сброса сессии на `401`/`422`);
- WebView: очистка cookies Twitch и данных сайта Сваги+ для активного бэкенда;
- сеть: Chucker-инспектор для HTTP-запросов Сваги+ (`Authorization`, `Cookie` и `Set-Cookie` скрыты).

Код dev-инструментов лежит в `app/src/debug/` и вызывается через `devtools/DevTools` (в релизе — пустая заглушка).

## Юнит-тесты и превью вёрстки

- Ресурсные и UI-тесты гоняются на Robolectric (`testOptions.unitTests.isIncludeAndroidResources = true`) с выключенным Conscrypt.
- Тесты вёрстки генерируют PNG-превью в `app/build/ui-previews/` (меню плеера, статистика, иконки лаунчера и уведомлений при 100% и 200% масштабе шрифта).
- Автотесты проверяют парсинг, состояния и вёрстку, но **не заменяют** ручную проверку воспроизведения, звука, жестов, сети и установки APK на реальном телефоне — см. [MANUAL_QA.md](MANUAL_QA.md).

## Baseline Profile

Снятие и замер ART-профилей описаны в [baselineprofile/README.md](../baselineprofile/README.md). Обычные сборки используют уже закоммиченные правила из `app/src/main/generated/baselineProfiles/` и не требуют подключённого устройства.
