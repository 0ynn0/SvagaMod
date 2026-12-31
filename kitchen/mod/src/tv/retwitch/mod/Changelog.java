package tv.retwitch.mod;

import android.text.TextUtils;

/**
 * Mod changelog shown in the ReTwitch "About" dialog.
 *
 * <p>Add a new entry at the top of {@link #ENTRIES} with every
 * {@link BuildInfo#VERSION_NAME} bump: {version, Russian items, English
 * items}, one item per line. Not every version reaches the testers: versions
 * since the last one handed out are merged into the current entry.
 */
public final class Changelog {

    private static final String[][] ENTRIES = {
            {"0.19.2",
                    "При открытии стрима история чата из Robotty появляется сразу, без анимации и наложения строк. Новые сообщения сохраняют выбранную анимацию.",
                    "Robotty chat history now appears immediately when you open a stream, without overlapping rows. New messages keep your animation setting."},
            {"0.19.0",
                    "Свага+ на базе ReTwitch 0.5.70-beta",
                    "Svaga+ on ReTwitch 0.5.70-beta"},
            {"0.5.70-beta",
                    "Анмут теперь работает и для записей для подписчиков, открытых через CDN. Убрано возможное падение при обновлении шкалы VOD без её идентификатора.",
                    "Unmute now also works for sub-only VODs opened through the CDN. Fixed a possible crash when updating the timeline of a VOD without its id."},
            {"0.5.69-beta",
                    "В PiP звук больше не выключается при выключении экрана: используется настройка фонового аудио Twitch. По фиксу из ReSvaga.",
                    "Audio no longer stops in PiP when the screen turns off: Twitch's background audio setting is respected. Fix adapted from ReSvaga."},
            {"0.5.68-beta",
                    "Награды за баллы с исчерпанным личным лимитом на трансляцию помечаются крестом (спасибо @0ynn0 за PR #212).\n"
                            + "Для VOD добавлены опции восстановления звука и метки заглушённых участков на шкале (спасибо @0ynn0 за PR #213).\n"
                            + "Полоска кнопок плеера больше не наезжает на переключатель «Только чат» и «Только звук» (спасибо @0ynn0 за PR #215).",
                    "Channel point rewards that reached your per-stream limit are marked with a cross (thanks to @0ynn0 for PR #212).\n"
                            + "VODs gained optional audio restoration and muted section marks on the timeline (thanks to @0ynn0 for PR #213).\n"
                            + "The player control strip no longer overlaps the Chat Only and Audio Only switch (thanks to @0ynn0 for PR #215)."},
            {"0.5.67-beta",
                    "Ссылки на каналы всегда проходят через нативный маршрут ReTwitch, включая холодный запуск. Выбор театра теперь пишется в лог блокировки рекламы.\n"
                            + "После жеста в альбомный режим видео больше не уезжает под боковой чат: восстанавливается его связь с разделителем.",
                    "Channel links always use ReTwitch's native route, including cold starts. The theatre choice is now written to the ad blocking log.\n"
                            + "After a swipe to landscape, video no longer slides under the side chat: its connection to the divider is restored."},
            {"0.18.2",
                    "В меню наград снова виден баланс баллов канала. Он отображается над кнопкой «Как получить…», над кнопкой получения награды и внизу вкладок «Избранное» и «В очереди».",
                    "The channel points balance is back above the How to earn and redeem buttons and at the bottom of Favorites and Queue."},
            {"0.18.0",
                    "В чате, @упоминаниях и карточках зрителей шрифт, раскраска, свечение и обводка выбираются отдельно. Шрифт Сваги+ теперь сочетается с градиентом 7TV или цветом Twitch.",
                    "Chat, mentions and viewer cards now pick the font, fill, glow and outline independently. A Svaga+ font can use a 7TV gradient or a Twitch color."},
            {"0.17.9",
                    "В @упоминаниях и карточках зрителей теперь виден цвет ника из Twitch, в том числе когда в Сваге+ выбран только шрифт.",
                    "Mentions and viewer cards now show Twitch nickname colors, including when only a Svaga+ font is selected."},
            {"0.17.8",
                    "В @упоминаниях и карточках зрителей приоритет теперь у стиля Сваги+, затем у 7TV и Twitch. Оформление обновляется по мере загрузки данных.",
                    "Mentions and viewer cards now prefer Svaga+ styles, followed by 7TV and Twitch. Styles update as they load."},
            {"0.17.5",
                    "Минимальный интервал между попытками отложенной отправки награды сокращён с 0,2 до 0,1 секунды.",
                    "Reduced the minimum retry interval for queued reward redemptions from 200 ms to 100 ms."},
            {"0.17.4",
                    "Пункт «Drops канала» перенесён в раздел «Мои настройки» чата и теперь учитывает светлую и тёмную темы Twitch.",
                    "Channel Drops now appears under My Preferences in chat settings and follows the Twitch light or dark theme."},
            {"0.17.3",
                    "Обновлено оформление меню настроек чата.",
                    "Updated the appearance of the chat settings menu."},
            {"0.17.2",
                    "Обновлены настройки чата.",
                    "Updated chat settings."},
            {"0.17.1",
                    "В режимах «Только чат» и «Только звук» кнопка перезапуска стрима и соседние кнопки больше не перекрывают переключатель возврата к видео.",
                    "In Chat Only and Audio Only modes, the reload button and adjacent controls no longer cover the switch for returning to video."},
            {"0.16.9",
                    "На шкале записи заглушённые и восстановленные участки теперь отображаются сплошными отрезками без вертикальных полос.\nЗвёздочки на наградах сдвинуты ближе к правому верхнему углу. Убраны круг и тёмная обводка. Область нажатия осталась прежней.",
                    "Muted and restored sections now appear as solid bars without vertical seams on the VOD timeline.\nReward stars are closer to the top corner, without a circular background or dark outline. The touch target stays the same size."},
            {"0.16.8",
                    "Во вкладке «Избранное» зажмите награду и перетащите её на нужное место. Порядок сохраняется отдельно для каждого канала и аккаунта.\nИконки наград в «Избранном» теперь такого же размера, как во вкладке «Все». Недоступные награды затемнены и отмечены красным крестиком.",
                    "Press and hold a favorite reward, then drag it to reorder. The order is saved separately for each channel and account.\nReward icons in Favorites now match the size used in All. Unavailable rewards are dimmed and marked with a red cross."},
            {"0.16.6",
                    "В меню наград вкладки «Все», «Избранное» и «В очереди» теперь одинаковой ширины, даже когда виден счётчик очереди.",
                    "The All, Favorites and Queued tabs in the rewards menu now have equal widths, even when the queue count is visible."},
            {"0.16.5",
                    "Если в настройках включён пункт «Избранное и очередь наград», вкладки видны сразу. При повторном открытии меню на том же стриме список наград обновляется в фоне.\nИсправлена ошибка, из-за которой на панели серии просмотров не появлялся крестик. Нажмите его, чтобы скрыть панель до следующего открытия стрима.\nИз карточки награды убрано подробное описание повторных попыток. Отложенная отправка работает по-прежнему.",
                    "With reward favorites and the queue enabled, tabs appear immediately. Reopening the menu on the same stream shows cached rewards while the list refreshes in the background.\nFixed the missing close button on the watch streak panel. Tap it to hide the panel until you reopen the stream.\nRemoved the retry explanation from reward details. Queued redemptions work as before."},
            {"0.16.3",
                    "Исправлено закрытие меню наград при нажатии на поле ввода текста.\nЗвёздочка избранного теперь расположена по центру кружка во вкладках «Все» и «Избранное».\nКрестик в правом верхнем углу панели серии просмотров скрывает её до следующего открытия стрима.",
                    "Fixed the rewards panel closing when tapping the text field.\nCentered the star in both All and Favorites.\nTap the close button in the top right of the watch streak panel to hide it until you reopen the stream."},
            {"0.16.0",
                    "В панели наград появились вкладки «Все», «Избранное» и «В очереди». Нажмите ☆, чтобы добавить награду в избранное. Стартовую вкладку можно выбрать в настройках мода в разделе «Чат → Удобства».\nТаймеры обновляются в реальном времени. Отложенная отправка начинается за секунду до конца кулдауна. Если Twitch сообщает, что ещё рано, попытки продолжаются и после нуля с интервалом от 0,2 с.",
                    "Manage favorites and queued redemptions in the rewards panel. Choose the default tab in Chat settings under Conveniences.\nLive countdowns update in place. Queued attempts start one second before the cooldown ends and continue past zero at least 200 ms apart while Twitch reports a cooldown."},
            {"0.15.0",
                    "Анмут VOD проверяет заглушённые участки сразу при открытии записи. Зелёным отмечены доступные оригиналы. Для красных меток без восстановления звука включите «Заглушённые участки VOD». В настройках плеера появились примеры «До» и «После».",
                    "Unmute VODs checks muted sections when a recording opens. Available originals turn green. Enable Muted VOD sections for red marks without audio restoration. Player settings now include Before and After previews."},
            {"0.14.0",
                    "Анмут VOD в настройках плеера возвращает доступный звук при просмотре и скачивании записей. На шкале красным отмечены заглушённые участки, зелёным — восстановленные.",
                    "Enable Unmute VODs in Player settings to restore available audio during playback and downloads. Red marks muted sections and green marks restored audio."},
            {"0.13.0",
                    "Копирование стиля из карточки зрителя и случайный стиль в редакторе.\nМеню ★ для наград за баллы, остаток лимита и отложенные отправки с отменой.\nЛичная статистика просмотра на устройстве.",
                    "Copy viewer styles or generate a random style.\nPin rewards, view remaining uses and queue or cancel redemptions.\nOptional on-device watch statistics."},
            {"0.12.0",
                    "Свага и Соцрейтинг видны над кнопками «−» и «+» в карточке зрителя. Цвета кнопок и текста зависят от темы. После голосования значения обновляются сразу.",
                    "The viewer card shows Swag and Social rating above the vote buttons. Text and buttons follow the card theme. Scores refresh after voting."},
            {"0.11.0",
                    "SvagaMod распознаёт новые теги GitHub и загружает APK с номером версии в имени файла. Следующие обновления можно установить из приложения.",
                    "SvagaMod now recognizes the new GitHub tags and downloads versioned APK files. Future updates can be installed from the app."},
            {"0.10.0",
                    "Диагностические логи, тестовые отчёты и резервные копии теперь подписаны SvagaMod. Прежние файлы настроек по-прежнему можно импортировать.",
                    "Diagnostic logs, test crash reports and settings backups now use the SvagaMod name. Earlier settings backups can still be imported."},
            {"0.9.0",
                    "Из настроек убраны блок новостей и поддержки, его ссылки и карточка сбора на Boosty.",
                    "Removed the news and support links and the Boosty fundraiser card from settings."},
            {"0.8.0",
                    "В настройках мода у раздела «Свага+» появилась фирменная иконка с уткой.",
                    "The Svaga+ section in mod settings now has its own duck icon."},
            {"0.7.0",
                    "Свага+ · Исправлен вылет при касании точки градиента. Пресеты показаны своим шрифтом или шрифтом ника, а шрифты — в текущем цвете или градиенте.",
                    "Svaga+ · Fixed a crash when tapping a gradient stop. Preset labels use their own font or your nickname font. Fonts show the current nickname color or gradient."},
            {"0.6.0",
                    "Свага+ · Шрифт в профиле, предпросмотр пресетов и шрифтов, палитра и живой предпросмотр ника. Градиенты до 128 точек, слоты Сваги+ и локальные оформления.",
                    "Svaga+ · Profile fonts, styled preset and font lists, a color picker with live nickname preview, gradients with up to 128 stops, viewer slots and local styles."},
            {"0.5.0",
                    "Свага+ · Центр зрителя в стиле настроек ReTwitch. В редакторе ника появился предпросмотр сообщения и конструктор градиентов с подвижными точками, углом и прозрачностью.",
                    "Svaga+ · Viewer center now matches ReTwitch settings. Preview your nickname in chat and customize gradient stops, angle and opacity."},
            {"0.4.0",
                    "Проверка и загрузка обновлений SvagaMod теперь идут только через GitHub 0ynn0/SvagaMod.",
                    "SvagaMod checks and downloads updates exclusively from 0ynn0/SvagaMod on GitHub."},
            {"0.3.0",
                    "Свага+ · Обновлена обработка ответа после входа через Twitch. При сбое видны этап входа и кнопка открытия сайта.",
                    "Svaga+ · Updated Twitch sign-in response handling. Sign-in errors show the failed step and a link to the site."},
            {"0.2.0",
                    "Исправлено пустое окно входа через Twitch в Свагу+. Добавлены индикатор загрузки и повторная попытка.",
                    "Fixed the blank Twitch sign-in window in Svaga+. Added loading feedback and a retry button."},
            {"0.1.0",
                    "SvagaMod · Стили и значки Сваги+, центр зрителя и соцрейтинг на канале Olesha",
                    "SvagaMod · Svaga+ styles, badges, viewer center and social rating on Olesha"},
            {"0.5.66-beta",
                    "Если при переходе по ссылке не удаётся прочитать настройки, ReTwitch открывает нативную страницу канала. В её офлайн-чате работают сторонние смайлы.\n"
                            + "В «Диагностика» > «Лог блокировки рекламы» теперь можно отследить смену каналов, выбор вида страницы, загрузку и отрисовку смайлов.",
                    "If ReTwitch can't read your settings when you open a channel link, it opens the native channel page. Its offline chat supports third-party emotes.\n"
                            + "The log under Diagnostics > Ad blocking log now tracks channel switches, which channel page opens, and how emotes load and render."},
            {"0.5.65-beta",
                    "В панели смайлов вместо пустых ячеек снова видны анимированные смайлы 7TV и BTTV",
                    "Animated 7TV and BTTV emotes now appear in the emote picker again instead of blank cells"},
            {"0.5.64-beta",
                    "Страницы каналов и категорий теперь по умолчанию нативные. В офлайн-чате снова работают сторонние смайлы и значки. Настройка в разделе «Исправления»\n"
                            + "После сбоя сети значки RTE догружаются даже в уже показанных сообщениях. На Android 9 и новее значки в чате сохраняют анимацию\n"
                            + "На Android 9 и новее смайлы 7TV и BTTV по умолчанию загружаются в WebP. У смайлов вроде sTaay вернулась пауза перед повтором анимации\n"
                            + "Упоминания теперь срабатывают и на ник без @. Чтобы вернуть прежний режим, отключите «Упоминания без @» в разделе «Чат» > «Упоминания»\n"
                            + "Разные сообщения с одинаковым текстом снова могут вызвать уведомление. Ответ с упоминанием вызывает одно уведомление",
                    "Channel and category pages now default to native screens. Third-party emotes and badges work in offline chat again. You can change this in Fixes\n"
                            + "RTE badges load again after network failures, including on earlier messages. Animated badges play in chat on Android 9 and newer\n"
                            + "7TV and BTTV emotes now default to WebP on Android 9 and newer. Emotes like sTaay pause again before repeating\n"
                            + "Mentions now also match your nick without @. To require @ again, turn off Mentions without @ in Chat > Mentions\n"
                            + "Separate messages with the same text can each trigger an alert. A reply that also mentions you triggers just one alert"},
            {"0.5.62-beta",
                    "В разделе «Сеть и доступ» и в быстрой настройке прокси теперь называется «Прокси плейлиста». Он помогает разблокировать исходное качество. Через прокси загружается список доступных разрешений, а само видео идёт напрямую с Twitch\n"
                            + "Режим «Авто» сравнивает доступные разрешения, частоту кадров и время ответа серверов для открытого канала\n"
                            + "В списке 17 серверов ReYohoho. Если выбранный сервер не отвечает или передача данных обрывается, мод пробует резервный. Ручной выбор сервера и качества видео сохраняется\n"
                            + "В списке видно, какой сервер отдал плейлист. Кнопка «Обновить все» проверяет серверы и показывает страну, качество, время ответа или причину сбоя\n"
                            + "При выключенном прокси список открывается без сетевых запросов, а ручная проверка проходит без авторизации Twitch\n"
                            + "Поддерживаются прокси с относительными ссылками в плейлисте",
                    "The setting is now called Playlist proxy in Network and access and Quick setup. It helps unlock source quality. The proxy supplies the list of available resolutions, and the video loads directly from Twitch\n"
                            + "Auto compares available resolutions, frame rates and server response times for the current channel\n"
                            + "ReYohoho offers 17 servers. If your server stops responding or a transfer stalls, ReTwitch tries a backup and keeps your manual server and video quality choices\n"
                            + "The server list shows which server supplied the current playlist. Refresh all checks each server and shows its country, video quality, response time or the reason it failed\n"
                            + "With the proxy off, opening the list sends no network requests and manual checks run without Twitch account credentials\n"
                            + "ReTwitch supports proxies that use relative links in playlists"},
            {"0.5.61-beta",
                    "В разделе «Сеть и доступ» появился режим «Авто» для прокси трансляций. Он сравнивает доступные разрешения, частоту кадров и время ответа серверов для открытого канала\n"
                            + "Список серверов ReYohoho расширен до 17. Если выбранный сервер не отвечает или передача данных обрывается, мод пробует резервный. Ручной выбор сервера и качества видео сохраняется\n"
                            + "В списке видно, через какой сервер открыт стрим. Кнопка «Обновить все» проверяет серверы и показывает страну, качество, время ответа или причину сбоя\n"
                            + "При выключенном прокси список открывается без сетевых запросов, а ручная проверка проходит без авторизации Twitch\n"
                            + "Исправлено воспроизведение через прокси с относительными ссылками в плейлисте",
                    "Stream proxy settings under Network and access now include Auto. It compares available resolutions, frame rates and server response times for the current channel\n"
                            + "ReYohoho now offers 17 servers. If your server stops responding or a transfer stalls, ReTwitch tries a backup and keeps your manual server and video quality choices\n"
                            + "The server list shows which server supplied the current playlist. Refresh all checks each server and shows its country, video quality, response time or the reason it failed\n"
                            + "With the proxy off, opening the list sends no network requests and manual checks run without Twitch account credentials\n"
                            + "Fixed playback through proxies that use relative links in playlists"},
            {"0.5.59-beta",
                    "Если после выхода из режима «Картинка в картинке» доступны только 160p и 360p, плеер сам обновит список качеств, чтобы вернуть HD\n"
                            + "Качество, выбранное вручную в плеере, включая «Автоматически», действует до закрытия плеера. При следующем открытии снова применяется настройка мода\n"
                            + "Исправлены случаи, когда в чате пропадали сторонние смайлы при смене канала или сбое прокси\n"
                            + "Модификаторы вроде w! теперь работают и на основном смайле, и на наложенных поверх него смайлах",
                    "If only 160p and 360p remain after leaving Picture-in-Picture, the player refreshes the quality list to restore HD\n"
                            + "A manual quality choice, including Auto, now lasts until you close the player. The next time you open it, the mod uses your default again\n"
                            + "Fixed cases where third-party emotes disappeared from chat after switching channels or when an emote proxy failed\n"
                            + "Modifiers like w! now work on both the base emote and each overlay"},
            {"0.5.58-beta",
                    "На RN-странице канала работают настройки скрытия кнопок «Отслеживать» и «Подписаться»\n"
                            + "Исправлено падение при нажатии верхней стрелки «Назад» на RN-странице канала\n"
                            + "С включённым стартом растущего VOD с начала ползунок и переход ко времени позволяют вернуться к 0:00\n"
                            + "Исправлена горизонтальная прокрутка полок на RN-странице канала\n"
                            + "На RN-странице канала можно отдельно скрыть верхние кнопки «Назад» и меню",
                    "Follow and Subscribe hiding settings now work on RN channel pages\n"
                            + "Fixed a crash when tapping the top Back arrow on an RN channel page\n"
                            + "With Growing VODs from the start enabled, the slider and Skip to time can seek back to 0:00\n"
                            + "Fixed horizontal shelf scrolling on RN channel pages\n"
                            + "The top Back and menu buttons can be hidden separately on RN channel pages"},
            {"0.5.57-beta",
                    "Фильтр досмотренных видео учитывает небольшой остаток у конца, который Twitch мог не сохранить\n"
                            + "Непросмотренные записи идущих трансляций можно начинать с начала, не меняя продолжение просмотренных\n"
                            + "В прогнозах можно включить кнопку «Ва-банк» с обязательным подтверждением исхода и суммы",
                    "The finished-video filter allows for a small gap at the end that Twitch may not have saved\n"
                            + "Unwatched recordings of ongoing streams can start from the beginning without changing resume positions\n"
                            + "Predictions can show an All in button with mandatory confirmation of the outcome and amount"},
            {"0.5.56-beta",
                    "Переход ко времени в видео учитывает цифры, введённые с клавиатуры, без дополнительного нажатия на поле",
                    "Skip to time now uses values typed with the keyboard without an extra tap on the input field"},
            {"0.5.55-beta",
                    "Убрана лишняя строка поиска на экране обновлений, открытом из диалога или уведомления\n"
                            + "Ширину мини-плеера можно ввести точно в процентах. В окне есть сброс, отмена и сохранение",
                    "Removed the extra search field from the update screen opened from a dialog or notification\n"
                            + "Mini player width can be entered as an exact percentage, with Reset, Cancel and Save"},
            {"0.5.54-beta",
                    "Ползунок размера мини-плеера сохраняет тот процент, который показывает, в том числе размер, выбранный щипком",
                    "The mini player size slider saves the percentage it shows, including sizes chosen with a pinch"},
            {"0.5.53-beta",
                    "В настройках жестов плеера можно сохранить размер мини-плеера, выбранный щипком или ползунком. Размер переносится с резервной копией\n"
                            + "В плеере появилась опция не ставить видео на паузу, когда другое приложение включает звук. Android по-прежнему может приглушить или отключить звук\n"
                            + "Тема Material You дополнена для экранов подписки, переключателей модерации и отдельных элементов клипов и запуска трансляции\n"
                            + "Исправлено зависание между вкладками главной после картинки в картинке",
                    "Player gesture settings can save the mini player size chosen with a pinch or slider. The size is included in settings backups\n"
                            + "A player option keeps the video playing when another app starts audio. Android can still lower or mute the audio\n"
                            + "Material You now covers more subscription controls, moderation switches, and clip and stream setup elements\n"
                            + "Fixed the home screen getting stuck between tabs after picture-in-picture"},
            {"0.5.52-beta",
                    "Если фоновая загрузка выключена, ReTwitch снова предлагает новую версию при запуске даже без разрешения на уведомления. Нажатие на уведомление о готовом APK открывает системное подтверждение установки\n"
                            + "Новые резервные копии сохраняют выбранный значок приложения и язык интерфейса Twitch\n"
                            + "На Android 11 и новее доступен полностью чёрный фон в тёмной теме, в том числе с акцентами Material You\n"
                            + "Настройки мода можно открывать удержанием «Главной», даже когда вкладка профиля видна\n"
                            + "«Все» на полке ярких моментов канала открывает яркие моменты. В «Отслеживаемом» средние и крупные превью показывают серии просмотров\n"
                            + "В чате можно убрать интервалы между сообщениями, настроить размер GIF Twitch и вставлять текст сообщения в поле ввода свайпом вправо\n"
                            + "Подсветка первого сообщения учитывает и ваше первое подтверждённое сообщение на канале\n"
                            + "Опросы и прогнозы можно скрывать отдельно. Скрытие Shared Chat действует на панель совместного эфира, а скрытие Shoutout - и на рекомендацию в чате\n"
                            + "При скрытой строке режимов чата можно включить значок в поле ввода и посмотреть действующие ограничения\n"
                            + "Кнопка HD в плеере клипов позволяет менять качество. Выбор сохраняется для следующих клипов\n"
                            + "В настройках чата можно открыть Drops текущего канала и посмотреть свой прогресс\n"
                            + "При скрытых стрелках мини-плеер разворачивается нажатием рядом с паузой. Видео заново подгоняется по размеру окна при развороте и переходе в картинку в картинке\n"
                            + "Когда другое приложение забирает звук и ставит видео на паузу, кнопка в системном окне PiP переключается на воспроизведение\n"
                            + "При ошибке проверки отслеживания диагностический лог показывает, какое состояние получили кнопка и чат\n"
                            + "Включённый лог производительности записывает источник паузы и громкость для диагностики самопроизвольных остановок",
                    "ReTwitch offers updates at startup when background downloads are off, even if Android notifications are disabled. Tap a downloaded update notification to open the system installer\n"
                            + "New settings backups include the selected app icon and Twitch interface language\n"
                            + "Android 11 and later can use a pitch black background in dark mode, including with Material You accents\n"
                            + "Long-press Home to open mod settings even when the Profile tab is visible\n"
                            + "View All on a channel’s Highlights shelf opens highlights. Medium and large Following previews show watch streaks\n"
                            + "Chat can remove gaps between messages, resize Twitch GIFs and paste a message into the input with a right swipe\n"
                            + "First-message highlighting also marks your own first confirmed message in a channel\n"
                            + "Polls and predictions can be hidden separately. Hiding Shared Chat covers the collaboration bar, and hiding shoutouts covers the recommendation in chat\n"
                            + "When the chat mode bar is hidden, an optional icon in the input shows the active chat restrictions\n"
                            + "An optional HD button lets you change playback quality in a clip and remembers it for subsequent clips\n"
                            + "Open channel Drops in chat settings to see rewards and your progress\n"
                            + "Tap beside pause to expand the mini player when its arrows are hidden. Video refits its window after expansion and when entering picture-in-picture\n"
                            + "The system PiP window shows Play when another app takes audio focus and pauses the video\n"
                            + "Follow lookup diagnostics show which status reached the channel button and chat after a request error\n"
                            + "The optional UI performance log records pause calls and media volume to help diagnose unexpected playback pauses"},
            {"0.5.51-beta",
                    "В настройках «Скрыть на главной» можно скрыть меню карточек во вкладке «Просмотр» > «Активные каналы»\n"
                            + "После свайпа яркость снова следует за системой, если передвинуть системный ползунок, отключить жест или выйти из плеера\n"
                            + "В портретном плеере двумя пальцами можно приблизить трансляцию до 4× и вернуть исходный масштаб\n"
                            + "При закрытии плеера клипов мод останавливает воспроизведение уходящего клипа",
                    "Hide on Home can hide the card menus under Browse > Live Channels\n"
                            + "After a brightness swipe, moving the system brightness slider, disabling the gesture or leaving the player restores system brightness\n"
                            + "Pinch the video in the portrait player to zoom up to 4× or return to its original size\n"
                            + "Closing the clip viewer pauses the outgoing clip"},
            {"0.5.50-beta",
                    "При включённом логе блокировки рекламы записываются разрешения видео из плейлиста и доступные и недоступные разрешения в плеере\n"
                            + "При открытии ссылки из чата видео продолжает играть в режиме «Картинка в картинке» поверх браузера\n"
                            + "Внутри категории можно отдельно скрыть сердце, сортировку и меню карточек\n"
                            + "В плеере записей длинную полоску дополнительных кнопок можно прокрутить. Кнопка поворота остаётся на экране\n"
                            + "Настройки и граница бокового чата показывают одинаковую ширину в пикселях. В окне границы можно нажать на «Фон чата» и ввести точный процент\n"
                            + "После выключения скрытия качества его список возвращается в шторку плеера\n"
                            + "В теме Material You можно выбрать цвета обоев, готовую палитру или свой цвет. Палитра применяется и в редакторе клипов и настройках модерации\n"
                            + "В фильтрах чата можно скрыть боковую полоску у наград и серий просмотров, сохранив сообщения\n"
                            + "Фильтр «Подписки и подарки» теперь скрывает и сообщения со счётчиком цели подписок канала",
                    "The ad blocking log now lists video resolutions in the master playlist and which resolutions the player reports as available or unavailable\n"
                            + "Opening a chat link keeps the video playing in picture-in-picture over the browser\n"
                            + "Inside a category, you can separately hide the heart, the sort button and card menus\n"
                            + "Scroll extra VOD player buttons when space is tight. The rotate button stays on screen\n"
                            + "Settings and the side chat divider show the same width in pixels. Tap Chat background in the divider dialog to enter an exact percentage\n"
                            + "Turning off Hide quality restores the list in the player options sheet\n"
                            + "Material You now offers wallpaper colours, presets and a custom colour. The palette also applies to the clip editor and moderation settings\n"
                            + "Chat filters can hide the stripe beside rewards and watch streaks while keeping the messages\n"
                            + "Subs and gifts now also hides notices that show progress towards the channel's subscription goal"},
            {"0.5.49-beta",
                    "В разделе «Скрыть элементы» можно отдельно скрыть сортировку активных каналов на главной, категорий и трансляций в «Просмотре». Выбранный порядок сохраняется\n"
                            + "При переходе из поиска мигает только найденная настройка\n"
                            + "В настройках бокового чата «Сбросить» появляется, только если значения отличаются от исходных\n"
                            + "Таймер сна сразу появляется вместе с кнопками плеера и доступен даже при скрытой шестерёнке\n"
                            + "Видео подстраивается под ширину бокового чата после «Копировать и отправить» и при вводе с физической клавиатуры",
                    "Hide elements lets you hide the Live Now, Browse Categories and Browse Live Channels sort buttons separately. Each list keeps its sort order\n"
                            + "Jumping from search highlights only the matching setting\n"
                            + "Side chat settings show Reset only when a value differs from its default\n"
                            + "The sleep timer appears with the player controls and stays available when the settings gear is hidden\n"
                            + "The video fits beside chat after Copy and send and when typing with a physical keyboard"},
            {"0.5.48-beta",
                    "Ширину бокового чата в пикселях можно ввести в настройках полного экрана или по нажатию на границу чата. В окне доступны «Сохранить», «Отмена» и «Сбросить»\n"
                            + "Сортировка неактивных каналов сохраняется при скрытой кнопке. Добавлены сортировка от Я до А и по наименьшему времени просмотра\n"
                            + "В разделе «Скрыть элементы» можно скрыть кнопку редактирования своего профиля\n"
                            + "Для всех пяти аудиофильтров можно ввести точное значение нажатием на название или изменить его ползунком\n"
                            + "Поиск учитывает включённые настройки. Удерживайте результат, в том числе сам ползунок, чтобы перейти к нему\n"
                            + "Ручки ползунков видны целиком у обоих краёв в настройках и в поиске",
                    "Enter the side chat width in pixels in fullscreen settings or by tapping the divider. The dialog has Save, Cancel and Reset buttons\n"
                            + "Offline channels keep their sort order when the button is hidden. You can now sort from Z to A or by least watched on this device\n"
                            + "Hide elements can hide the Edit Profile button on your profile\n"
                            + "Tap any of the five audio filter labels to enter an exact level, or drag its slider\n"
                            + "Settings search shows available options. Long-press a result, including a slider, to open it on its settings page\n"
                            + "Slider thumbs stay fully visible at both ends in settings and search"},
            {"0.5.47-beta",
                    "В разделе «Скрыть элементы» кнопки, вкладки и баннеры сгруппированы по экранам. В поиске настроек можно набрать, например, «скрыть Cast»\n"
                            + "Мастер быстрой настройки сразу показывает флажки. При повторном запуске он учитывает ваш выбор. Размер превью в «Отслеживаемом» теперь меняется только в разделе «Главная»\n"
                            + "Обновления скачиваются в фоне. В разделе «О моде» > «Обновления мода» можно следить за загрузкой, отменить её или установить готовое обновление\n"
                            + "Можно включить автозагрузку обновлений по сети без тарификации и получить уведомление, когда APK готов к установке\n"
                            + "В «Отслеживаемом» кнопки сортировки активных и неактивных каналов теперь выровнены",
                    "Hide elements groups buttons, tabs and banners by screen. Settings search now accepts queries like 'hide Cast'\n"
                            + "Quick setup shows the checkboxes on each step and remembers your choices the next time you open it. You can change the Following preview size in Home settings\n"
                            + "Updates download in the background. Open About the mod > Mod updates to see progress, cancel a download or install the update when you are ready\n"
                            + "You can turn on automatic downloads on unmetered networks and get a notification when the APK is ready to install\n"
                            + "The Live Now and offline channel sort buttons now line up in Following"},
            {"0.5.46-beta",
                    "В «Отслеживаемом» теперь виден значок сортировки неактивных каналов\n"
                            + "При повторе записи в окне «картинка в картинке» панель канала больше не закрывает видео\n"
                            + "В имени файла экспорта настроек теперь указаны дата и время с точностью до секунды",
                    "The sort icon is now visible beside Your Offline Channels in Following\n"
                            + "Replaying a past broadcast in picture-in-picture keeps the channel panel off the video\n"
                            + "Settings export filenames now include the date and time down to the second"},
            {"0.5.45-beta",
                    "В окне обновления можно выбрать, откуда скачивать APK сначала: с Яндекса или GitHub. Выбор сохраняется, при сбое используется второй сервер\n"
                            + "В окне «картинка в картинке» для завершившейся записи можно включить кнопку повтора\n"
                            + "Неактивные каналы в «Отслеживаемом» можно сортировать по алфавиту или по времени просмотра на этом устройстве\n"
                            + "Цвета обоев применяются также к фону чата, ссылкам, флажкам и другим элементам экрана\n"
                            + "Если Twitch не заполнил карточку зрителя, в ней показываются публичный профиль и значки зрителя в этом канале. Остальные полученные значки можно открыть отдельно",
                    "Choose Yandex or GitHub as the first APK mirror in the update dialog. ReTwitch remembers the choice and tries the other mirror if the download fails\n"
                            + "You can enable a replay button for finished past broadcasts in picture-in-picture\n"
                            + "Sort your offline channels in Following alphabetically or by time watched on this device\n"
                            + "Wallpaper colours now cover the chat background, links, checkboxes and more controls\n"
                            + "If Twitch leaves a viewer card empty, it shows the viewer's public profile and badges for that channel. Open the badge collection to see their other earned badges"},
            {"0.5.44-beta",
                    "Исправлено обрезание главной ленты после выхода из увеличенного окна «картинка в картинке»\n"
                            + "При изменении порядка кнопок нижнего меню «Сбросить» появляется только тогда, когда текущий порядок отличается от стандартного\n"
                            + "На вкладке «Клипы» можно по отдельности скрыть аватар канала, реакции, комментарии, кнопку «Поделиться», звук, смену формата, меню и кнопку отслеживания",
                    "Fixed the home feed staying cropped after expanding a resized picture-in-picture window\n"
                            + "When reordering the bottom bar, Reset is shown only while the current order differs from the default\n"
                            + "On the Clips tab, you can hide the channel avatar, reactions, comments, share, mute, aspect ratio, menu and follow controls individually"},
            {"0.5.43-beta",
                    "Порядок кнопок нижнего меню можно изменить перетаскиванием. Долгое нажатие в поиске настроек открывает нужный пункт, а на версии в разделе о моде копирует её номер\n"
                            + "На вкладке «В эфире» можно скрыть звук, меню и кнопку отслеживания по отдельности. В разделе «Просмотр» можно отключить сохранение недавних поисков\n"
                            + "Плеер готовит кнопки глав и скачивания до появления панели управления. При возврате из системного PiP лента повторно проверяет размер\n"
                            + "Цвета обоев теперь применяются к ленте Twitch и элементам нативных экранов. В истории поиска настроек обновлены разделители и кнопка очистки\n"
                            + "В разделе «Сеть и доступ» появился приватный просмотр: позиция видео не сохраняется, клипы и потоки через прокси ReYohoho также воспроизводятся с гостевым доступом. Чат остаётся доступен\n"
                            + "При скачивании клипа в выбранную папку ссылка обновляется при запуске задания. Новая папка сразу видна в настройках",
                    "Drag to reorder the bottom bar. Long-press a settings search result to open its destination, or long-press the version in About to copy it\n"
                            + "Hide the mute, menu and follow buttons separately on the Live tab. You can also turn off recent searches in Browse\n"
                            + "The player prepares the chapter and download buttons before its controls appear. The feed rechecks its size after leaving system PiP\n"
                            + "Wallpaper colours now apply to the Twitch feed and native controls. Recent settings searches have inset dividers and a centred clear button\n"
                            + "Private viewing under Network and access stops video progress updates and uses guest playback for clips and streams through ReYohoho proxies as well. Chat stays signed in\n"
                            + "Clip downloads to a custom folder refresh the media link when the job runs. New folder selections appear immediately in settings"},
            {"0.5.42-beta",
                    "Исправлено падение при открытии списка стартовых вкладок в настройках главной\n"
                            + "Если в импортированных настройках данмаку окажется неверное значение, для него используется значение по умолчанию. Экран настроек открывается без падения\n"
                            + "Пункты из 0.5.41 по-прежнему отмечены как NEW",
                    "Fixed a crash when opening the launch tab selector in Home settings\n"
                            + "Invalid danmaku settings in imported backups now use their defaults, so the settings preview opens without crashing\n"
                            + "Settings introduced in 0.5.41 still carry the NEW badge"},
            {"0.5.41-beta",
                    "В «Продолжить просмотр» остаётся до пяти недосмотренных видео. Когда избранный канал выходит в эфир, раздел «В эфире» больше не дублируется\n"
                            + "Выберите стартовую вкладку и порядок кнопок нижнего меню в разделе «Главная». Скрытие вкладок применяется после перезапуска. Кнопка «Создать» выровнена при скрытом профиле\n"
                            + "По желанию повторное нажатие на вкладку «В эфире» прокручивает ленту к первому стриму\n"
                            + "Шаги перемотки вперёд и назад настраиваются отдельно для плеера, уведомления и PiP. Задержку можно скрыть в мини-плеере\n"
                            + "Кнопка глав больше не сдвигает соседние кнопки, когда загружается список глав. Меню с тремя точками под обложками видео можно скрыть\n"
                            + "При просмотре записи в вертикальном положении описание видео можно показывать поверх повтора чата. Сообщения остаются на месте\n"
                            + "Граница бокового чата перетаскивается точнее. Нажмите на неё, чтобы менять ширину по одному пикселю. Нажмите на число у ползунка, чтобы задать размер эмоута, длительность вибрации, прозрачность фона чата или насыщенность фона удалённых сообщений\n"
                            + "Для записей, видео и клипов можно выбрать отдельные папки через системное приложение «Файлы». Доступ к выбранной папке действует на этом устройстве\n"
                            + "Язык Twitch и язык настроек ReTwitch выбираются отдельно. На Android 12 и новее цвета обоев можно применить к настройкам ReTwitch и элементам Twitch, которые используют тему Android\n"
                            + "При возврате из PiP мод повторно измеряет ленту, если она осталась размером с маленькое окно\n"
                            + "В поиске по настройкам можно включить историю запросов. После перехода к настройке долгим нажатием «Назад» возвращает на главный экран настроек. Исходная иконка приложения теперь подписана «Twitch»",
                    "Continue Watching keeps up to five unfinished videos. Live Now no longer appears twice when a favourite channel goes live\n"
                            + "Choose the launch tab and the order of the bottom bar buttons under Home. Tab visibility changes apply on restart. Create stays aligned when Profile is hidden\n"
                            + "Tap the active Live tab again to scroll to the first stream with the new option enabled\n"
                            + "Set separate backward and forward seek steps for the player, notification and PiP. You can hide latency in the mini player\n"
                            + "The Chapters button no longer moves nearby buttons as chapters load. You can hide the three-dot menu below video thumbnails\n"
                            + "In portrait, past broadcasts can show video details over chat replay, keeping the messages in place\n"
                            + "Drag the side chat divider more precisely, or tap it to adjust the width one pixel at a time. Tap a slider value to enter emote size, vibration length, chat background opacity or the strength of the deleted message background\n"
                            + "Pick separate folders for recordings, videos and clips in the system file picker. Folder access is specific to the device\n"
                            + "Set the Twitch interface language separately from the ReTwitch settings language. On Android 12 and later, ReTwitch settings and Twitch controls that use the Android theme can use wallpaper colours\n"
                            + "When returning from PiP, the app checks the feed layout again if it is still the size of the small window\n"
                            + "Settings search can keep a history of your queries. After a long press opens a setting, Back returns to the main settings page. The stock app icon is now labelled Twitch"},
            {"0.5.40-beta",
                    "Раскраски 7TV у ников в чате приходят через сервер RTE, он запоминает их на час для всех зрителей\n"
                            + "Если 7TV не отвечает или тормозит, приложение делает паузу и не спрашивает раскраски заново на каждом сообщении\n"
                            + "Сообщение «ReYohoho прокси недоступен» показывается один раз за запуск, а не при каждом сбое прокси эмоутов",
                    "7TV nick paints in chat come through the RTE server, which keeps them for an hour for every viewer\n"
                            + "When 7TV fails or is slow, the app pauses and no longer asks for paints again on every message\n"
                            + "The \"ReYohoho proxy unavailable\" message shows once per launch, not on every emote proxy failure"},
            {"0.5.39-beta",
                    "Переключатели скрытия вкладок нижнего меню показывают, что нужен перезапуск\n"
                            + "Экран «Далее» в конце видео больше не мелькает и не возвращается после разворота мини-плеера\n"
                            + "Кнопка глав больше не мелькает на видео без глав\n"
                            + "В чате записи эфира больше нет одинакового времени «1:00:00» у всех сообщений\n"
                            + "Мини-плеер, развёрнутый на главной на боку, больше не переворачивается в портрет и обратно\n"
                            + "«Смахнуть мини-плеер» и «Без мини-плеера» работают и в «Вертикальном виде»\n"
                            + "В чате, где вы забанены (с обходом бана), поле ввода выключено и пишет об этом\n"
                            + "В окнах с числом есть «Сбросить», если значение не по умолчанию\n"
                            + "Сдвиг чата записи можно ввести числом, кнопки «Отмена» и «Сохранить»\n"
                            + "Размер текста чата можно ввести точно, в процентах\n"
                            + "Шестерёнку плеера можно скрыть: «Интерфейс» > «Плеер»\n"
                            + "Категория в «Отслеживаемом» открывается только нажатием на её название, правее открывается стрим; "
                            + "её можно скрыть\n"
                            + "Свои папки для записей эфиров, видео и клипов: «Запись и скачивание» > «Папки»\n"
                            + "«Отслеживаемое», «В эфире» и «Клипы» на главной можно переключать только нажатием: "
                            + "«Главная» > «Без свайпа между вкладками»\n"
                            + "«Продолжить просмотр» может пропускать видео, досмотренные до конца: «Главная» > «Досмотренные видео»\n"
                            + "Правила канала могут не всплывать при первом сообщении: "
                            + "«Чат» > «Сообщения» > «Без окна «Правила чата»»\n"
                            + "Перемотка в окне PiP: у записей кнопки назад и вперёд рядом с паузой, шаги - как в уведомлении "
                            + "(«Видео и клипы»)\n"
                            + "Секции шторки «Параметры» плеера можно скрыть по отдельности: «Интерфейс» > «Плеер»\n"
                            + "Испанский и французский переводы: переведены все новые строки (спасибо fergutzni и GoatKou)",
                    "The bottom menu tab switches show that a restart is needed\n"
                            + "The \"Up next\" screen at the end of a video no longer flashes or comes back after expanding the mini player\n"
                            + "The chapters button no longer flashes on videos without chapters\n"
                            + "A past broadcast's chat no longer shows the same 1:00:00 on every message\n"
                            + "A mini player expanded over a landscape home no longer turns portrait and back\n"
                            + "\"Swipe away the mini player\" and \"No mini player\" work in Vertical view too\n"
                            + "In a chat you're banned from (with the ban bypass), the message field is off and says so\n"
                            + "Number dialogs have Reset when the value isn't the default\n"
                            + "A past broadcast's chat offset can be typed in, with Cancel and Save\n"
                            + "The chat text size can be typed in exactly, in percent\n"
                            + "The player's gear can be hidden: Interface > Player\n"
                            + "A category in Following opens only from its name, right of it the stream opens; it can be hidden\n"
                            + "Folders of your own for stream recordings, videos and clips: Recording and downloads > Folders\n"
                            + "Following, Live and Clips on home can change only with a tap: Home > No swipe between tabs\n"
                            + "Continue watching can skip videos watched to the end: Home > Finished videos\n"
                            + "A channel's rules can stay hidden before the first message: Chat > Messages > No \"Chat rules\" sheet\n"
                            + "Seek in the PiP window: back and forward next to pause for videos, the notification's steps "
                            + "(VODs and clips)\n"
                            + "The player's Options sheet sections can be hidden one by one: Interface > Player\n"
                            + "Spanish and French translations: all new strings are translated (thanks to fergutzni and GoatKou)"},
            {"0.5.38-beta",
                    "«Экран гаснет на паузе» в «Исправлениях»: на паузе и в конце видео экран гаснет по тайм-ауту Android, "
                            + "а не горит, пока открыт плеер (спасибо @Azired за PR #50)\n"
                            + "«Экран гаснет при зависании» в настройках плеера: если стрим грузится дольше 30 секунд\n"
                            + "«Без «Сообщение скопировано»» в «Исправлениях»: без уведомления после «Копировать» и «Копировать и отправить»\n"
                            + "Кнопки «Закрыть» и «Развернуть» мини-плеера можно скрыть: «Интерфейс» > «Плеер»\n"
                            + "«Без экрана «Далее»» в разделе «Видео и клипы»: в конце видео сразу кнопка повтора\n"
                            + "Перемотку в уведомлении можно настроить отдельно от плеера\n"
                            + "Кнопка глав видна только у видео, где они есть\n"
                            + "Строка, к которой перешли из поиска настроек, подсвечивается\n"
                            + "При скачивании обновления видно, сколько скачано и сколько осталось ждать\n"
                            + "Со скрытой полкой историй первая прокрутка «Отслеживаемого» больше не возвращается наверх\n"
                            + "Уведомление «ReYohoho прокси недоступен» больше не всплывает, когда приложение закрыто\n"
                            + "Настройки «Закрепы и баннеры» действуют и в «Вертикальном виде»\n"
                            + "Долгое нажатие на крупных и средних превью «Отслеживаемого» открывает меню канала, аватар - страницу канала\n"
                            + "Раздел «Избранное» сворачивается нажатием на заголовок",
                    "\"Screen turns off when paused\" in Fixes: when a video is paused or over, the screen turns off on the Android "
                            + "timeout instead of staying on while the player is open (thanks to @Azired for PR #50)\n"
                            + "\"Screen turns off when stuck\" in the player settings: if a stream has been loading for over 30 seconds\n"
                            + "No \"Message Copied!\" toast after Copy and Copy and send (a switch in Fixes)\n"
                            + "The mini player's Close and Expand buttons can be hidden: Interface > Player\n"
                            + "No \"Up next\" screen at the end of a video, the replay button right away (a switch in Videos and clips)\n"
                            + "The notification's seek steps can be set apart from the player's\n"
                            + "The chapters button shows only on videos that have chapters\n"
                            + "The row a settings search jump lands on is highlighted\n"
                            + "An update download shows how much is done and how long is left\n"
                            + "With the stories shelf hidden, the first scroll in Following no longer jumps back to the top\n"
                            + "The \"ReYohoho proxy unavailable\" toast no longer pops up while the app is closed\n"
                            + "The Pins and banners settings work in Vertical view too\n"
                            + "A long press on large and medium Following previews opens the channel menu, the avatar opens the channel page\n"
                            + "The Favorites section folds with a tap on its header"},
            {"0.5.37-beta",
                    "«Перемотка в уведомлении плеера» в «Исправлениях»: у видео в шторке снова кнопки «назад на 10» и «вперёд на 30»\n"
                            + "Шаг перемотки видео можно задать любым числом секунд\n"
                            + "«Теги трансляций» в разделе «Главная»: скрыть теги под каналами в «Отслеживаемом» и «В эфире»\n"
                            + "«Вкладка «Профиль»» в разделе «Главная»: без неё настройки мода открываются долгим нажатием на «Главную»\n"
                            + "Пустая полка историй скрывается вместе с серыми кружками, пока она грузится\n"
                            + "Долгое нажатие на результат поиска в настройках открывает страницу с этой настройкой\n"
                            + "Избранное: канал без подписки в эфире показывается строкой с превью, не в эфире - строкой как в неактивных, "
                            + "нажатие открывает страницу канала\n"
                            + "В компактном списке «В эфире» число зрителей больше не обрезается\n"
                            + "«Копировать» работает на удалённых сообщениях и не копирует место под превью ссылки\n"
                            + "Превью картинок по ссылкам из чата идут через прокси (переключатель - в настройках превью)\n"
                            + "Срок отстранения в чате пишется в днях, часах и минутах\n"
                            + "После возврата из настроек Twitch стрим снова в качестве по умолчанию, а не в «Авто»",
                    "\"Seek buttons in the player notification\" in Fixes: videos in the notification shade have back 10 and forward 30 again\n"
                            + "The video seek step can be any number of seconds\n"
                            + "\"Stream tags\" in the Home section: hide the tags under channels in Following and Live\n"
                            + "\"Profile tab\" in the Home section: without it, a long press on Home opens the mod's settings\n"
                            + "An empty stories shelf hides together with its grey circles while it loads\n"
                            + "A long press on a settings search result opens the page with that setting\n"
                            + "Favorites: a live channel you don't follow gets a row with a preview, an offline one a row like the inactive "
                            + "channels, and a tap opens the channel page\n"
                            + "The compact Live list no longer cuts off the viewer count\n"
                            + "\"Copy\" works on deleted messages and leaves out the link preview's placeholder\n"
                            + "Image previews of chat links go through the proxy (the switch is in the preview settings)\n"
                            + "Chat timeouts show in days, hours and minutes\n"
                            + "Back from Twitch's settings, the stream returns to the default quality instead of Auto"},
            {"0.5.36-beta",
                    "«Поворот главной» в разделе «Главная»: после стрима главная может остаться в горизонтальном режиме\n"
                            + "Тап по пустому месту стрима (например, пока грузится чат) больше не открывает канал из ленты под ним\n"
                            + "Уведомления мода со значком Twitch\n"
                            + "В логе VAFT видно загрузку каждого куска видео и состояние сети: прикладывайте его к жалобам на зависания",
                    "Home rotation in the Home section: the home screen can stay in landscape after a stream\n"
                            + "A tap on an empty spot of a stream (like the chat while it loads) no longer opens a channel from the feed under it\n"
                            + "Mod notifications use the Twitch icon\n"
                            + "The VAFT log shows every video chunk download and the network state: attach it to freeze reports"},
            {"0.5.35-beta",
                    "Ответ свайпом: смахните сообщение в чате влево, чтобы ответить на него\n"
                            + "Перезапуск при зависании больше не перезагружает каналы, открытые раньше, и не обрывает стрим, который ещё грузится\n"
                            + "Компактный список «В эфире» открывается с начала\n"
                            + "Ряд избранных каналов на главной листается пальцем\n"
                            + "Жесты яркости и громкости не срабатывают, когда открываете шторку уведомлений\n"
                            + "Число зрителей на превью видно в светлой теме",
                    "Swipe to reply: swipe a chat message left to reply to it\n"
                            + "Restart when stuck no longer reloads channels opened earlier or cuts off a stream that is still loading\n"
                            + "The compact Live list opens at the top\n"
                            + "The favorite channels row on Home scrolls\n"
                            + "Brightness and volume gestures no longer fire when you pull down the notification shade\n"
                            + "Viewer counts on previews are readable in the light theme"},
            {"0.5.34-beta",
                    "В окне PiP только видео: уведомления о серии просмотров и другие плашки его больше не закрывают\n"
                            + "Время эфира на превью пишется как «2ч 15м», а не «2:15»\n"
                            + "Когда кнопок плеера много, время эфира и зрители поднимаются над ними, а не прячутся под кнопками\n"
                            + "Проверять обновления можно раз в 30 минут\n"
                            + "В списках выбора в настройках каждый вариант написан один раз",
                    "Only the video in picture-in-picture: watch streak notices and other callouts no longer cover it\n"
                            + "Stream uptime on previews reads \"2h 15m\" instead of \"2:15\"\n"
                            + "With many player buttons, the uptime and viewers move above them instead of hiding under them\n"
                            + "Updates can be checked every 30 minutes\n"
                            + "Pick lists in the settings show each option once"},
            {"0.5.33-beta",
                    "Раздел «О моде и что нового» в настройках получает метку NEW, когда внутри есть новое\n"
                            + "Интерфейс меньше нагружает телефон, пока открыт стрим\n"
                            + "После уведомления об обновлении окно обновления открывается один раз, а не два",
                    "The \"About and what's new\" section in the settings gets the NEW label when something inside is new\n"
                            + "The interface puts less load on the phone while a stream is open\n"
                            + "After an update notification the update dialog opens once instead of twice"},
            {"0.5.32-beta",
                    "Скрытые кнопки и поле ввода больше не появляются на миг при открытии стрима, "
                            + "серая полоса на месте скрытого поля при загрузке тоже скрыта\n"
                            + "Смахнутый за край мини-плеер исчезает сразу, без возврата к краю\n"
                            + "Уведомление об обновлении: можно выбрать, как часто проверять, "
                            + "и проверка начинает работать сразу после включения, без перезапуска",
                    "Hidden buttons and the chat input no longer show up for a moment when a stream opens, "
                            + "and the grey bar in place of the hidden input while loading is hidden too\n"
                            + "A mini player swiped past the edge disappears at once instead of snapping back first\n"
                            + "Update notifications: choose how often to check, "
                            + "and the check works right after you turn it on, without a restart"},
            {"0.5.31-beta",
                    "Мини-плеер можно выключить: тогда свёрнутый плеер закрывается\n"
                            + "Мини-плеер можно закрыть, утащив его за край экрана (включается в «Жестах»)\n"
                            + "Можно скрыть: кнопку «Управление стримами» в профиле, полку «Мои клипы» на странице канала, "
                            + "полосу режима чата над полем ввода («Медленный режим» и подобные)\n"
                            + "«Отслеживать и Подписаться» прячет и колокольчик уведомлений под видео, "
                            + "он больше не мелькает при открытии плеера\n"
                            + "Скрытые кнопки под видео не оставляют на миг пустое место при открытии плеера",
                    "The mini player can be turned off: a minimized player then closes\n"
                            + "The mini player can be closed by dragging it past the screen's edge (turned on in Gestures)\n"
                            + "New to hide: the Stream Manager button on your profile, the Clips I've Made shelf on the channel page, "
                            + "the chat mode bar above the input (Slow Mode and the like)\n"
                            + "Follow and Subscribe also hides the notifications bell under the video, "
                            + "it no longer flashes when the player opens\n"
                            + "Hidden buttons under the video no longer leave an empty gap for a moment when the player opens"},
            {"0.5.30-beta",
                    "Скрытые кнопки и полосы больше не мелькают при открытии плеера (спасибо Beorge-web)\n"
                            + "«Только звук» включает звук, если плеер был без звука: кнопки звука в этом режиме нет\n"
                            + "Можно скрыть: стрелку сворачивания плеера, ⋮ у сообщений в чате записи, поле ввода в портрете, "
                            + "пустой раздел «В эфире» в «Отслеживаемом»\n"
                            + "Уведомление о новой версии, пока приложение закрыто (в «О моде», по умолчанию выключено)\n"
                            + "Превью картинок в узком чате ужимаются по ширине колонки, а не обрезаются, "
                            + "счётчик новых сообщений там - одной строкой\n"
                            + "Скрытие баннеров над чатом теперь работает и на Android 9-12, раньше там оно не срабатывало\n"
                            + "История сообщений в карточке зрителя показывает смайлы, которые догрузились позже\n"
                            + "Испанский перевод обновлён (спасибо FredMan95)",
                    "Hidden buttons and bars no longer flash when the player opens (thanks to Beorge-web)\n"
                            + "Audio Only turns the sound on if the player was muted: the mode has no mute button\n"
                            + "New to hide: the player's minimize arrow, the ⋮ by messages in a video's chat, the input in portrait, "
                            + "the empty \"Live Now\" section in Following\n"
                            + "A notification about a new version while the app is closed (in About, off by default)\n"
                            + "Image previews in a narrow chat shrink to the column instead of being cut off, "
                            + "and the new messages counter there fits one line\n"
                            + "Hiding the banners above the chat now works on Android 9-12 too, it didn't before\n"
                            + "The message history in the viewer card shows emotes that finished loading later\n"
                            + "Spanish translation updated (thanks to FredMan95)"},
            {"0.5.29-beta",
                    "Отчёты о сбоях больше не отправляют обычные обрывы сети",
                    "Crash reports no longer send ordinary network drops"},
            {"0.5.28-beta",
                    "«Чат выключен» для слабых телефонов: чат не рисуется, пока не нажмёте «Показать» или кнопку чата на плеере\n"
                            + "Французский перевод (спасибо GoatKou)\n"
                            + "«Повтор чата»: полосу с заголовком над чатом записи можно скрыть\n"
                            + "«Подсказка о режиме чата» убирает и разовое окно Twitch «Chat Overlay», после которого Twitch сам включал чат поверх видео\n"
                            + "Избранные клипы теперь скрываются и на обычной странице канала, а на новой не остаётся пустого места\n"
                            + "Обновление мода скачивается с GitHub, если хранилище и прокси недоступны\n"
                            + "Плитка GitHub в настройках больше не выглядит отключённой",
                    "\"Chat off\" for slow phones: the chat isn't drawn until you tap \"Show\" or the chat button on the player\n"
                            + "French translation (thanks to GoatKou)\n"
                            + "\"Chat Replay\": the title bar above a VOD's chat can be hidden\n"
                            + "\"Chat mode popup\" also removes Twitch's one-time Chat Overlay window, after which Twitch turned the chat over the video on by itself\n"
                            + "Featured clips are now hidden on the classic channel page too, and the new one keeps no empty space\n"
                            + "The mod's update downloads from GitHub when the storage and the proxy are down\n"
                            + "The GitHub tile in settings no longer looks disabled"},
            {"0.5.27-beta",
                    "«Идеи и баги» переехали на GitHub: строка в настройках открывает Issues, а форма бага подсказывает, какой лог приложить\n"
                            + "Сбор на Boosty теперь сверху настроек мода\n"
                            + "Иконка приложения: новый вариант - чёрная (тёмная до 0.5.20)\n"
                            + "Прокрутка чата записи в полном экране больше не сворачивает плеер, когда чат лежит поверх видео",
                    "Ideas and bugs moved to GitHub: the row in settings opens Issues, and the bug form tells which log to attach\n"
                            + "The Boosty fundraiser is now on top of the mod's settings\n"
                            + "App icon: a new option, black (the dark one before 0.5.20)\n"
                            + "Scrolling a VOD's chat in full screen no longer minimizes the player when the chat lies over the video"},
            {"0.5.26-beta",
                    "Нажатие на полоску «В эфире с:» под плеером совместной трансляции больше не открывает стрим из ленты, который лежит под ней\n"
                            + "Свайп в полный экран больше не срабатывает на мини-плеере, в том числе растянутом почти на всю ширину; яркость и громкость на мини-плеере тоже не меняются",
                    "A tap on the \"Live with:\" strip under a shared stream's player no longer opens the stream from the feed that lies under it\n"
                            + "The swipe to full screen no longer fires on the mini-player, including one stretched to almost full width; brightness and volume don't change there either"},
            {"0.5.25-beta", "", ""},
            {"0.5.24-beta",
                    "В меню ⋮ на нативной странице канала тоже можно добавить канал в избранное (раньше - только на странице React Native)\n"
                            + "«Идеи и баги» запоминают сортировку «Топ» или «Новые»\n"
                            + "Заряд батареи в полном экране: процент на плеере вместе с кнопками (Плеер > Кнопки на плеере > Показания)",
                    "The ⋮ menu on the native channel page can add the channel to favorites too (before, only the React Native page)\n"
                            + "Ideas and Bugs remember the Top or New sort\n"
                            + "Battery in full screen: the percentage on the player, shown with the controls (Player > Player buttons > Readouts)"},
            {"0.5.23-beta",
                    "«Сколько идёт эфир» теперь видно на превью: раньше настройка ничего не делала\n"
                            + "Полки на главной вкладке канала можно скрыть: записи эфиров, избранные клипы, эфиры по категориям, рекомендуемые стримеры (Интерфейс > Страница канала)\n"
                            + "Вид страницы канала можно выбрать: нативная или React Native (Интерфейс > Страница канала)\n"
                            + "Свайп вниз по видео в полном экране, в том числе в зонах яркости и громкости, больше не начинает сворачивать плеер: на планшете он прыгал\n"
                            + "В экспорт настроек попадают эксперименты Twitch, включённые на телефоне: так проще понять, чем он отличается от других\n"
                            + "Ветка ответов открывает ветку самого Twitch со всеми ответами, как долгое нажатие > «Ответить». В горизонтальном режиме - нажатием на плашку ответа в сообщении: раньше там открывался профиль\n"
                            + "Поле ввода на вкладке «Чат» страницы канала стоит прямо над клавиатурой: нижняя панель больше не влезает между ними\n"
                            + "Размер текста чата меняется шагом 5 %, и в настройках, и щипком\n"
                            + "В «Идеях и багах» вкладки «Идеи» и «Баги» переключаются свайпом\n"
                            + "В меню ⋮ на странице канала (React Native) можно добавить канал в избранное\n"
                            + "Обновление скачивается через прокси RTE, если хранилище Яндекса напрямую не отвечает\n"
                            + "Кнопки поворота экрана и звука в плеере можно скрыть (Интерфейс > Плеер)\n"
                            + "С чатом поверх видео кнопки плеера у края чата снова нажимаются: их перехватывала ручка делителя",
                    "Stream uptime now shows on the previews: the setting did nothing before\n"
                            + "Shelves on a channel's Home tab can be hidden: stream recaps, featured clips, streams by category, suggested streamers (Interface > Channel page)\n"
                            + "The channel page type can be picked: native or React Native (Interface > Channel page)\n"
                            + "A swipe down on the video in full screen, the brightness and volume zones included, no longer starts minimizing the player: on a tablet it jumped\n"
                            + "The settings export carries the Twitch experiments on the phone: it's easier to see how it differs from others\n"
                            + "Reply threads open Twitch's own thread with every reply, like a long press > Reply. In landscape a tap on the reply pill in the message opens it: it opened the profile before\n"
                            + "The input on a channel page's Chat tab sits right above the keyboard: the bottom bar no longer gets between them\n"
                            + "Chat text size goes in 5% steps, in the settings and with a pinch\n"
                            + "In Ideas and Bugs a swipe switches between the Ideas and Bugs tabs\n"
                            + "The ⋮ menu on a channel page (React Native) can add the channel to favorites\n"
                            + "The update downloads through the RTE proxy when Yandex's storage doesn't answer directly\n"
                            + "The player's rotate and sound buttons can be hidden (Interface > Player)\n"
                            + "With the chat over the video, player buttons at the chat's edge work again: the divider handle took their taps"},
            {"0.5.22-beta",
                    "Больше истории чата теперь работает: Robotty спрашивается через прокси эмоутов RTE, а история не пропадает при переключении канала\n"
                            + "Прокрутка чата в горизонтальном режиме больше не сворачивает плеер\n"
                            + "Чат больше не замирает после обрыва сети или VPN: если 40 секунд от чата ничего нет и он не отвечает, мод переподключает его сам",
                    "More chat history works now: Robotty is asked through the RTE emote proxy, and the history no longer vanishes on a channel switch\n"
                            + "Scrolling the chat in landscape no longer minimizes the player\n"
                            + "The chat no longer freezes after the network or VPN drops: when nothing comes from it for 40 seconds and it doesn't answer, the mod reconnects it"},
            {"0.5.21-beta",
                    "Сколько идёт эфир: в углу превью стримов время с начала трансляции (Главная > Превью стримов)\n"
                            + "Ветка ответов: нажатие на «В ответ ...» над сообщением показывает первое сообщение и все ответы на него (Чат > Сообщения > Ветка ответов)\n"
                            + "Больше истории чата: чат начинается с последних 200 сообщений из сервиса Robotty, а в карточке зрителя - его сообщения из последних 800 сообщений канала (Чат > Сообщения)\n"
                            + "Долгое нажатие на кнопку компрессора открывает панель звука: компрессор, усиление, басы, верх, голос и лимитер меняются прямо во время стрима\n"
                            + "Перезапуск при зависании: можно выбрать, сколько ждать загрузку, от 3 до 30 секунд (Плеер > Воспроизведение)\n"
                            + "«Смайлик только при наборе» работает и в портретном чате, а не только в боковом\n"
                            + "В «Идеях и багах» у каждой записи виден её номер, например #45\n"
                            + "Испанский перевод дополнен: переведены все строки, добавленные с 0.5.15",
                    "Stream uptime: the preview's corner shows the time since the stream started (Home > Stream previews)\n"
                            + "Reply threads: a tap on \"Replying to ...\" above a message shows the first message and every reply to it (Chat > Messages > Reply threads)\n"
                            + "More chat history: the chat starts with the last 200 messages from the Robotty service, and a viewer card has their messages from the channel's last 800 (Chat > Messages)\n"
                            + "A long press on the compressor button opens the audio panel: compressor, boost, bass, treble, voice and limiter change while the stream plays\n"
                            + "Restart when stuck: how long to wait for loading can be picked, from 3 to 30 seconds (Player > Playback)\n"
                            + "Emote button only while typing works in the portrait chat too, not only in the side chat\n"
                            + "Ideas and bugs show every entry's number, for example #45\n"
                            + "The Spanish translation is complete again: every string added since 0.5.15 is translated"},
            {"0.5.20-beta",
                    "Быстрая настройка: при первом запуске мод спрашивает о главном (чистый интерфейс, смайлы, реклама, чат, плеер, прокси трансляций для исходного качества, главная, скачивание) и показывает, как это выглядит. Пройти её ещё раз можно в настройках мода\n"
                            + "Тёмная иконка приложения теперь с фиолетовым контуром, как в бренд-ките Twitch для тёмного фона: чёрный контур на тёмном фоне не было видно\n"
                            + "Личные эмоуты 7TV: эмоуты из личного набора зрителя видны в его сообщениях\n"
                            + "Эмоуты 7TV, которые канал сделал наложением на своём наборе, рисуются поверх предыдущего эмоута\n"
                            + "Награда FFZ «гигантский эмоут» увеличивает и обычные эмоуты Twitch, а не только 7TV, BTTV и FFZ\n"
                            + "Кнопки «Отслеживать», «Подписаться» и «Сделать подарок» на странице канала можно скрыть по отдельности (Интерфейс > Страница канала)\n"
                            + "Планшет: у колонки отслеживаемых слева может быть своя сортировка, отдельно от списка справа (Главная > Своя сортировка у левой колонки)\n"
                            + "Фильтры звука (усиление, эквалайзер) снова включаются сразу при входе в стрим, а не после нажатия на компрессор или через несколько минут\n"
                            + "Компактный список «В эфире» больше не прыгает сам по себе при прокрутке, особенно со стримом в мини-плеере\n"
                            + "У «Писать из архива канала» появилось пояснение: в архиве звук как в записи канала на Twitch, без того, что стример пускает только в эфир\n"
                            + "Фрагмент видео: при скачивании VOD можно взять только кусок между двумя метками времени, поля сразу заполнены вокруг текущего места. Фрагмент сохраняется в «Записи», вместе с чатом за этот отрезок\n"
                            + "⏮ ⏭ в полноэкранном режиме открывают следующий стрим тоже в полноэкранном\n"
                            + "Размер текста чата можно менять щипком прямо в чате (Чат > Внешний вид > Размер щипком), и появился шаг 70 %\n"
                            + "Свайп в полный экран больше не поворачивает экран, когда тянешь мини-плеер\n"
                            + "Чат короткого скачанного видео больше не теряется: загрузка заканчивалась раньше, чем начиналась запись чата\n"
                            + "Избранные каналы (Главная > Отслеживаемое): долгое нажатие на канал в «Отслеживаемом» > «Добавить в избранное». Избранные стоят своим разделом над «Каналами в эфире»: кто в эфире - строками, кто нет - кружками аватаров",
                    "Quick setup: on first launch the mod asks about the main things (a clean interface, emotes, ads, chat, player, a stream proxy for the source quality, home, downloads) and shows what they look like. It can be run again from the mod's settings\n"
                            + "The dark app icon now has a purple outline, as in Twitch's brand kit for dark backgrounds: the black outline was invisible on the dark tile\n"
                            + "7TV personal emotes: emotes from a viewer's personal set show in their messages\n"
                            + "7TV emotes a channel made zero-width in its set are drawn over the previous emote\n"
                            + "The FFZ \"giant emote\" reward also enlarges Twitch's own emotes, not only 7TV, BTTV and FFZ ones\n"
                            + "The Follow, Subscribe and Gift A Sub buttons on a channel page can be hidden one by one (Interface > Channel page)\n"
                            + "Tablet: the followed channels column on the left can keep its own sort, apart from the list on the right (Home > Own sort for the left column)\n"
                            + "Audio filters (boost, equalizer) apply again as soon as a stream opens, not after a tap on the compressor or a few minutes later\n"
                            + "The compact Live list no longer jumps on its own while scrolling, especially with a stream in the mini player\n"
                            + "Record from the channel's archive got a note: the archive has the sound of the channel's Twitch VOD, without what the streamer plays only live\n"
                            + "Video fragment: a VOD download can take only the part between two times, the fields start around where you are. The fragment goes to Recordings, with the chat of that stretch\n"
                            + "⏮ ⏭ in fullscreen open the next stream in fullscreen too\n"
                            + "Chat text size changes with a pinch right in the chat (Chat > Look > Pinch to resize), and there is a 70 % step\n"
                            + "The swipe to fullscreen no longer rotates the screen while you drag the mini player\n"
                            + "A short downloaded video no longer loses its chat: the download used to finish before the chat started saving\n"
                            + "Favorite channels (Home > Following): long-press a channel in Following > Add to favorites. Favorites get a section of their own above Live channels: the live ones as rows, the rest as avatar circles"},
            {"0.5.19-beta",
                    "Обновление внутри приложения больше не обрывается на плохой сети: при разрыве скачивание продолжается с того же места, а не падает с «Обновление не удалось». Отчёт о сбое обновления уходит разработчику",
                    "The in-app update no longer breaks on a poor connection: a dropped download goes on from where it stopped instead of failing with \"The update failed\". A failed update sends a crash report to the developer"},
            {"0.5.18-beta",
                    "Предыдущий и следующий стрим (Плеер > Кнопки на плеере): кнопки ⏮ ⏭ у паузы, как на YouTube. Листают недавно открытые каналы или отслеживаемые в эфире\n"
                            + "Шапку главной можно убрать (Главная > Шапка главной: скрыть): истории и строку вкладок «Отслеживаемое · В эфире · Клипы». Без вкладок ленты листаются свайпом вбок\n"
                            + "Нажатия по открытому прогнозу в панели наград под полем чата больше не проходят сквозь неё и не включают стрим с главной\n"
                            + "Курсор в поле чата больше не начинает снова мигать после закрытия клавиатуры в полном экране (Исправления > Без мигающего курсора)",
                    "Previous and next stream (Player > Player buttons): ⏮ ⏭ beside the pause, as on YouTube. They go through recently opened channels or the followed ones live\n"
                            + "The home header can go (Home > Home header: hide): stories and the Following · Live · Clips tab row. Without the tabs, feeds switch with a sideways swipe\n"
                            + "Taps on an opened prediction in the rewards panel under the chat input no longer go through it and start a stream from the home feed\n"
                            + "The chat input's cursor no longer starts blinking again after the keyboard closes in fullscreen (Fixes > No blinking cursor)"},
            {"0.5.17-beta",
                    "Чат поверх видео (Плеер > Полный экран > Боковой чат): в режиме «Чат рядом» видео на всю ширину, а чат лежит на нём колонкой с настраиваемой прозрачностью фона. Нажатие на полоску между видео и чатом открывает переключатель и прозрачность прямо в плеере. Оверлей чата Twitch берёт ту же прозрачность",
                    "Chat over the video (Player > Fullscreen > Side chat): in the Chat next to video mode the video takes the full width and the chat lies on it as a column with an adjustable background opacity. A tap on the strip between the video and the chat opens the switch and the opacity right in the player. Twitch's chat overlay takes the same opacity"},
            {"0.5.16-beta",
                    "Чат записи больше не повторяет каждое сообщение по несколько раз: при записи архива канала чат сохранялся заново каждые 30 секунд. Уже записанные чаты остаются с повторами\n"
                            + "Нажатие на заголовок наград канала под полем чата больше не проходит сквозь панель и не включает стрим с главной\n"
                            + "Плеер записей: картинка в картинке при выходе на рабочий стол, пока запись играет (с кнопкой паузы); без неё запись встаёт на паузу, а не играет звуком в фоне. Жесты яркости, громкости и свайп в полный экран, шаг перемотки из настроек плеера; чат в горизонтальном виде шириной как в плеере Twitch, полоску между видео и чатом можно тянуть\n"
                            + "Эмоуты Twitch в чате VOD после русского текста или эмодзи снова картинки, а не слова (ошибка самого Twitch; Исправления > Эмоуты Twitch в чате VOD)\n"
                            + "Кнопки 7TV, BTTV, FFZ в панели эмоутов больше не оставляют пустой экран под последним разделом",
                    "A recording's chat no longer repeats every message several times: with a channel archive recording the chat was saved again every 30 seconds. Chats recorded before keep the repeats\n"
                            + "A tap on the channel rewards header under the chat input no longer goes through the panel and starts a stream from the home feed\n"
                            + "Recording player: picture-in-picture when you go to the home screen while a recording plays (with a pause button); otherwise the recording pauses instead of playing sound in the background. Brightness and volume gestures and swipe to fullscreen, the seek step from the player settings; in landscape the chat is as wide as in Twitch's player, and the strip between video and chat can be dragged\n"
                            + "Twitch emotes in VOD chat after Cyrillic text or an emoji are pictures again, not words (a bug in Twitch itself; Fixes > Twitch emotes in VOD chat)\n"
                            + "The 7TV, BTTV, FFZ buttons in the emote panel no longer leave an empty screen under the last section"},
            {"0.5.15-beta",
                    "Записи (настройки > Запись и скачивание): записи трансляций и скачанные видео одним списком, идущие, недокачанные и готовые. Прерванную запись можно продолжить: архив канала и видео докачиваются с места обрыва без потерь, эфир без архива - с текущего момента. Запись удаляется вместе с файлом\n"
                            + "Плеер записей: запись играет прямо в моде, с чатом как в Twitch (значки, цвета ников, смайлы Twitch, 7TV, BTTV и FFZ), с пиками чата на перемотке, скоростью и сдвигом чата; в горизонтальном виде чат колонкой справа\n"
                            + "Чат можно сохранять вместе с записью и скачанным видео (Запись и скачивание > Записывать чат)\n"
                            + "Автозапись после закрытия приложения продолжает прерванную запись в том же файле, а не начинает новую\n"
                            + "Скачивание видео ставится на паузу и останавливается как запись, и можно качать несколько сразу\n"
                            + "Идеи и баги: к записям и ответам можно приложить картинки, видео и логи мода. Логи видите только вы и разработчик\n"
                            + "Всё, что сохраняет файлы на телефон, теперь в одном разделе «Запись и скачивание»: запись трансляций, автозапись, скачивание видео и клипов. Раздел про VOD называется «Видео и клипы»\n"
                            + "Автозапись: у каждого канала своё качество, если такого нет - берётся ближайшее ниже. В пояснении расписано, как она работает и что её ограничивает\n"
                            + "Исходное качество в списках подписано, какое оно: «Источник (1080p60)»",
                    "Recordings (settings > Recording and downloads): stream recordings and downloaded videos in one list, running, unfinished and finished. A recording cut short can go on: the channel's archive and videos continue where they stopped with nothing lost, a stream without an archive from the current moment. Deleting a recording deletes its file\n"
                            + "Recording player: a recording plays right in the mod, with the chat as in Twitch (badges, nick colours, Twitch, 7TV, BTTV and FFZ emotes), chat peaks on the seek bar, speed and chat offset; in landscape the chat is a column on the right\n"
                            + "The chat can be saved with a recording and a downloaded video (Recording and downloads > Record the chat)\n"
                            + "After the app closes, auto-record continues the cut recording in the same file instead of starting a new one\n"
                            + "Video downloads pause and stop like recordings, and several can run at once\n"
                            + "Ideas and bugs: pictures, videos and the mod's logs can be attached to posts and replies. Logs are seen only by you and the developer\n"
                            + "Everything that saves files to the phone is now in one section, Recording and downloads: stream recording, auto-record, VOD and clip downloads\n"
                            + "Auto-record: each channel has its own quality; if there's none such, the nearest lower one is taken. The explanation says how it works and what limits it\n"
                            + "The source quality in lists says which it is: \"Source (1080p60)\""},
            {"0.5.14-beta",
                    "Запись трансляций: кнопка в плеере live пишет стрим в файл в Загрузки/ReTwitch, можно с начала эфира и без рекламы (из архива канала), с остановкой по концу эфира или по таймеру. Автозапись: выбранные каналы пишутся сами, как только выходят в эфир (настройки > Запись и скачивание)\n"
                            + "Запись трансляций и скачивание видео идут в фоне через уведомление: Android их больше не обрывает, когда приложение свёрнуто или экран выключен\n"
                            + "Идеи и баги (настройки > Сервис): предложите идею или сообщите о баге, голосуйте и комментируйте; ответы разработчика отмечаются в настройках\n"
                            + "Язык и перевод (настройки > Сервис): язык мода можно выбрать отдельно от телефона, перевод скачать файлом для таблицы, поправить и загрузить обратно или сделать новый язык\n"
                            + "Глобальные смайлы 7TV, BTTV и FFZ можно отключить: останутся только смайлы канала, а канал без своих не покажет эти разделы в панели (эмоуты)\n"
                            + "Окно «Файлы cookie и предпочтения рекламы» при запуске можно отключить (реклама)\n"
                            + "Список изменений в окне обновления оформлен как в «О моде»: версии жирным, пункты списком\n"
                            + "Полоска под вкладками «Отслеживаемое», «В эфире», «Клипы» с крупным шрифтом стоит под выбранной вкладкой (исправления)\n"
                            + "После картинки в картинке чат в полноэкранном режиме больше не занимает весь экран, выталкивая видео",
                    "Stream recording: a button in the live player records the stream to a file in Downloads/ReTwitch, even from the stream's start and without ads (from the channel's archive), stopping when the stream ends or on a timer. Auto-record: chosen channels are recorded on their own as soon as they go live (settings > Recording and downloads)\n"
                            + "Recording and VOD downloads run in the background with a notification: Android no longer cuts them off when the app is minimized or the screen is off\n"
                            + "Ideas and bugs (settings > Service): suggest an idea or report a bug, vote and comment; the developer's replies are marked in the settings\n"
                            + "Language and translation (settings > Service): pick the mod's language apart from the phone's, download the translation as a file for a spreadsheet, fix it and load it back, or make a new language\n"
                            + "Global 7TV, BTTV and FFZ emotes can be turned off: only the channel's emotes stay, and a channel without its own has no such sections in the panel (emotes)\n"
                            + "The \"Cookies and ad preferences\" dialog at start can be turned off (ads)\n"
                            + "The changelog in the update dialog looks like the one in About: versions in bold, items as a list\n"
                            + "The underline under Following, Live and Clips sits under the selected tab with a large font (fixes)\n"
                            + "After picture-in-picture the chat in full screen no longer takes the whole screen and pushes the video out"},
            {"0.5.13-beta",
                    "Стримы с Drops снова идут через прокси трансляций: с ReYohoho и TTV LOL PRO Drops засчитываются, пункт «Drops без прокси» убран\n"
                            + "В списке прокси у Luminous и PerfProd написано, что Drops с ними не засчитываются",
                    "Streams with Drops go through the stream proxy again: Drops count with ReYohoho and TTV LOL PRO, the \"Drops without the proxy\" option is gone\n"
                            + "The proxy list says Drops don't count with Luminous and PerfProd"},
            {"0.5.12-beta",
                    "Если стрим с Drops идёт напрямую с Twitch в обход прокси, в чате об этом появляется строка: там же сказано, где это выключить (настройки сети)",
                    "When a stream with Drops comes straight from Twitch past the proxy, a line in chat says so and where to turn it off (network settings)"},
            {"0.5.11-beta",
                    "Новый прокси трансляций TTV LOL PRO (настройки сети): мастер-плейлист Twitch идёт через их сервер в другой стране, записи - напрямую\n"
                            + "Убраны отключённые серверы PerfProd (EU, NA, SA): они отвечали 403 или молчали у всех. Если был выбран один из них, теперь стоит «без прокси»",
                    "New stream proxy TTV LOL PRO (network settings): Twitch's master playlist goes through their server in another country, VODs go direct\n"
                            + "Removed the PerfProd servers that went offline (EU, NA, SA): they answered 403 or nothing for everyone. If one of them was selected, it's now \"no proxy\""},
            {"0.5.10-beta",
                    "Пункт «Модерация» в меню сообщения теперь появляется и не обрезается: удалить, таймаут, бан и разбан - в одном окне",
                    "The Moderation item in the message menu now shows up and isn't cut off: delete, timeout, ban and unban in one dialog"},
            {"0.5.9-beta",
                    "Для модераторов: удалить сообщение, таймаут, бан и разбан прямо из меню сообщения, в том числе свои сообщения и сообщения других модераторов (настройки модерации)\n"
                            + "Размер превью каналов в эфире в «Отслеживаемом»: средние или крупные (настройки главной)\n"
                            + "Счётчик новых сообщений, пока вы читаете чат выше (сообщения чата)\n"
                            + "Свой цвет для подсветки слов и ников из списка, отдельно от упоминаний\n"
                            + "С прокси трансляций снова начисляются Drops: стримы с Drops идут напрямую от Twitch (настройки сети)\n"
                            + "«Если вас забанили на канале» работает и при бане только в чате: вместо «Выполнено отключение от чата» чат читается анонимно\n"
                            + "У своих сообщений снова есть время\n"
                            + "Амбилайт с зеркальным видео больше не закрывает картинку\n"
                            + "«Вертикальный вид» в полном экране со скрытым чатом снова на всю ширину, без пустой полосы справа\n"
                            + "На стримах с вертикальным форматом кнопки макета больше не закрывают паузу: у них остаются только значки (исправления)",
                    "For moderators: delete a message, timeout, ban and unban right from the message menu, own messages and other moderators' included (moderation settings)\n"
                            + "The size of live channel previews in Following: medium or large (home settings)\n"
                            + "A count of new messages while you read chat higher up (chat messages)\n"
                            + "A colour of its own for the highlighted words and nicks, apart from mentions\n"
                            + "Drops count again with a stream proxy: streams with Drops come straight from Twitch (network settings)\n"
                            + "\"If you're banned on a channel\" also works with a chat-only ban: instead of \"Disconnected from chat\" the chat is read anonymously\n"
                            + "Your own messages have their time again\n"
                            + "Ambilight with a mirrored video no longer covers the picture\n"
                            + "Vertical view in full screen with the chat hidden takes the whole width again, no empty strip on the right\n"
                            + "On streams with a vertical format the layout buttons no longer cover pause: only their icons stay (fixes)"},
            {"0.5.8-beta",
                    "Отчёты о сбоях переведены на другой сервис: у прежнего кончались лимиты, и часть сбоев не доходила",
                    "Crash reports moved to a different service: the old one kept hitting its limits and some crashes never arrived"},
            {"0.5.7-beta",
                    "Удалённые сообщения можно закрасить целиком, вместе с ником, как в браузере: цвет и насыщенность настраиваются (сообщения чата)\n"
                            + "Отслеживаемые категории можно показывать по алфавиту (настройки главной)\n"
                            + "Раскраска ника RTE и 7TV появляется уже на первом сообщении, а не со следующего\n"
                            + "Ники снова по центру значков, а низ у значков разной высоты на одной линии\n"
                            + "Со скрытой табличкой об историях «Отслеживаемое» обновляется с первой оттяжки\n"
                            + "В логе блокировки рекламы теперь видны зависания плеера и смена качества, со скоростью сети и буфером",
                    "Deleted messages can be tinted whole, name included, as on the web: colour and strength are adjustable (chat messages)\n"
                            + "Followed categories can be shown A to Z (home settings)\n"
                            + "RTE and 7TV nick paints show on the first message, not from the next one\n"
                            + "Names are centred on badges again, and badges of different heights end on one line\n"
                            + "With the stories placeholder hidden, Following refreshes on the first pull\n"
                            + "The ad blocking log now shows player stalls and quality changes, with network speed and buffer"},
            {"0.5.6-beta",
                    "На наградах за баллы можно показать кулдаун: таймер на иконке или ❌, если награда закончилась",
                    "Channel points rewards can show their cooldown: a timer on the icon, or ❌ if out of stock"},
            {"0.5.5-beta",
                    "Ответы на ваши сообщения могут подсвечиваться и вибрировать как упоминания (настройки упоминаний)\n"
                            + "При отказе live стрима или VOD (403, недоступно в вашем регионе) будет попытка загрузить поток минуя прокси. Если это не помогло - вам поможет только IP в стране, где разрешён просмотр канала"
                            + "\nВ компактном списке «В эфире» под первым стримом больше нет пустого экрана на ~20 секунд"
                            + "\nИнтерфейс мода на испанском, перевод - @FredMan95"
                            + "\nАнимированные смайлы в стриках, подписках и объявлениях больше не замирают"
                            + "\nСмайлы 7TV, BTTV и FFZ в стриках, подписках и объявлениях больше не остаются текстом и анимируются"
                            + "\nС настройкой «Открывать Отслеживаемое» приложение сразу стартует на этой вкладке: без «В эфире» и быстрее"
                            + "\nС «Сообщениями без пачек» и анимацией новых сообщений строки на быстром чате больше не наезжают друг на друга"
                            + "\nУ анимации новых сообщений появилось предупреждение: на быстром чате её лучше не включать",
                    "Replies to your messages can be highlighted and vibrate like mentions (mention settings)\n"
                            + "If a live stream or VOD fails (e.g., a 403 error or \"not available in your region\"), the system will attempt to load the stream by bypassing the proxy. If that does not work, the only solution is to use an IP address from a country where viewing the channel is permitted."
                            + "\nThe compact Live list no longer shows a blank screen below the first stream for ~20 seconds"
                            + "\nThe mod's interface in Spanish, translated by @FredMan95"
                            + "\nAnimated emotes in watch streaks, subs and announcements no longer freeze"
                            + "\n7TV, BTTV and FFZ emotes in watch streaks, subs and announcements no longer stay as text, and they animate"
                            + "\nWith \"Open Following\" the app starts right on that tab: no Live first, and faster"
                            + "\nWith messages without batches and new message animation, rows no longer pile up on a fast chat"
                            + "\nNew message animation now warns that it's better left off in a fast chat"},
            {"0.5.4-beta",
                    "Скачивание записи можно поставить на паузу или отменить: в настройках мода и в уведомлении\n"
                            + "Кнопку баллов у поля ввода можно скрыть совсем, отдельно в портрете и в полном экране\n"
                            + "Можно убрать табличку «Здесь будут появляться истории», сами истории остаются",
                    "A VOD download can be paused or cancelled: in the mod settings and in the notification\n"
                            + "The points button by the chat input can be hidden entirely, separately in portrait and in fullscreen\n"
                            + "The \"Stories will appear here\" card can be removed, stories themselves stay"},
            {"0.5.3-beta",
                    "Баланс баллов в полном экране снова рядом со значком, положение под значком стало отдельной настройкой (настройки поля ввода)\n"
                            + "В «Отслеживаемом» снова все отслеживаемые категории, а не первые 10\n"
                            + "Кнопки перемотки записи показывают выбранный шаг, а не 10 и 30\n"
                            + "Прогресс скачивания записи: в настройках мода и при повторном нажатии на кнопку скачивания\n"
                            + "Исправлено: друзья RTE не видели, какой стрим вы смотрите\n"
                            + "Исправлено: стрим зависал на минуты при смене качества в режиме «Авто», особенно на слабом интернете",
                    "The fullscreen points balance is back next to the icon, placing it under the icon is now a separate setting (input settings)\n"
                            + "Following shows all followed categories again, not just the first 10\n"
                            + "VOD seek buttons show the chosen step instead of 10 and 30\n"
                            + "VOD download progress: in the mod settings and on another tap of the download button\n"
                            + "Fixed: RTE friends couldn't see which stream you were watching\n"
                            + "Fixed: the stream froze for minutes when Auto quality switched, especially on a weak connection"},
            {"0.5.2-beta",
                    "Исправлено: после возврата из мини-плеера не работали смайлы канала, если в это время открывался чат другого канала\n"
                            + "Значок RTE в карточке зрителя больше не теряется при сбое сети\n"
                            + "При смене иконки приложения ярлык на рабочем столе больше не пропадает\n"
                            + "Плашка «Includes Paid Promotion» на плеере скрывается вместе с баннерами\n"
                            + "Баланс баллов в полном экране стоит под значком, поле ввода стало шире\n"
                            + "В «Вертикальном виде» можно скрыть кнопки сверху и панель снизу (настройки кнопок плеера)\n"
                            + "Без аккаунта настройки мода открываются кнопкой над нижней панелью\n"
                            + "Картинки в поле ввода: теперь и для эмоутов Twitch, и для ещё не скачанных\n"
                            + "Исправлено: стрим, закрытый во время загрузки, продолжал играть звуком на фоне\n"
                            + "Эмоуты за подписку добавляются в избранное\n"
                            + "Обход бана на канале: стрим запускается, чат идёт анонимно\n"
                            + "Друзья RTE на главной: кто что смотрит, под разделом «В эфире» в «Отслеживаемом»\n"
                            + "Число зрителей в чате рядом с онлайном на плеере (настройки кнопок плеера)\n"
                            + "Звук на упоминание: громкость и любой звук из системного списка\n"
                            + "Кнопка «Добавить в друзья» RTE в карточке зрителя\n"
                            + "Эмоуты можно обновить кнопкой в панели эмоутов, не сбрасывая картинки\n"
                            + "Чат вровень со стримом: сообщения ждут задержку видео (настройки чата)\n"
                            + "Убрано окно о моде, которое показывалось раз в 20 запусков",
                    "Fixed: channel emotes stopped working after returning from the mini-player if another channel's chat had been opened meanwhile\n"
                            + "The RTE badge on the viewer card no longer goes missing after a network failure\n"
                            + "The home screen shortcut no longer goes away when the app icon changes\n"
                            + "The \"Includes Paid Promotion\" label on the player is hidden along with banners\n"
                            + "The fullscreen points balance sits under the icon, leaving the input more room\n"
                            + "Vertical view can hide the buttons on top and the bottom panel (player buttons settings)\n"
                            + "Without an account the mod settings open from a button above the bottom bar\n"
                            + "Images in the input: now for Twitch emotes too, and for ones not downloaded yet\n"
                            + "Fixed: a stream closed while loading kept playing its sound in the background\n"
                            + "Sub emotes can be added to favorites\n"
                            + "Channel ban bypass: the stream starts, the chat runs anonymously\n"
                            + "RTE friends on the home screen: who watches what, under the Live section of Following\n"
                            + "Viewers in chat next to the viewer count on the player (player buttons settings)\n"
                            + "A sound on mentions: its volume and any sound from the system list\n"
                            + "An RTE \"Add friend\" button on the viewer card\n"
                            + "Emotes can be refreshed from the emote panel button without clearing the images\n"
                            + "Chat in step with the stream: messages wait for the video's delay (chat settings)\n"
                            + "Removed the dialog about the mod that showed up every 20 launches"},
            {"0.5.1-beta",
                    "Проверка автообновления: новых функций нет",
                    "An auto-update check: no new features"},
            {"0.5.0-beta",
                    "Обновления прямо из приложения: мод сам находит новую версию, показывает, что изменилось, и обновляется после подтверждения\n"
                            + "Настройки мода переделаны: разделы по задачам вместо длинных списков, короткие понятные названия и пояснения\n"
                            + "Превью «до» и «после»: нажмите на название настройки, а нажатие на картинку сразу её переключает\n"
                            + "На страницах вида чата, кнопок плеера и данмаку сверху живой макет, который меняется вместе с настройками\n"
                            + "Ползунки и кнопки выбора прямо в строке вместо диалогов, зависимые настройки прячутся вместе с главной\n"
                            + "Настройки, которым нужен перезапуск, отмечены значком, а плашка перезапуска пропадает, если вернуть всё как было\n"
                            + "Обновлена кнопка мода в настройках Twitch, на главном экране мода появились ссылки на новости и поддержку\n"
                            + "В «О моде» список проектов, на которых основан мод, со ссылками и тексты лицензий\n"
                            + "Значки в чате стоят на линии текста, как в браузере, а не свисают ниже\n"
                            + "Смайлик у поля ввода бокового чата можно показывать только при наборе, тогда поле получает его место (настройки интерфейса)\n"
                            + "Исправлено: в узком боковом чате с балансом баллов поле ввода схлопывалось после закрытия клавиатуры, при открытой панели эмоутов и при неотправленном тексте",
                    "Updates right from the app: the mod finds a new version by itself, shows what changed and updates once you confirm\n"
                            + "The mod settings are redone: sections by task instead of long lists, short clear names and explanations\n"
                            + "Before and after previews: tap a setting's name, and tapping a picture switches it right away\n"
                            + "Chat look, player buttons and danmaku pages have a live mock-up on top that follows the settings\n"
                            + "Sliders and choice chips right in the row instead of dialogs, dependent settings fold away with their main one\n"
                            + "Settings that need a restart carry a mark, and the restart bar goes away if you put things back\n"
                            + "The mod's button in Twitch's settings is updated, and the mod's main screen has links to news and support\n"
                            + "\"About\" lists the projects the mod is built on, with links and the license texts\n"
                            + "Chat badges sit on the text line, as on the web, instead of hanging below it\n"
                            + "The side chat's emote button can show only while typing, giving its room to the input (interface settings)\n"
                            + "Fixed: in a narrow side chat with the points balance, the input collapsed after the keyboard closed, with the emote panel open and with unsent text"},
            {"0.4.19-alpha",
                    "Компактный список трансляций на вкладке «В эфире»: превью слева, ник, название и категория справа, а полки «From channels you follow» и «Clips for you» там можно скрыть (настройки интерфейса)\n"
                            + "Серая заглушка вместо превью трансляции больше не остаётся навсегда, даже с выключенным обновлением превью",
                    "Compact stream list on the Live tab: preview on the left, nick, title and category on the right, and the \"From channels you follow\" and \"Clips for you\" shelves there can be hidden (interface settings)\n"
                            + "A grey placeholder instead of a stream preview no longer stays forever, even with preview refresh off"},
            {"0.4.18-alpha",
                    "Эмоуты 7TV, добавленные, удалённые или переименованные на канале, меняются сразу, без переподключения к чату, а в чате появляется строка об этом\n"
                            + "Данмаку: сообщения чата летят поверх видео в горизонтальном режиме, с ником и эмоутами (настройки плеера)\n"
                            + "В карточке зрителя: история его сообщений в этом чате, значок RTE и раскраска ника, подписи кнопок больше не наезжают друг на друга\n"
                            + "Значок ReYohoho Staff у команды ReYohoho, в чате и в карточке зрителя\n"
                            + "Чередование фона строк чата (настройки чата)\n"
                            + "Нажатие на эмоут в чате открывает его карточку, а не профиль, в том числе у эмоутов с zero-width\n"
                            + "Бан на канале: чат виден под плашкой «Вы забанены», трансляция играет без привязки к аккаунту, если канал запретил просмотр забаненным (настройки плеера)\n"
                            + "Вход необязателен: кнопка «продолжить без аккаунта» на экране входа, до 1080p и без функций аккаунта\n"
                            + "Жесты яркости и громкости работают по краям видео, свайп вниз по центру сворачивает плеер, в «Вертикальном виде» тоже; свайп вверх по плееру в портрете - полный экран, вниз по центру в полном экране - выход (настройки плеера)\n"
                            + "Спонсорское оформление каналов скрывается вместе с display-рекламой\n"
                            + "Резервные потоки на время рекламы: сперва типы, которые реже бывают с рекламой",
                    "7TV emotes added, removed or renamed on the channel change right away, with no chat reconnect, and a line in chat says so\n"
                            + "Danmaku: chat messages fly over the video in landscape, with nicks and emotes (player settings)\n"
                            + "On the viewer card: their message history in this chat, the RTE badge and nick paint; button labels no longer run into each other\n"
                            + "A ReYohoho Staff badge for the ReYohoho team, in chat and on the viewer card\n"
                            + "Alternating chat row backgrounds (chat settings)\n"
                            + "Tapping an emote in chat opens its card rather than the profile, zero-width stacks included\n"
                            + "Banned on a channel: the chat shows under the \"You are banned\" notice, and the stream plays not tied to the account when the channel stops banned viewers from watching (player settings)\n"
                            + "Signing in is optional: a \"continue without an account\" button on the login screen, up to 1080p and no account features\n"
                            + "Brightness and volume gestures work at the sides of the video, a swipe down in the middle minimizes the player, in Vertical view too; a swipe up on the portrait player goes fullscreen, and down in the middle of fullscreen comes back (player settings)\n"
                            + "Sponsored channel skins are hidden with display ads\n"
                            + "Backup streams during ads: the types that carry ads less often come first"},
            {"0.4.17-alpha",
                    "«Эксперименты Twitch» (Диагностика): все флаги функций Twitch с поиском, любой можно переопределить - например, включить то, что ещё не раскатили на всех\n"
                            + "Новая иконка по умолчанию - Twitch со звёздами; в настройках интерфейса можно выбрать стоковую или тёмную",
                    "\"Twitch experiments\" (Diagnostics): all of Twitch's feature flags with a filter, any of them can be overridden, e.g. to turn on what isn't rolled out to everyone yet\n"
                            + "New default icon: Twitch with stars; the interface settings can switch to the stock or the dark one"},
            {"0.4.16-alpha",
                    "Превью трансляций в «Отслеживаемом» обновляются сами раз в 2 минуты, а оттяжка вниз обновляет их сразу: раньше CDN Twitch по 5 минут отдавал старый кадр, и превью почти не менялись",
                    "Stream previews on Following refresh on their own every 2 minutes, and pull to refresh updates them right away: Twitch's CDN used to serve a stale frame for 5 minutes, so previews barely changed"},
            {"0.4.15-alpha",
                    "В настройках мода появился поиск: ищет по названиям и описаниям на русском и английском сразу",
                    "The mod settings have a search field: it matches titles and descriptions in both Russian and English"},
            {"0.4.14-alpha",
                    "Эмоуты 7TV, BTTV и FFZ больше не пропадают надолго после сбоя сети: загрузка повторяется через 30 секунд, а панель эмоутов подхватывает наборы, загруженные после её открытия\n"
                            + "Если сервер прокси эмоутов перестал отвечать, мод сразу переключается на другой и повторяет загрузку",
                    "7TV, BTTV and FFZ emotes no longer go missing for a long time after a network hiccup: loading retries after 30 seconds, and the emote picker picks up sets that loaded after it was opened\n"
                            + "If the emote proxy server stops answering, the mod switches to another one right away and retries the load"},
            {"0.4.12-alpha",
                    "Боковой чат больше не скачет при нажатии на плеер на устройствах, где это ещё оставалось: ширина чата держится и пока появляются кнопки",
                    "The side chat no longer jumps when tapping the player on devices that still had it: its width holds while the controls appear"},
            {"0.4.11-alpha",
                    "«Отслеживаемое»: при скрытии промо кнопка «Попробуйте без рекламы» больше не оставляет пустое место, а кнопка сортировки стоит рядом с «В эфире»\n"
                            + "Размер текста чата применяется и к наградам за баллы, стрикам, подпискам и строкам мод-логов, а значки меняются вместе с ним\n"
                            + "Подсветка FIRST MESSAGE больше не цепляет следующее сообщение того же зрителя, даже если оно такое же\n"
                            + "Можно скрыть разделы «Отслеживаемого» под каналами в эфире: категории, «Продолжить просмотр», неактивные каналы (настройки интерфейса)\n"
                            + "В «Отслеживаемом» можно включить значок серии просмотров на каналах, где она ещё не продлена\n"
                            + "Тёмная иконка теперь и в лаунчерах, которые показывали старую фиолетовую\n"
                            + "Боковая панель навигации не просвечивает у выреза камеры, пока открыта клавиатура\n"
                            + "При запуске «Отслеживаемое» открывается сразу: на медленных телефонах сначала на пару секунд показывалось «В эфире»\n"
                            + "Цветные /me и упоминания @ника цветом и раскраской зрителя, как в RTE (настройки чата, по умолчанию выключено)\n"
                            + "Картинки в чате загружаются с User-Agent браузера: некоторые хостинги не отдают их приложениям\n"
                            + "Оттяжка вниз в «Отслеживаемом» обновляет превью трансляций, а не только перезапуск приложения\n"
                            + "Сообщения в чате могут появляться сразу и по одному, как в веб-версии: Twitch собирает их и показывает пачкой раз в секунду, с задержкой до секунды (настройки чата, по умолчанию выключено)\n"
                            + "«Плавное появление сообщений» переименовано в «Анимация новых сообщений» и теперь по умолчанию выключено: на быстром чате анимации вставали в очередь и сообщения шли рывками",
                    "Following: with promotions hidden, the \"Try Ad-Free\" button no longer leaves an empty gap and the sort button stays next to \"Live Now\"\n"
                            + "Chat text size also applies to channel point rewards, streaks, subs and mod log lines, and badges scale with it\n"
                            + "The FIRST MESSAGE highlight no longer catches the viewer's next message even if it reads the same\n"
                            + "Sections of Following below the live channels can be hidden: categories, Continue Watching, offline channels (interface settings)\n"
                            + "Following can show the watch streak tag on channels where the streak isn't extended yet\n"
                            + "The dark icon also shows in launchers that kept the old purple one\n"
                            + "The navigation rail no longer shows through by the camera cutout while the keyboard is open\n"
                            + "Following opens right away at launch: on slow phones Live showed for a couple of seconds first\n"
                            + "Coloured /me and @mentions in the viewer's colour and paint, as in RTE (chat settings, off by default)\n"
                            + "Chat images load with a browser User-Agent: some image hosts refuse apps\n"
                            + "Pull to refresh on Following updates stream previews, not only an app restart\n"
                            + "Chat messages can show up right away and one by one, as on the web: Twitch collects them and shows a batch once a second, up to a second late (chat settings, off by default)\n"
                            + "\"Smooth message appearance\" is now \"Animate new messages\" and is off by default: in a fast chat the animations queued up and messages arrived in jerks"},
            {"0.4.8-alpha",
                    "«Расширять боковой чат, пока открыт опрос или прогноз» работает и на экране итога прогноза (выигрыш или проигрыш), и в подробностях ставок; «Назад» закрывает и их",
                    "\"Widen the side chat while a poll or prediction is open\" also covers the prediction result screen (won or lost) and the bet details; Back closes them too"},
            {"0.4.7-alpha",
                    "«Назад» (и жест назад) в полноэкранном режиме закрывает прогноз или опрос, открытый в боковом чате в окне баллов канала (с «‹ Прогноз ✕» сверху); раньше «Назад» в этом окне не делал ничего. Если закрывать нечего, «Назад» работает как в Twitch. Работает вместе с «Расширять боковой чат, пока открыт опрос или прогноз» (настройки плеера)\n"
                            + "Сообщения за баллы канала и другие сообщения-плашки больше не пропадают из чата целиком, когда автора банят или сообщение удаляют: текст остаётся серым или зачёркнутым, как у обычных удалённых (кроме режима «как в Twitch»)\n"
                            + "Диагностика > «Запись банов и удалённых сообщений в файл»: баны, отстранения и удаления в чате и что после них стало со строками этого пользователя - включите, если сообщение забаненного пропадает из чата целиком, и пришлите файл из «Загрузок»",
                    "Back (and the back gesture) in fullscreen closes a prediction or poll opened in the side chat's channel points window (\"‹ Prediction ✕\" on top); Back did nothing there before. With nothing to close, Back works as in Twitch. Works together with \"Widen the side chat while a poll or prediction is open\" (player settings)\n"
                            + "Channel points messages and other notice-style messages no longer vanish from chat when their author is banned or the message is deleted: the text stays grey or struck through like other deleted messages (except in Twitch's own mode)\n"
                            + "Diagnostics, \"Log bans and deleted messages to a file\": chat bans, timeouts and deletions and what became of that user's lines after them -- turn it on if a banned user's message vanishes from chat entirely, and send the file from Downloads"},
            {"0.4.6-alpha",
                    "AutoMod в чате как в режиме модератора: причина, задержанное сообщение на красном фоне и кнопки «Разрешить • Отклонить» прямо в строке, без отдельного окна; после решения (вашего или другого модератора) кнопки зачёркиваются\n"
                            + "AutoMod в чате: причина по-человечески («запрещённое слово канала») вместо BlockedTermCaughtMessageReason\n"
                            + "Модификаторы смайлов (BTTV w!, h!, v!, z!, c!, l!, r!, p!, s! и FFZ ffzW, ffzX, ffzY, ffzCursed) больше не показываются отдельной картинкой, пока грузится смайл, к которому они относятся, а нарисованные так раньше (например, в истории чата при входе) встают на место, когда смайл загрузится\n"
                            + "Полоска между плеером и чатом больше не остаётся поверх параметров трансляции, если открыть их, пока видны кнопки плеера (в 0.4.2 это не было исправлено до конца)\n"
                            + "Вернулись фильтры звука (настройки плеера > Аудио, Android 9+, по умолчанию выключено): усиление громкости, басы, верхние частоты, разборчивость голоса и лимитер; работают с компрессором и без него, изменения и кнопка компрессора срабатывают сразу",
                    "AutoMod in chat like Twitch's mod mode: the reason, the held message on a red tint and Allow / Deny buttons right in the line, no dialog; once resolved (by you or another moderator) the buttons are struck through\n"
                            + "AutoMod in chat: a readable reason (\"the channel's blocked term\") instead of BlockedTermCaughtMessageReason\n"
                            + "Emote modifiers (BTTV w!, h!, v!, z!, c!, l!, r!, p!, s! and FFZ ffzW, ffzX, ffzY, ffzCursed) no longer show as a separate image while the emote they modify is loading, and ones already drawn that way (chat history on join, for example) join their emote once it loads\n"
                            + "The handle between the player and chat no longer stays on top of the stream settings when they are opened while the player controls are shown (0.4.2 didn't fully fix it)\n"
                            + "Audio filters are back (player settings, Audio; Android 9+, off by default): volume boost, bass, treble, voice clarity and a limiter; they work with or without the compressor, and changes and the compressor button apply at once"},
            {"0.4.3-alpha",
                    "AutoMod в чате: нажатие на строку задержанного сообщения открывает «Разрешить / Отклонить» (в 0.4.2 нажатие не срабатывало)\n"
                            + "AutoMod в чате: у сообщений с запрещёнными словами больше нет «(unknown 0)»",
                    "AutoMod in chat: tapping a held message's line opens Allow / Deny (the tap did nothing in 0.4.2)\n"
                            + "AutoMod in chat: messages held for blocked terms no longer say \"(unknown 0)\""},
            {"0.4.2-alpha",
                    "VOD скачивается в несколько раз быстрее: части видео качаются по 8 одновременно, оборвавшаяся часть перекачивается\n"
                            + "В уведомлении о скачивании VOD - сколько скачано, примерный размер файла и скорость\n"
                            + "Дата и время VOD в списках и на полках канала вместо «1 нед. назад» (настройки плеера > VOD, по умолчанию выключено)\n"
                            + "Фильтр по категории во вкладке «Видео» канала, как в веб-версии: кнопка над списком, поиск по всем категориям Twitch (до ввода - категории канала); фильтруются прошедшие трансляции, яркие моменты, загрузки и «Просмотреть все» (настройки плеера > VOD, по умолчанию выключено)\n"
                            + "Чат VOD не прокручивается вниз сам, пока вы читаете сообщения выше (настройки чата, по умолчанию выключено)\n"
                            + "Полоска между плеером и чатом больше не рисуется поверх параметров трансляции; если её выключить, выбранная ширина чата остаётся\n"
                            + "Качество по умолчанию не переставляется заново, если уже играет нужное, а скорость VOD сохраняется при смене качества\n"
                            + "Качество по умолчанию больше не перебивает «Только звук» и не меняется, пока приложение в фоне (фоновое воспроизведение)\n"
                            + "AutoMod в чате для модераторов: задержанные сообщения появляются строкой, нажатие - разрешить или отклонить, итог тоже пишется в чат (настройки чата, по умолчанию выключено)",
                    "VODs download several times faster: 8 parts of the video at once, and a part that fails is fetched again\n"
                            + "The VOD download notification shows how much is done, the estimated file size and the speed\n"
                            + "VOD date and time in lists and channel shelves instead of \"1 week ago\" (player settings, VOD; off by default)\n"
                            + "Category filter in a channel's Videos tab, as on the web: a button above the list, a search over all Twitch categories (the channel's own before you type); filters past broadcasts, highlights, uploads and \"View all\" (player settings, VOD; off by default)\n"
                            + "VOD chat no longer scrolls down by itself while you read older messages (chat settings, off by default)\n"
                            + "The handle between the player and chat no longer covers the stream settings; turning it off keeps the chat width you picked\n"
                            + "The default quality isn't set again when it is already playing, and the VOD speed is kept when the quality changes\n"
                            + "The default quality no longer overrides \"Audio only\" and isn't changed while the app is in the background (background playback)\n"
                            + "AutoMod in chat for moderators: held messages show up as chat lines, tap to allow or deny, and the outcome is posted too (chat settings, off by default)"},
            {"0.4.1-alpha",
                    "«Display-реклама, промо-карточки и headliner в ленте» (Реклама и прокси) убирает и рекламный баннер над лентой «Отслеживаемое», и дисплейную рекламу в ленте «В эфире» новой главной",
                    "\"Display ads, sponsored cards and the Following headliner\" (Ads & proxy) now also removes the ad banner above the Following feed and the display ads in the Live feed of the new home screen"},
            {"0.4.0-alpha",
                    "Чат через прокси ReYohoho: «Реклама и прокси», по умолчанию выключено. Если прокси не отвечает, чат на 10 минут подключается напрямую, и об этом пишется в чат\n"
                            + "Скачивание VOD и клипов: кнопка в плеере VOD и в ленте клипов (настройки плеера, по умолчанию выключено). Сразу после нажатия - выбор качества; имя файла - канал и название; файлы - в Загрузки/ReTwitch\n"
                            + "Раскраски ников: раскраски-картинки (в том числе анимированные) и тени; у кого нет раскраски RTE, берётся раскраска 7TV\n"
                            + "Модификаторы и zero-width эмоуты (w!, h!, наложения) работают и в истории чата при входе, и в VOD\n"
                            + "Анимированные эмоуты с конечным числом повторов останавливаются на последнем кадре, а не начинаются заново с каждым новым сообщением\n"
                            + "Удалённые сообщения (в том числе забаненных) по умолчанию видны серым. Кто уже выбрал режим, у того ничего не меняется\n"
                            + "Страница «RTE» в настройках: статус подписки RTE и друзья RTE - список друзей и где они смотрят, сообщение друзьям, какой стрим вы смотрите (по умолчанию выключено). Регистрация в RTE отправляется при каждом запуске\n"
                            + "Кнопка «Сбросить все настройки мода» (Резервная копия настроек); избранные эмоуты и смещения чата VOD сохраняются\n"
                            + "«Назад» (и жест назад) в полноэкранном режиме сворачивает открытый в боковом чате прогноз или опрос и возвращает обычную ширину чата\n"
                            + "Тёмная иконка приложения и тёмный экран запуска с надписью ReTwitch; стрелка «назад» в настройках мода - в стиле Twitch",
                    "Chat through the ReYohoho proxy: Ads & proxy, off by default. While the proxy doesn't answer, chat connects directly for 10 minutes and says so in the chat\n"
                            + "VOD and clip download: a button in the VOD player and the clip feed (player settings, off by default). The quality is picked right after the tap; the file is named after the channel and the title, in Downloads/ReTwitch\n"
                            + "Nick paints: image paints (animated ones too) and shadows; users without an RTE paint get their 7TV one\n"
                            + "Modifiers and zero-width emotes (w!, h!, overlays) also work in the chat history on join and in VODs\n"
                            + "Animated emotes with a finite loop stop on their last frame instead of restarting with every new message\n"
                            + "Deleted messages (banned users' too) show in grey by default; a mode you already picked stays\n"
                            + "An RTE settings page: the RTE subscription status and RTE friends -- your friends and where they watch, telling friends which stream you watch (off by default). RTE registration is sent on every start\n"
                            + "A \"Reset all mod settings\" button (Settings backup); favorite emotes and VOD chat offsets are kept\n"
                            + "Back (and the back gesture) in fullscreen collapses a prediction or poll opened in the side chat and gives the chat its width back\n"
                            + "Dark app icon and a dark launch screen saying ReTwitch; the back arrow in the mod settings in Twitch's style"},
            {"0.3.9-alpha",
                    "Аудиокомпрессор перенастроен: громкое и тихое выравниваются мягче (раньше давил громкое сильнее и поднимал тихое)\n"
                            + "Кнопка компрессора снова выключает и включает его сразу, без перезахода на стрим\n"
                            + "Убраны фильтры звука из настроек плеера (усиление, басы, верхние частоты, голос, лимитер) - остался только компрессор\n"
                            + "Баланс баллов канала можно показывать рядом с иконкой и в полноэкранном режиме (Интерфейс > поле ввода, по умолчанию выключено)\n"
                            + "Задержка в поле ввода чата - просто секунды («5.5 с»), без слова «Задержка»: в узкой колонке чата оно обрезалось\n"
                            + "С включённым делителем чата в «Вертикальном виде» кнопки и меню плеера снова на всю ширину (делитель сжимал их в левую треть экрана), а в мини-плеере снова есть кнопки «развернуть», «пауза» и «закрыть»\n"
                            + "Окно со ссылками на Boosty и Telegram при первом запуске больше не пропадает под экраном входа Twitch - показывается на нём заново\n"
                            + "Жесты яркости и громкости можно включить и в «Вертикальном виде» (вертикальные стримы в портрете) - отдельный пункт в настройках плеера, по умолчанию выключен",
                    "The audio compressor is retuned: loud and quiet parts are evened out more gently (it used to squash loud parts harder and lift quiet ones)\n"
                            + "The compressor button turns it on and off right away again, no need to reopen the stream\n"
                            + "Removed the audio filters from the player settings (boost, bass, treble, voice, limiter): only the compressor is left\n"
                            + "The channel points balance can show next to the icon in fullscreen too (Interface > chat input, off by default)\n"
                            + "The latency in the chat input is just the seconds (\"5.5 s\"), without the word \"Latency\" that got cut off in the narrow side chat\n"
                            + "With the chat divider on, the player buttons and menu in Vertical view span the full width again (the divider squeezed them into the left third), and the mini player has its expand, pause and close buttons back\n"
                            + "The Boosty / Telegram window on the first launch no longer disappears under Twitch's sign-in screen: it comes up again on it\n"
                            + "Brightness and volume gestures can also be turned on in Vertical view (portrait streams): a separate switch in the player settings, off by default"},
            {"0.3.8-alpha",
                    "VOD для подписчиков: исходное качество называется как у Twitch (например, 1080p60) и выбирается качеством по умолчанию - раньше вместо него включалось 720p60\n"
                            + "TwitchNoSub - в благодарностях в «О моде»",
                    "Sub-only VODs: the source quality is named like Twitch's (1080p60, for example) and is picked as the default quality, where 720p60 played before\n"
                            + "TwitchNoSub is in the acknowledgements under About"},
            {"0.3.7-alpha",
                    "VOD «только для подписчиков» можно смотреть без подписки: замок в списках пропадает, а если Twitch отказывает в плейлисте, мод собирает его из CDN записей (настройки плеера > VOD, по умолчанию выключено). Не работает в списках VOD на экранах React Native\n"
                            + "Гигантские эмоуты FFZ за баллы срабатывают и в наградах, полученных до того, как мод загрузил награды канала (история чата при входе)",
                    "Sub-only VODs play without a sub: the lock in VOD lists goes away, and when Twitch refuses the playlist the mod builds one from the VOD CDN (player settings > VODs, off by default). Not in VOD lists on React Native screens\n"
                            + "FFZ giant emote rewards also work on redemptions that arrived before the mod loaded the channel's rewards (chat history on join)"},
            {"0.3.6-alpha",
                    "«Отслеживаемое» по умолчанию: после возврата на главную (например, из настроек) она больше не перескакивает на «В эфире»",
                    "Following by default: coming back to the home screen (from settings, for example) no longer jumps to Live"},
            {"0.3.5-alpha",
                    "Шапка чата: отдельно скрываются заголовок «Чат» и кнопки «Подписаться» / «Сделать подарок» (подарок - и отдельно); если в шапке ничего не осталось, она прячется целиком вместе с тонкой линией под ней - отдельный пункт для линии из 0.3.4 убран",
                    "Chat header: the \"Chat\" title and the Subscribe / Gift a Sub buttons hide on their own (Gift also alone); a header left with nothing in it goes away whole with the thin line under it, so the 0.3.4 line switch is gone"},
            {"0.3.4-alpha",
                    "Шапка чата в настройках разобрана по порядку на экране: шапка целиком, «Сделать подарок», расширения, таблицы лидеров и новый пункт - тонкая линия под шапкой\n"
                            + "Серая полоса над сообщениями - это платные закреплённые сообщения: пункт первым в новом разделе «Над сообщениями: закрепы и баннеры», убирает и пустую полосу\n"
                            + "Убран пункт 0.3.3 «серая полоса под шапкой»: он дублировал «таблицы лидеров» и «расширения»",
                    "The chat header settings follow the screen order: whole header, Gift a Sub, extensions, leaderboards, and a new switch for the thin line under the header\n"
                            + "The grey strip above the messages is paid pinned messages: its switch comes first in the new \"Above the messages: pins and banners\" section and removes the strip even when empty\n"
                            + "Removed the 0.3.3 \"grey strip under the header\" switch: it duplicated leaderboards and extensions"},
            {"0.3.3-alpha",
                    "Значки VIP, модератора, стримера, Prime и другие глобальные снова видны в чате: Twitch 31.9.0 откладывал их загрузку при запуске до сигнала, который с модом не приходил («Исправления», включено)\n"
                            + "Настройки «Интерфейс» разложены по местам на экране: плеер, шапка чата (с полосой под ней), баннеры над чатом (переехали со страницы «Чат»), поле ввода, навигация, промо\n"
                            + "«Сделать подарок» - отдельный переключатель рядом с шапкой (прежний вариант «Без кнопки „Сделать подарок“» переносится сам)\n"
                            + "Скрытие всей серой полосы под шапкой чата (таблицы лидеров и расширения)",
                    "VIP, moderator, broadcaster, Prime and other global badges show in chat again: Twitch 31.9.0 put off loading them at launch until a signal that never came with the mod (Fixes, on)\n"
                            + "Interface settings are grouped by where things are on screen: player, chat header (with the strip under it), banners above chat (moved from the Chat page), chat input, navigation, promotions\n"
                            + "Gift a Sub is its own switch next to the header (the old \"without Gift a Sub\" choice carries over)\n"
                            + "Hide the whole grey strip under the chat header (leaderboards and extensions)"},
            {"0.3.2-alpha",
                    "Скрытие кнопок «На весь экран» и «Режим чата» в плеере (настройки интерфейса)\n"
                            + "Курсор в поле ввода чата больше не мигает после закрытия клавиатуры (Android 11+, «Исправления»)\n"
                            + "Метка NEW в настройках - только у пунктов текущей версии",
                    "Hide the Full screen and Chat mode buttons in the player (interface settings)\n"
                            + "The chat input cursor no longer blinks after the keyboard is closed (Android 11+, Fixes)\n"
                            + "The NEW badge in settings marks only what the current version added"},
            {"0.3.0-alpha",
                    "Обновление на Twitch 31.9.0\n"
                            + "Прыжок VOD к началу после рекламы Twitch 31.9.0 исправил сам - исправление мода для него больше не нужно",
                    "Updated to Twitch 31.9.0\n"
                            + "Twitch 31.9.0 fixed VODs jumping back to the start after an ad on its own, so the mod's fix is no longer needed there"},
            {"0.2.4-alpha",
                    "Сборка на новом патчере Morphe 1.20: ресурсы Twitch (разметка, строки) остаются как в оригинале, а не перекодируются при сборке",
                    "Built with the newer Morphe 1.20 patcher: Twitch's resources (layouts, strings) stay as in the original app instead of being re-encoded at build time"},
            {"0.2.3-alpha",
                    "Боковой чат в полноэкранном режиме расширяется до половины экрана, пока открыт опрос или прогноз - видно варианты и проценты (настройки плеера, по умолчанию выключено)",
                    "The fullscreen side chat widens to half the screen while a poll or prediction is open, so options and percentages fit (player settings, off by default)"},
            {"0.2.2-alpha",
                    "Мод-логи в чате заработали: баны, отстранения (с длительностью) и удалённые сообщения видны всем зрителям, модераторы видят, кто это сделал\n"
                            + "Мод-логи - один переключатель вместо трёх (включите заново, если включали в 0.2.1)\n"
                            + "Заработали и другие строки мода в чате: «Модератор очистил чат» и строка о рейде\n"
                            + "Меньше нагрузки на интерфейс: хуки мода не срабатывают дважды и не обходят всё дерево экрана на каждом проходе - меньше подтормаживаний при активном чате",
                    "Mod logs in chat now work: bans, timeouts (with the length) and deleted messages for every viewer, moderators also see who did it\n"
                            + "Mod logs are one switch instead of three (turn it on again if you used them in 0.2.1)\n"
                            + "Other mod lines in chat work too: \"A moderator cleared the chat\" and the raid line\n"
                            + "Less UI load: mod hooks no longer run twice or walk the whole screen tree on every layout pass, so fewer stutters in busy chats"},
            {"0.2.1-alpha",
                    "Строки в чате о банах, отстранениях (с длительностью) и удалённых сообщениях - для всех зрителей\n"
                            + "Кнопка отражения видео по горизонтали в плеере (live и VOD)\n"
                            + "«Диагностика» > «Запись подвисаний интерфейса»: лог для отчётов о тормозах\n"
                            + "Превью стримов в «Отслеживаемом» обновляются: по pull-to-refresh и не реже раза в минуту",
                    "Chat lines about bans, timeouts (with the length) and deleted messages for every viewer\n"
                            + "Mirror video (horizontal flip) button in the player (live and VOD)\n"
                            + "Diagnostics > Log UI stalls: a log file for lag reports\n"
                            + "Live stream previews on Following refresh: on pull-to-refresh and at least once a minute"},
            {"0.2.0-alpha",
                    "Настройки перестроены: разделы «Реклама и прокси», «Исправления», «Диагностика», «Резервная копия»; всё новое отмечено NEW\n"
                            + "Шапка чата - один выбор: показывать, без кнопки «Сделать подарок», скрывать в вертикальном, в полноэкранном или везде\n"
                            + "VAFT: нет фриза, когда часы резервного потока отстают; поток другой сессии встаёт без шва; больше признаков рекламы; HEVC-стримы\n"
                            + "Плашка «Реклама блокируется» на видео и подробный лог блокировки рекламы в файл\n"
                            + "Если прокси трансляций не отвечает, стрим открывается напрямую с Twitch\n"
                            + "Чат: метки времени, значки FFZ/Chatterino/DankChat/Chatsen/Homies, раскраска ников RTE, формат ника\n"
                            + "Удалённые сообщения сразу текстом: зачёркнутые, серые или обычные\n"
                            + "Упоминания: свой цвет подсветки, длительность вибрации, подсветка по своим словам и никам\n"
                            + "Чат не очищается по /clear модератора, чёрный список слов и пользователей, скрытие служебных сообщений\n"
                            + "Закреплённые сообщения: скрывать сразу или через 30 с; скрытие платных закреплённых сообщений\n"
                            + "Строка о рейде для пришедших с рейдом, мод-логи для модераторов\n"
                            + "Плеер: статистика (качество, битрейт, fps, буфер), задержка в поле ввода чата, обычная задержка\n"
                            + "VOD: смещение чата, шаг перемотки, без автоплея следующего видео\n"
                            + "Звук: усиление, бас, верхние частоты, разборчивость голоса, лимитер\n"
                            + "Таймер сна может ставить на паузу вместо закрытия\n"
                            + "Пикер: отправка и ввод при открытом пикере, Backspace удаляет эмоут целиком, избранное с эмоутами Twitch и по каналам\n"
                            + "Эмоуты: карточка с автором и ссылкой, «Часто используется» для эмоутов мода, качество, BTTV в WEBP, Homies\n"
                            + "Без предупреждения о ссылках; скрытие Follow/Subscribe, «Контент для взрослых», расширений, «Обзора», ввода One Chat, кнопки ⋮\n"
                            + "Исправлен сдвиг видео и чёрная полоса на VOD после смены ширины чата; скрытие тоста смены режима чата\n"
                            + "Исправлен вход «This app version/OS is not currently supported» (Play Integrity)\n"
                            + "Резервная копия настроек: сохранение в файл и загрузка",
                    "Settings regrouped: Ads and proxy, Fixes, Diagnostics, Backup pages; everything new is marked NEW\n"
                            + "Chat header is one choice: show, without Gift a Sub, hide in portrait, in fullscreen or everywhere\n"
                            + "VAFT: no freeze when the backup stream's clock lags; another session's stream joins without a seam; more ad markers; HEVC streams\n"
                            + "\"Blocking ads\" label on the video and a detailed ad-blocking log file\n"
                            + "If the stream proxy doesn't answer, the stream opens straight from Twitch\n"
                            + "Chat: timestamps, FFZ/Chatterino/DankChat/Chatsen/Homies badges, RTE nickname paints, nickname format\n"
                            + "Deleted messages shown as text right away: struck through, grey or plain\n"
                            + "Mentions: highlight colour, vibration length, highlight for your own words and nicknames\n"
                            + "Chat survives a moderator's /clear, word and user blacklist, hide service messages\n"
                            + "Pinned messages: hide at once or after 30 s; hide pinned cheers\n"
                            + "Raid line for viewers arriving with a raid, mod logs for moderators\n"
                            + "Player: stats (quality, bitrate, fps, buffer), latency in the chat input, normal latency\n"
                            + "VOD: chat offset, seek step, no autoplay of the next video\n"
                            + "Audio: gain, bass, treble, voice clarity, limiter\n"
                            + "The sleep timer can pause instead of closing the app\n"
                            + "Picker: send and type with the picker open, Backspace removes a whole emote, favorites with Twitch emotes and per channel\n"
                            + "Emotes: card with uploader and link, Frequently Used for mod emotes, quality, BTTV as WEBP, Homies\n"
                            + "No link warning; hide Follow/Subscribe, Mature content, extensions, Browse, One Chat input, the chat ⋮ button\n"
                            + "Fixed the shifted video and black band on VODs after resizing the chat; hide the chat mode toast\n"
                            + "Fixed the \"This app version/OS is not currently supported\" login error (Play Integrity)\n"
                            + "Settings backup: save to a file and restore"},
            {"0.1.4-alpha",
                    "Скрытие полосы над чатом с кнопкой «Подписаться» в вертикальном режиме",
                    "Hide the bar with the Subscribe button above chat in portrait"},
            {"0.1.3-alpha",
                    "Избранные эмоуты - в самом верху пикера и появляются без перезапуска приложения\n"
                            + "«Копировать и отправить» закрывает меню и сразу отправляет сообщение",
                    "Favorite emotes sit at the very top of the picker and show up without restarting the app\n"
                            + "\"Copy and send\" closes the menu and sends the message right away"},
            {"0.1.2-alpha",
                    "Подсветка и вибрация при упоминании через @ снова работают (сломались в 0.1.0)\n"
                            + "VAFT с низкой задержкой: картинка больше не замирает (при идущем звуке) при переключении на резервный поток и после вырезанной рекламы\n"
                            + "Скрытие кнопки «Сделать подарок» над чатом\n"
                            + "Размер эмоутов 7TV/BTTV/FFZ в чате\n"
                            + "Избранные эмоуты 7TV/BTTV/FFZ наверху пикера: долгое нажатие добавляет или убирает\n"
                            + "«Копировать и отправить» в меню сообщения по долгому нажатию\n"
                            + "У раскрытого удалённого сообщения снова видны превью ссылок и эмоуты",
                    "@mention highlight and vibration work again (broken since 0.1.0)\n"
                            + "VAFT with low latency: the picture no longer freezes (with the audio going on) on a switch to a backup stream and after stripped ads\n"
                            + "Hide the Gift a Sub button above chat\n"
                            + "7TV/BTTV/FFZ emote size in chat\n"
                            + "Favorite 7TV/BTTV/FFZ emotes on top of the picker: a long press adds or removes one\n"
                            + "\"Copy and send\" in the message long-press menu\n"
                            + "A revealed deleted message shows its link previews and emotes again"},
            {"0.1.1-alpha",
                    "Низкая задержка трансляции с VAFT: плеер снова узнаёт поток Twitch, нет ложной «рекламы» после смены источника и повтора ~30 с на каждое переключение на резервный поток и обратно\n"
                            + "Задержка трансляции на плеере\n"
                            + "Качество по умолчанию больше не сбрасывается на «Авто», а меню качества в плеере отмечает то, что реально играет\n"
                            + "Ширина чата сбоку не прыгает при показе кнопок плеера\n"
                            + "Скрытие кнопок Cast, «Поделиться», клипа, Bits и лидербордов снова работает; «Создать» и «Активность» скрываются без пустого места\n"
                            + "Предложения Turbo скрываются и в ленте («Попробуйте без рекламы»), и в «Отслеживаемом»\n"
                            + "Жесты плеера не срабатывают сквозь настройки\n"
                            + "Скрытие шапки и поля ввода чата в полноэкранном режиме; на время набора там чат шире и над клавиатурой\n"
                            + "Размер текста сообщений чата\n"
                            + "Курсор в поле ввода снова проходит через картинки эмоутов\n"
                            + "Каналы всегда открываются в классическом театре: переключатель нового театра на React Native убран (патчи мода в нём не работают)",
                    "Low stream latency with VAFT: the player recognises the Twitch stream again, no false \"ad break\" after a source switch and no ~30 s replay on each switch to a backup stream and back\n"
                            + "Stream latency on the player\n"
                            + "The default quality no longer falls back to Auto, and the player's quality menu marks what actually plays\n"
                            + "The side chat no longer jumps in width when the player controls show\n"
                            + "Hiding Cast, Share, clip, Bits and leaderboards works again; Create and Activity hide without leaving a gap\n"
                            + "Turbo offers hide in the feed (\"Try ad-free\") and on Following too\n"
                            + "Player gestures no longer fire through the settings sheet\n"
                            + "Hide the chat header and input in fullscreen; while typing there the chat is wider and above the keyboard\n"
                            + "Chat message text size\n"
                            + "The cursor in the chat input moves past emote images again\n"
                            + "Channels always open in the classic theatre: the React Native theatre switch is gone (mod patches don't work there)"},
            {"0.1.0-alpha",
                    "Обновление на Twitch 31.8.0\n"
                            + "Блокировка рекламы в потоке (VAFT) прямо на устройстве: резервный поток или вырезание рекламы, выбор типа плеера\n"
                            + "Push-уведомления в пересобранном приложении (экспериментально) и статус FCM в настройках\n"
                            + "Превью картинок по ссылкам: режимы, размер, размытие, увеличение\n"
                            + "Фильтры чата: объявления, подписки, награды за баллы, серии просмотров, нативные GIF\n"
                            + "Скрытие баннеров над чатом (Hype Train, прогнозы, рейды, Shoutout, Drops, подарки, Shared Chat) и кнопок (Cast, клип, поделиться, Bits, лидерборды)\n"
                            + "Display-реклама и headliner в ленте\n"
                            + "Плеер: качество по умолчанию для Wi-Fi и мобильной сети, автоперезагрузка при зависании, жесты яркости и громкости\n"
                            + "Аудиокомпрессор с кнопкой в плеере, ambilight, главы VOD\n"
                            + "Эмоуты 7TV/BTTV/FFZ снова в пикере, скрытие сообщений ботов, вкладок «Активность» и «Создать», блокировка трекеров\n"
                            + "Исправлены модификаторы эмоутов BTTV (w! h! v! z! c! l! r! p! s!) и FFZ (ffzW ffzX ffzY ffzCursed)\n"
                            + "Zero-width эмоуты больше не налезают на никнейм\n"
                            + "Каналы открываются в классическом театре вместо нового на React Native, где не работали эмоуты, значки, кнопки плеера, прокси и VAFT (вернуть новый - в «Интерфейс»)\n"
                            + "Вкладка «Отслеживаемое» по умолчанию на новой главной и автодополнение эмоутов 7TV/BTTV/FFZ в поле ввода\n"
                            + "Прокси трансляций и анлок качества снова работают в Twitch 31.x\n"
                            + "Значки RTE снова видны в чате (31.x хранит id отправителя иначе)\n"
                            + "Новый экран настроек мода вместо цепочки диалогов\n"
                            + "Подсветка первого сообщения зрителя и гигантские эмоуты за награды FFZ:GE\n"
                            + "Удалённые сообщения снова раскрываются по нажатию\n"
                            + "VAFT: правильная нумерация сегментов и разрывы при вырезании рекламы (меньше зависаний после рекламы)\n"
                            + "Скрытие предложений Turbo и баннеров скидок на подписку, картинки эмоутов в поле ввода\n"
                            + "Перезапущенный стрим сразу играет новый поток (Twitch держал старый мастер-плейлист до 5 минут)\n"
                            + "Эмоуты 7TV/BTTV/FFZ в сообщениях с наградами за баллы\n"
                            + "История изменений в «О моде»",
                    "Updated to Twitch 31.8.0\n"
                            + "On-device in-stream ad blocking (VAFT): backup stream or ad stripping, player type choice\n"
                            + "Push notifications in the re-signed app (experimental) and FCM status in settings\n"
                            + "RTE-style link image previews: modes, size, blur, enlarge\n"
                            + "Chat filters: announcements, sub notices, channel points redemptions, watch streaks, native GIFs\n"
                            + "Hide banners above chat (Hype Train, predictions, raids, shoutouts, Drops, gifts, Shared Chat) and buttons (Cast, clip, share, Bits, leaderboards)\n"
                            + "Display ads and the Following headliner\n"
                            + "Player: default quality for Wi-Fi and cellular, auto-reload when stuck, brightness and volume gestures\n"
                            + "Audio compressor with a player button, ambilight, VOD chapters\n"
                            + "7TV/BTTV/FFZ emotes back in the picker, hide bot messages, the Activity and Create tabs, tracker blocking\n"
                            + "Fixed BTTV (w! h! v! z! c! l! r! p! s!) and FFZ (ffzW ffzX ffzY ffzCursed) emote modifiers\n"
                            + "Zero-width emotes no longer overlap the username\n"
                            + "Channels open in the classic theatre instead of the new React Native one, where emotes, badges, player buttons, proxies and VAFT didn't work (the new one can be restored under Interface)\n"
                            + "Following tab by default on the new home screen and 7TV/BTTV/FFZ emote autocomplete in the chat input\n"
                            + "Stream proxies and quality unlock work again on Twitch 31.x\n"
                            + "RTE badges show in chat again (31.x stores the sender id differently)\n"
                            + "New mod settings screen instead of a chain of dialogs\n"
                            + "First-message highlight and giant emotes for FFZ:GE rewards\n"
                            + "Deleted messages reveal on tap again\n"
                            + "VAFT: correct segment numbering and discontinuities when stripping ads (fewer stalls after ads)\n"
                            + "Hide Turbo offers and subscription discount banners, emote images in the chat input\n"
                            + "A restarted stream plays the new broadcast right away (Twitch reused the old master playlist for up to 5 minutes)\n"
                            + "7TV/BTTV/FFZ emotes in channel-points reward messages\n"
                            + "Changelog in \"About\""},
            {"0.0.13-alpha",
                    "Прокси эмоутов: сначала ext.rte\n"
                            + "Исправлен краш рендера эмоутов на Android 10/11\n"
                            + "Исправлены стили и краши спанов после пересборки",
                    "Emote proxy: ext.rte first\n"
                            + "Fixed emote rendering crash on Android 10/11\n"
                            + "Fixed span styles and crashes after rebuild"},
            {"0.0.12-alpha",
                    "Исправлены тормоза плеера с разделителем чата\n"
                            + "Исправлены ошибки PiP",
                    "Fixed slow player with the chat divider\n"
                            + "Fixed PiP errors"},
            {"0.0.11-alpha",
                    "Разделитель плеер/чат в театральном режиме\n"
                            + "Таймер сна\n"
                            + "Кнопка перезагрузки плеера\n"
                            + "Значки RTE в чате",
                    "Player/chat divider in theatre mode\n"
                            + "Sleep timer\n"
                            + "Player reload button\n"
                            + "RTE chat badges"},
            {"0.0.10-alpha",
                    "Отчёты о сбоях (Bugsnag)",
                    "Crash reporting (Bugsnag)"},
            {"0.0.9-alpha",
                    "Перевод настроек\n"
                            + "Вкладка «Отслеживаемые» по умолчанию\n"
                            + "Автосбор бонусных баллов канала\n"
                            + "Показ удалённых сообщений\n"
                            + "Фиксированная прокрутка чата и анимация новых сообщений\n"
                            + "Подсветка и вибрация при упоминании\n"
                            + "Карточка эмоута по нажатию\n"
                            + "Автодополнение без двоеточия\n"
                            + "Исправлены прокси качества и VOD",
                    "Translated settings\n"
                            + "Following tab by default\n"
                            + "Auto-claim bonus channel points\n"
                            + "Show deleted messages\n"
                            + "Sticky chat scroll and animated new messages\n"
                            + "Mention highlight and vibration\n"
                            + "Emote info card on tap\n"
                            + "Autocomplete without a colon\n"
                            + "Fixed quality proxies and VODs"},
            {"0.0.8-alpha",
                    "Zero-width эмоуты\n"
                            + "Управление кэшем эмоутов\n"
                            + "Исправлен сброс позиции VOD после рекламы\n"
                            + "Плеер под вырез камеры в альбомной ориентации",
                    "Zero-width emotes\n"
                            + "Emote cache management\n"
                            + "Fixed VOD position reset after an ad\n"
                            + "Player under the camera cutout in landscape"},
            {"0.0.7-alpha",
                    "Первый релиз: эмоуты 7TV/BTTV/FFZ в чате, пикере и автодополнении, прокси для трансляций",
                    "First release: 7TV/BTTV/FFZ emotes in chat, picker and autocomplete, stream proxies"},
    };

    private Changelog() {
    }

    /** @return the changelog as HTML for {@code Html.fromHtml}. */
    public static String html() {
        StringBuilder sb = new StringBuilder();
        for (String[] entry : ENTRIES) {
            sb.append("<br>");
            entry(sb, entry[0], Strings.pick(entry[1], entry[2]), entry[0].equals(BuildInfo.VERSION_NAME));
            sb.append("<br>");
        }
        return sb.toString();
    }

    /** A version in bold and its items, one per line, as bullets; the update dialog shows them the same way. */
    static void entry(StringBuilder sb, String version, String items, boolean isNew) {
        sb.append("<b>").append(TextUtils.htmlEncode(version)).append("</b>");
        if (isNew) {
            sb.append(" <b><font color=\"#9147FF\">NEW</font></b>");
        }
        for (String item : items.split("\n")) {
            if (!item.trim().isEmpty()) { // a version can go out with nothing to tell
                sb.append("<br>• ").append(TextUtils.htmlEncode(item));
            }
        }
    }
}
