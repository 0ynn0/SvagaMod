# SvagaMod

**SvagaMod** — неофициальная модификация Twitch для Android на базе [ReTwitch](https://github.com/reyohoho/ReTwitch-src) с интеграцией Сваги+. Проект не связан с Twitch и разработчиками исходных приложений.

**[Скачать APK](https://github.com/0ynn0/SvagaMod/releases/latest)** · [Все версии](https://github.com/0ynn0/SvagaMod/releases) · [Сообщить об ошибке или предложить идею](https://github.com/0ynn0/SvagaMod/issues/new/choose) · [English](#english)

## Установка и обновления

1. Откройте [последний релиз SvagaMod](https://github.com/0ynn0/SvagaMod/releases/latest). В разделе **Assets** скачайте `SvagaMod-<версия>.apk`.
2. Откройте APK на телефоне и подтвердите установку. SvagaMod можно установить рядом с Twitch и ReTwitch. У каждого приложения свои настройки и учётные записи.
3. Откройте **SvagaMod → Свага+** и войдите через Twitch, чтобы настроить ник или голосовать за других зрителей.

**Для версий до 0.10.0 включительно** потребуется одно ручное обновление. Установите свежий APK поверх текущей версии. Удалять приложение не нужно. Начиная с 0.11.0 обновления доступны в приложении и загружаются только из этого репозитория на GitHub.

## Свага+

В чате Olesha оформление ников и значки видны без входа в Свагу+. Их можно включить или отключить в разделе **SvagaMod → Чат → Значки и ники**.

- **Центр зрителя.** Посмотрите свой рейтинг и подписки, выберите коллекционный значок или снимите его.
- **Оформление ника.** Выберите шрифт, цвет или пресет. Настройте свечение и обводку. В конструкторе линейных и радиальных градиентов можно добавлять и перемещать цветовые точки. Предпросмотр ника обновляется сразу.
- **Сохранённые оформления.** Доступны 10 общих с сайтом слотов для цвета или градиента с эффектами, а также 10 локальных слотов для полного оформления со шрифтом и пресетом.
- **Социальный рейтинг.** Нажмите на ник в чате, чтобы посмотреть рейтинг зрителя. После входа можно проголосовать кнопками «+» и «−».

Чтобы применить оформление в чате, нажмите **Сохранить на канале Olesha**. Сохранение в слот оставляет текущий вид ника в чате без изменений.

## Другие возможности SvagaMod

- Блокировка рекламы в трансляциях и интерфейсе.
- Эмоуты 7TV, BTTV и FFZ, подсветка упоминаний и ответов, расширенная история чата.
- Скачивание клипов и записей трансляций, запись прямых эфиров вместе с чатом.
- Выбор качества видео, управление яркостью и громкостью жестами, настройка главного экрана и вкладок.

[Подробная инструкция по настройке и диагностике](SVAGAMOD.md)

## Ошибки и предложения

[Выберите шаблон «Баг» или «Идея»](https://github.com/0ynn0/SvagaMod/issues/new/choose). В форме для багов есть инструкции по сбору логов и экспорту настроек. Автоматическая отправка отчётов о сбоях отключена. Перед публикацией проверьте вложения и скройте личные данные, коды и ссылки для входа.

## Сборка из исходников

Для сборки SvagaMod нужны JDK 21, Python 3.10+, Android SDK Platform 35, Build Tools 35.0.0 и релизный APK ReTwitch. Версия исходного APK, команды сборки и настройка ключа подписи описаны в [руководстве по сборке](SVAGAMOD.md#сборка-из-релизного-apk).

Готовый файл появится в `kitchen/work/SvagaMod-<версия>.apk`. Для установки следующих локальных сборок поверх текущей используйте тот же ключ подписи.

| Путь | Содержимое |
| --- | --- |
| `kitchen/mod/src` | Код мода и интеграции Сваги+ на Java |
| `kitchen/mod/test` и `kitchen/mod/robolectric` | Тесты логики и интерфейса |
| `kitchen/svaga_release.py` | Сборка SvagaMod из релизного APK |
| `kitchen/retwitch-patches` | Патчи байткода и ресурсов на Kotlin |
| `kitchen/kitchen` | Инструменты сборки и загрузки зависимостей |
| `kitchen/i18n` | Переводы интерфейса |
| [`ci`](https://github.com/0ynn0/SvagaMod/blob/svagamod/ci/README.md) | Автоматическая сборка, проверка и публикация через GitHub Actions |

## Лицензия

SvagaMod распространяется по [GPL-3.0-or-later](LICENSE). В [NOTICE](NOTICE) перечислены авторы, использованные проекты и дополнительные условия по § 7 GPLv3. Изменённые версии необходимо явно обозначать как модификации. Их нельзя распространять под названиями «ReTwitch» или «ReYohoho».

## English

SvagaMod is an unofficial Android Twitch mod based on ReTwitch with Svaga+ integration. It adds custom chat badges, nickname styles, a viewer center and social ratings in Olesha’s chat.

- [Download the latest release](https://github.com/0ynn0/SvagaMod/releases/latest) and install `SvagaMod-<version>.apk`. If you use 0.10.0 or earlier, install the new APK over your existing app once. Version 0.11.0 and later support in-app updates from this repository.
- [Report a bug or suggest a feature](https://github.com/0ynn0/SvagaMod/issues/new/choose).
- [Build instructions](SVAGAMOD.md#сборка-из-релизного-apk) are available in Russian. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for licensing and attribution.
