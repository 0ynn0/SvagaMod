# SvagaMod для Olesha

Ветка `svagamod` содержит два самостоятельных Android-проекта.

- [SvagaMod 0.5.66-beta-svaga3](SvagaMod/) — модификация ReTwitch со стилями ников, значками, центром зрителя и голосованием в чате Olesha. [Как собрать APK](SvagaMod/SVAGAMOD.md) · [Лицензия](SvagaMod/LICENSE) · [Уведомления авторов](SvagaMod/NOTICE).
- [SvagaTV](app/) — исходный клиент. Его документация приведена ниже. Команды Gradle в корне и исходные GitHub Actions относятся к SvagaTV.

Для сборки SvagaMod сначала перейдите в каталог `SvagaMod`, затем следуйте инструкции в `SVAGAMOD.md`.

---

<p align="center">
  <img src="docs/images/brand/svagaplus.png" width="96" alt="Иконка SvagaTV: утка в красной кепке и очках">
</p>

<h1 align="center">SvagaTV</h1>

<p align="center">
  Клиент Twitch для Android с интеграцией <a href="https://svagaplus.com">Сваги+</a>.<br>
  <sub>An Android Twitch client with Svaga+ integration. Russian-first; based on ThystTV and Xtra.</sub>
</p>

<p align="center">
  <a href="https://github.com/NekitTOP4IK/svagatv/releases/latest"><img alt="Последний релиз" src="https://img.shields.io/github/v/release/NekitTOP4IK/svagatv?style=for-the-badge&label=%D1%80%D0%B5%D0%BB%D0%B8%D0%B7"></a>
  <a href="https://github.com/NekitTOP4IK/svagatv/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/NekitTOP4IK/svagatv/ci.yml?style=for-the-badge&label=CI"></a>
  <a href="LICENSE"><img alt="Лицензия AGPL-3.0" src="https://img.shields.io/github/license/NekitTOP4IK/svagatv?style=for-the-badge&label=%D0%BB%D0%B8%D1%86%D0%B5%D0%BD%D0%B7%D0%B8%D1%8F"></a>
</p>

<p align="center">
  <a href="https://github.com/NekitTOP4IK/svagatv/releases/latest/download/SvagaTV.apk"><strong>Скачать APK</strong></a>
  ·
  <a href="#возможности">Возможности</a>
  ·
  <a href="#установка">Установка</a>
  ·
  <a href="#сборка-из-исходников">Сборка</a>
  ·
  <a href="#благодарности">Благодарности</a>
</p>

---

> [!WARNING]
> Приложение всё ещё в бете и может не всегда работать корректно! Если вы столкнулись с ошибками - пишите в
> [Issues](https://github.com/NekitTOP4IK/svagatv/issues)! А если есть предложение по улучшению - создавайте
> [Pull Request](https://github.com/NekitTOP4IK/svagatv/pulls) (если знаете, что делаете) или напишите
> [предложение в центре зрителя](https://svagaplus.com/viewer/suggestions).

## Что это

**SvagaTV** - клиент Twitch для Android с интеграцией [Сваги+](https://svagaplus.com), форк
[ThystTV](https://github.com/tzii/ThystTV) (который ещё и форк [Xtra](https://github.com/crackededed/Xtra), вот так да).
Сделано в попытке повторить интерфейс Twitch (вроде получилось), а также добавлена интеграция Сваги+ -
кастомизация ника, кастомные значки, соцрейтинг.

## Возможности

### Свага+

- Стили ников из Сваги+ в чате: цвета, градиенты, свечение, обводка, шрифты и картинки-пресеты.
- Вход в Свагу+ через Twitch и центр зрителя: свой стиль ника с предпросмотром, соцрейтинг.

### Чат как в Twitch

- Прогнозы: плашка над чатом, ставки баллами канала, понятные сообщения об ошибках.
- Опросы, включая дополнительные голоса за баллы канала.
- Награды за баллы канала, в том числе «Выделить моё сообщение».
- Все виды системных сообщений: подписки, подарки, рейды, юбилеи модерации и другие.
- Уведомления о смене режима чата (только для подписчиков, медленный режим и т. п.).
- Общий чат нескольких каналов с аватаром канала-источника.
- Подгрузка сообщений, пропущенных при переподключении.
- Эмоуты 7TV, BTTV и FFZ, включая живое обновление набора 7TV.

### Плеер

- Вертикальный режим с панелью стримера, как в Twitch.
- Перемотка прямого эфира назад и кнопка «В эфир».
- Восстановление оригинального звука на заглушённых участках VoD (fMP4) и разметка таких участков на полосе перемотки.
- Плавающий чат поверх видео в полноэкранном режиме.
- Жесты: перемотка, скорость, яркость, громкость; масштаб щипком.
- Выбор качества по разрешению, частоте кадров и кодеку.

### Остальное

- Отслеживаемые каналы: закреплённые сверху, разделы «В эфире» и «Не в эфире».
- Пульсирующая точка эфира и таймер трансляции.
- Локальная статистика просмотра: она остаётся на телефоне.
- Обновления прямо из приложения, со списком изменений.
- Аккуратная работа с вырезом камеры и строкой состояния.

## Установка

1. Скачайте [SvagaTV.apk](https://github.com/NekitTOP4IK/svagatv/releases/latest/download/SvagaTV.apk).
   Ссылка всегда ведёт на последнюю версию. Все версии - на странице
   [релизов](https://github.com/NekitTOP4IK/svagatv/releases).
2. Откройте файл на телефоне и разрешите установку из этого источника, если Android попросит.
3. Дальше приложение само предложит обновиться, когда выйдет новая версия.

Нужен Android 6.0 или новее. К каждому релизу приложен файл `.sha256` для проверки APK.

SvagaTV распространяется независимо и не связан с Twitch Interactive или Amazon.

## Сборка из исходников

Понадобятся Android Studio (текущая стабильная версия), JDK 21 и Android SDK.

```powershell
.\gradlew.bat assembleDev        # сборка для разработки, ставится рядом с релизной
.\gradlew.bat test               # юнит-тесты
.\gradlew.bat lintDebug          # проверка lint
```

На Linux и macOS - то же самое через `./gradlew`. Подписанные релизы собирает GitHub Actions по тегу
`v<версия>`.

## Документация

- [Тестирование](docs/TESTING.md)
- [Ручная проверка](docs/MANUAL_QA.md)
- [Плеер](docs/PLAYER.md)
- [Жесты](docs/GESTURE_SYSTEM.md)

## Благодарности

- [Xtra](https://github.com/crackededed/Xtra) - основа клиента и годы работы, без которых этого форка бы не было.
- [ThystTV](https://github.com/tzii/ThystTV) - плеер, плавающий чат, статистика, обновлялка и многое другое.
- [Frosty](https://github.com/tommyxchow/frosty) Томми Чоу (AGPL-3.0) - переписаны на Kotlin: пульсирующая
  точка эфира и таймер трансляции, закреплённые и офлайн-разделы в отслеживаемых, заглушки при загрузке,
  уведомления в чате.

## Лицензия

SvagaTV распространяется по лицензии [GNU Affero General Public License v3.0](LICENSE).
