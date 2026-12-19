# Baseline Profiles и замер холодного старта

Модуль `:baselineprofile` генерирует реальные ART-профили для ускорения холодного старта SvagaTV и навигации по локальному экрану статистики, а также содержит бенчмарки холодного старта (без профиля vs с упакованным Baseline Profile). Сетевые задержки и декодирование видео этот модуль не замеряет.

Плагин Gradle создаёт варианты `nonMinifiedRelease` (для снятия профиля) и `benchmarkRelease` (для замеров). Оба устанавливаются с идентификатором **`com.oleshaentertainment.svagatv.benchmark`** и подписываются локальным отладочным ключом — отдельно от релизного `com.oleshaentertainment.svagatv` и `.dev`/`.debug` сборок. Эти APK предназначены только для локальных измерений и никогда не публикуются.

## Требования

- JDK 21;
- эмулятор/устройство с API 33+ (либо устройство с root на API 28+);
- одно подключённое устройство, чистая установка benchmark-сборки со стандартными вкладками (генератор использует стабильные resource ID, не входит в аккаунт и не открывает стримы).

## Генерация профиля

Из корня репозитория (Windows PowerShell):

```powershell
.\gradlew.bat :app:generateBaselineProfile '-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile' --no-daemon
```

Плагин сохраняет `baseline-prof.txt` и `startup-prof.txt` в `app/src/main/generated/baselineProfiles/` — оба файла нужно коммитить. Обычные сборки (`assembleDev`, `assembleRelease`) используют уже сохранённые профили, без подключения устройства.

После генерации соберите `assembleRelease` и убедитесь, что внутри APK лежат непустые `assets/dexopt/baseline.prof` и `assets/dexopt/baseline.profm`. В правилах должен присутствовать `ThystTVApp` (текущее имя класса `Application`).

## Замер на физическом устройстве

Проводить на холодном устройстве с фиксированными настройками:

```powershell
.\gradlew.bat :baselineprofile:connectedBenchmarkReleaseAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.tzii.thysttv.baselineprofile.StartupBenchmarks' --no-daemon
```

Сырые JSON-отчёты и Perfetto-трейсы хранятся в `baselineprofile/build/outputs/` и в репозиторий не коммитятся.

Ссылки: [Android Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile), [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview).
