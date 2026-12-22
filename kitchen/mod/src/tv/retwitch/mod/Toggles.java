package tv.retwitch.mod;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Simple on/off feature switches shown as checkbox groups in the SvagaMod
 * menu (the settings screen). Switches default to off, except bug fixes
 * ({@code defaultOn}). Read from injected hooks via {@link #on}, which never throws.
 */
public final class Toggles {

    private static final String PREFS_NAME = "retwitch_toggles";

    /** One switch: preference key, Russian/English label, restart needed. */
    public static final class Toggle {
        final String key;
        final String ru;
        final String en;
        final boolean restart;
        /** Bug fixes default on; features off. */
        final boolean defaultOn;
        /** Added in the current {@link BuildInfo#VERSION_NAME}: shown with a NEW badge. */
        boolean isNew;
        /** {@link SettingsPreview} scene and flag showing what the switch changes; 0 if there's nothing to draw. */
        int scene;
        long focus;
        private String aboutRu;
        private String aboutEn;
        private String noteRu;
        private String noteEn;
        private String beforeRu;
        private String beforeEn;
        private String afterRu;
        private String afterEn;

        Toggle(String key, String ru, String en, boolean restart) {
            this(key, ru, en, restart, false);
        }

        Toggle(String key, String ru, String en, boolean restart, boolean defaultOn) {
            this.key = key;
            this.ru = ru;
            this.en = en;
            this.restart = restart;
            this.defaultOn = defaultOn;
        }

        /** Version the switch was added in; NEW only while that is the running version. */
        Toggle asNew(String version) {
            isNew = BuildInfo.VERSION_NAME.equals(version);
            return this;
        }

        /** One line under the title: what the switch does, in plain words. */
        Toggle about(String ru, String en) {
            aboutRu = ru;
            aboutEn = en;
            return this;
        }

        Toggle look(int scene, long focus) {
            this.scene = scene;
            this.focus = focus;
            return this;
        }

        /** What changes for the viewer, for switches with nothing to draw. */
        Toggle compare(String beforeRu, String afterRu, String beforeEn, String afterEn) {
            this.beforeRu = beforeRu;
            this.afterRu = afterRu;
            this.beforeEn = beforeEn;
            this.afterEn = afterEn;
            return this;
        }

        /** A longer explanation, unfolded on demand. */
        Toggle note(String ru, String en) {
            noteRu = ru;
            noteEn = en;
            return this;
        }

        String label() {
            return Strings.pick(ru, en);
        }

        String about() {
            return aboutRu == null ? null : Strings.pick(aboutRu, aboutEn);
        }

        String note() {
            return noteRu == null ? null : Strings.pick(noteRu, noteEn);
        }

        String before() {
            return beforeRu == null ? null : Strings.pick(beforeRu, beforeEn);
        }

        String after() {
            return afterRu == null ? null : Strings.pick(afterRu, afterEn);
        }
    }

    public static final Toggle HIDE_NATIVE_GIFS = new Toggle("hide_native_gifs", "GIF-сообщения", "GIF messages", false)
            .about("Вместо анимации только подпись",
                    "Just the caption instead of the animation")
            .look(SettingsPreview.CHAT, SettingsPreview.C_GIFS);

    public static final Toggle HIDE_ANNOUNCEMENTS = new Toggle("hide_announcements", "Объявления", "Announcements", false)
            .about("Цветные сообщения стримера и модераторов",
                    "Coloured messages from the streamer and mods")
            .look(SettingsPreview.CHAT, SettingsPreview.C_ANNOUNCE);
    public static final Toggle HIDE_SUB_NOTICES = new Toggle("hide_sub_notices", "Подписки и подарки", "Subs and gifts", false)
            .about("Сообщения о новых и подаренных подписках",
                    "Notices about new and gifted subs")
            .look(SettingsPreview.CHAT, SettingsPreview.C_SUBS);
    public static final Toggle HIDE_REDEMPTIONS = new Toggle("hide_redemptions", "Награды за баллы", "Point redemptions", false)
            .about("Сообщения о наградах за баллы канала",
                    "Notices about channel point rewards")
            .look(SettingsPreview.CHAT, SettingsPreview.C_REDEEM);
    public static final Toggle HIDE_MILESTONES = new Toggle("hide_milestones", "Серии просмотров", "Watch streaks", false)
            .about("Сообщения «смотрю N стримов подряд»",
                    "\"Watched N streams in a row\" notices")
            .look(SettingsPreview.CHAT, SettingsPreview.C_STREAK);
    public static final Toggle HIDE_NOTICE_STRIPE = new Toggle("hide_notice_stripe", "Полоска у уведомлений чата", "Chat notice stripe", true)
            .about("Скрыть полоску слева у наград за баллы, серий просмотров и других уведомлений",
                    "Hide the stripe beside point rewards, watch streaks and other chat notices")
            .compare("Полоска рядом с сообщением", "Только сообщение", "Stripe beside the message", "Message only")
            .asNew("0.5.50-beta");
    public static final Toggle HIDE_SERVICE_MESSAGES = new Toggle("hide_service_messages", "Служебные сообщения", "Service messages", false)
            .about("Подключение, приветствие, смена режима чата",
                    "Connecting, welcome, chat mode changes")
            .look(SettingsPreview.CHAT, SettingsPreview.C_SERVICE);

    public static final Toggle NO_MANIFEST_CACHE = new Toggle("no_manifest_cache", "Всегда свежий поток", "Always a fresh stream", false, true)
            .about("Перезапущенный стрим играет сразу",
                    "A restarted stream plays right away")
            .compare("После перезапуска стрима плеер до 5 минут цепляется за старую трансляцию и ничего не показывает",
                    "Плеер сразу запрашивает новую трансляцию",
                    "After a stream restarts, the player clings to the old broadcast for up to 5 minutes and shows nothing",
                    "The player asks for the new broadcast right away");

    /** Bug fix: RN preview images were cached by their never-changing URL forever (RnLivePreviewsPatch). */
    /** Bug fix: with a large font the home tab row scrolls, and Twitch's underline kept the unscrolled place (retwitch-rn.js). */
    public static final Toggle FEED_TAB_INDICATOR = new Toggle("feed_tab_indicator", "Полоска под вкладками главной", "Home tab underline", true, true)
            .about("«Отслеживаемое», «В эфире», «Клипы» с крупным шрифтом",
                    "Following, Live and Clips with a large font")
            .compare("Полоска уезжает вправо от выбранной вкладки",
                    "Полоска под выбранной вкладкой",
                    "The underline sits to the right of the selected tab",
                    "The underline sits under the selected tab")
            .note("Если прокрутить строку вкладок пальцем, полоска встанет на место после смены вкладки.",
                    "If the tab row is scrolled by hand, the underline catches up on the next tab change.")
            .asNew("0.5.14-beta");

    public static final Toggle FRESH_RN_PREVIEWS = new Toggle("fresh_rn_previews", "Свежие превью трансляций", "Fresh stream previews", false, true)
            .about("Превью в «Отслеживаемом» обновляются раз в 2 минуты",
                    "Previews in Following refresh every 2 minutes")
            .compare("Карточка стрима показывает старый кадр, пока не перезапустишь приложение",
                    "Кадр обновляется сам и при оттяжке списка вниз",
                    "A stream card shows an old frame until the app restarts",
                    "The frame refreshes on its own and on pull to refresh");
    /** Bug fix: the RN Following tab asks for followed categories without a limit (RnFollowingHook.withAllCategories). */
    public static final Toggle ALL_FOLLOWED_CATEGORIES = new Toggle("all_followed_categories", "Все отслеживаемые категории", "All followed categories", true, true)
            .about("В «Отслеживаемом» полный список, а не первые 10",
                    "Following shows the full list, not just the first 10")
            .compare("10 категорий, на которые вы подписались раньше всего",
                    "Все категории, до 100",
                    "The 10 categories you followed first",
                    "All categories, up to 100")
            .asNew("0.5.3-beta");

    public static final Toggle AUTO_RELOAD = new Toggle("auto_reload", "Перезапуск при зависании", "Restart when stuck", false)
            .about("Если стрим слишком долго грузится; сколько ждать - ниже",
                    "If a stream buffers for too long; how long to wait is below")
            .compare("Стрим висит на загрузке, пока не перезайдёшь",
                    "Плеер перезагружается сам",
                    "A stream hangs on loading until you reopen it",
                    "The player reloads by itself")
            .note("Только что открытый стрим ждёт не меньше 10 с: первая загрузка дольше.",
                    "A stream you just opened gets at least 10 s: the first load takes longer.");
    /** LiveScreenOn: the theatre lets the screen go once nothing has played for 30 s (PR #50). */
    public static final Toggle SCREEN_OFF_STALLED = new Toggle("screen_off_stalled",
            "Экран гаснет при зависании", "Screen turns off when stuck", false)
            .about("Если стрим грузится дольше 30 секунд", "If a stream has been loading for over 30 seconds")
            .compare("Зависший стрим держит экран включённым", "Экран гаснет по тайм-ауту Android",
                    "A stuck stream keeps the screen on", "The screen turns off on the Android timeout")
            .note("Когда стрим оживёт, экран сам не включится. Перезапуск плеера время не сбрасывает.",
                    "When the stream recovers, the screen won't turn back on by itself. A player restart doesn't reset the time.")
            .asNew("0.5.38-beta");
    public static final Toggle KEEP_PLAYING_ON_FOCUS_LOSS = new Toggle("keep_playing_on_focus_loss",
            "Не прерывать видео", "Keep video playing", false)
            .about("Не ставить видео на паузу, когда другое приложение включает звук",
                    "Do not pause the video when another app starts playing audio")
            .compare("Другое приложение включает звук - видео на паузе", "Видео продолжает идти",
                    "Another app starts audio and the video pauses", "The video keeps playing")
            .note("Android может приглушить или отключить звук. Звонки и системные ограничения остаются.",
                    "Android may lower or mute the audio. Calls and system restrictions still apply.")
            .asNew("0.5.53-beta");
    public static final Toggle REMEMBER_MINI_SIZE = new Toggle("remember_mini_size",
            "Запоминать размер мини-плеера", "Remember mini player size", false)
            .about("Выбранный размер сохраняется после перезапуска и в резервной копии",
                    "Keep the selected size after restarting and in settings backups")
            .compare("Размер хранит только Twitch", "SvagaMod сохраняет размер, выбранный щипком или в настройках",
                    "Only Twitch remembers the size", "SvagaMod saves the size chosen with a pinch or in settings")
            .note("Только мини-плеер внутри приложения, не системная картинка в картинке.",
                    "Only the mini player inside the app, not the system picture-in-picture window.")
            .asNew("0.5.53-beta");
    public static final Toggle NORMAL_LATENCY = new Toggle("normal_latency", "Обычная задержка", "Normal latency", false)
            .about("Стабильнее на слабой сети, но стрим на несколько секунд позже",
                    "Steadier on a weak connection, a few seconds later")
            .compare("Стрим почти вровень с чатом, на слабой сети бывает буферизация",
                    "Реже буферизует, но всё происходит на несколько секунд позже",
                    "Stream nearly level with chat, may buffer on a weak connection",
                    "Buffers less, but everything happens a few seconds later")
            .note("Эта настройка сильнее исправления «Низкая задержка без рекламы»: с ней стримы всегда идут с обычной задержкой.",
                    "This overrides the \"Low latency with ad blocking\" fix: with it, streams always play at normal latency.");
    public static final Toggle DANMAKU = new Toggle("danmaku", "Данмаку", "Danmaku", false)
            .about("Сообщения чата летят поверх видео в полном экране",
                    "Chat messages fly over the video in fullscreen").asNew("0.4.18-alpha");
    public static final Toggle DANMAKU_NICKS = new Toggle("danmaku_nicks", "Показывать ники", "Show nicks", false, true)
            .about("Ник цветом зрителя перед сообщением",
                    "The nick in the viewer's colour before the message").asNew("0.4.18-alpha");
    public static final Toggle PRIVATE_VIEWING = new Toggle("private_viewing", "Приватный просмотр", "Private viewing", true)
            .about("Чат и действия аккаунта доступны. Просмотр не обновляет позицию в «Продолжить просмотр»",
                    "Chat and account actions stay available. Watching does not update your Continue Watching position")
            .compare("Позиция сохраняется", "Позиция остаётся прежней", "Position saved", "Position stays unchanged")
            .note("Плеер запрашивает доступ как гость и пропускает события просмотра. Закрытые записи и качество для подписчиков могут быть недоступны, а Drops могут не засчитываться. Twitch может учитывать другие сигналы в рекомендациях.",
                    "The player requests guest access and skips viewing events. Subscriber-only videos or qualities may be unavailable and Drops may not count. Twitch may use other signals for recommendations.")
            .asNew("0.5.43-beta");
    public static final Toggle WATCH_LOGGED_OUT = new Toggle("watch_logged_out", "Без аккаунта", "No account", true)
            .about("Смотреть, не входя в Twitch. До 1080p, функции аккаунта недоступны",
                    "Watch without signing in. Up to 1080p, no account features")
            .compare("При запуске только экран входа",
                    "На экране входа кнопка «продолжить без аккаунта»",
                    "Only the login screen at launch",
                    "The login screen has a \"continue without an account\" button").asNew("0.4.18-alpha");
    public static final Toggle BAN_BYPASS = new Toggle("ban_bypass", "Если вас забанили на канале", "If you're banned on a channel", false)
            .about("Показывает чат и запускает стрим без привязки к аккаунту",
                    "Shows the chat and starts the stream not tied to your account")
            .compare("Плашка закрывает чат, а если канал запретил просмотр, стрим не играет",
                    "Чат виден под плашкой, стрим идёт анонимно",
                    "A notice covers the chat, and the stream won't play if the channel forbids it",
                    "The chat shows under the notice, the stream plays anonymously").asNew("0.4.18-alpha");
    public static final Toggle VOD_START_BEGINNING = new Toggle("vod_start_beginning", "Растущий VOD с начала",
            "Growing VODs from the start", false)
            .about("Непросмотренный архив открывается с начала, и перемотка к 0:00 возвращает туда же",
                    "Unwatched archives open at the beginning, and seeking to 0:00 returns there")
            .compare("Запись открывается или перематывается к прямому эфиру", "Запись начинается с 0:00",
                    "The recording opens or seeks near the live edge", "The recording starts at 0:00")
            .note("Сохранённое место просмотра и время в ссылке не меняются",
                    "Saved viewing positions and timestamps in links are unchanged")
            .asNew("0.5.57-beta");
    public static final Toggle NO_AUTOPLAY = new Toggle("no_autoplay", "Без автозапуска следующего", "No autoplay", false)
            .about("Не запускать следующую запись или клип после обратного отсчёта",
                    "Don't start the next VOD or clip after the countdown")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_UP_NEXT);
    /** Issue #49: the "Up next" card's Cancel is pressed as soon as it shows (PlayerHook.onUpNextCountdown). */
    public static final Toggle SKIP_UP_NEXT = new Toggle("skip_up_next", "Без экрана «Далее»", "No \"Up next\" screen", false)
            .about("В конце записи сразу кнопка повтора, без карточки следующего видео",
                    "At the end of a VOD the replay button right away, no card for the next video")
            .compare("В конце видео карточка «Далее» с кнопкой «Отмена»", "Карточка закрывается сама, ничего не запускается",
                    "An \"Up next\" card with Cancel at the end of a video", "The card closes by itself, nothing starts")
            .asNew("0.5.38-beta");
    public static final Toggle VOD_CATEGORY_FILTER = new Toggle("vod_category_filter", "Фильтр по категории", "Category filter", false)
            .about("Кнопка над видео на странице канала",
                    "A button above a channel's videos")
            .look(SettingsPreview.VODS, SettingsPreview.V_FILTER).asNew("0.4.2-alpha");
    public static final Toggle VOD_ABSOLUTE_DATES = new Toggle("vod_absolute_dates", "Точные даты", "Exact dates", false)
            .about("Дата и время вместо «1 нед. назад»",
                    "Date and time instead of \"1 week ago\"")
            .look(SettingsPreview.VODS, SettingsPreview.V_DATES).asNew("0.4.2-alpha");
    public static final Toggle PLAYER_GESTURES = new Toggle("player_gestures", "Яркость и громкость", "Brightness and volume", false)
            .about("Свайп у левого и правого края в полном экране",
                    "Swipe along the left and right edges in fullscreen")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_GESTURES);
    public static final Toggle FIX_PORTRAIT_ZOOM = new Toggle("fix_portrait_zoom", "Масштаб видео в портрете", "Portrait video zoom", false, true)
            .about("Разведите два пальца на видео, чтобы приблизить его, или сведите, чтобы уменьшить",
                    "Spread two fingers on the video to zoom in, or pinch them together to zoom out")
            .compare("Масштаб меняется на небольшой шаг", "Видео приближается вслед за пальцами",
                    "Zoom changes by a small step", "The video zooms with your fingers").asNew("0.5.51-beta");
    public static final Toggle PLAYER_SWIPE_FULLSCREEN = new Toggle("player_swipe_fullscreen", "Свайп в полный экран", "Swipe to fullscreen", false)
            .about("Вверх по плееру - развернуть, вниз по центру - выйти",
                    "Up on the player to enter, down in the middle to leave")
            .compare("В полный экран только кнопкой или поворотом телефона",
                    "Свайп вверх по плееру разворачивает его, вниз по центру возвращает обратно",
                    "Fullscreen takes the button or turning the phone",
                    "A swipe up on the player goes fullscreen, a swipe down in the middle comes back")
            .asNew("0.4.18-alpha");
    public static final Toggle PLAYER_GESTURES_VERTICAL = new Toggle("player_gestures_vertical", "Жесты в «Вертикальном виде»", "Gestures in Vertical view", false)
            .about("Те же жесты на вертикальных стримах",
                    "The same on portrait streams")
            .compare("На вертикальном стриме свайпы ничего не делают",
                    "Яркость и громкость по краям, свайп вниз по центру сворачивает плеер",
                    "Swipes do nothing on a portrait stream",
                    "Brightness and volume at the edges, a swipe down in the middle minimizes the player")
            .asNew("0.3.9-alpha");
    /** Issue #15: the minimized theatre is closed with its own ✕ (UiHider, minimized_overlay_close). */
    public static final Toggle NO_MINI_PLAYER = new Toggle("no_mini_player", "Без мини-плеера", "No mini player", false)
            .about("Свернуть плеер - значит закрыть его", "Minimizing the player closes it")
            .compare("Свёрнутый плеер остаётся маленьким окном поверх приложения",
                    "Вместо мини-плеера плеер закрывается",
                    "A minimized player stays as a small window over the app",
                    "The player closes instead of shrinking")
            .note("Twitch сворачивает плеер и сам, например когда из плеера открывают страницу канала: тогда он тоже закроется",
                    "Twitch also minimizes the player by itself, e.g. when you open the channel page from it: it closes then too")
            .asNew("0.5.31-beta");
    /** Issue #16: Twitch's drag moves the mini player freely on X and snaps it to a side on release (PlayerGestures). */
    public static final Toggle MINI_PLAYER_SWIPE_CLOSE = new Toggle("mini_player_swipe_close", "Смахнуть мини-плеер", "Swipe away the mini player", false)
            .about("Утащить мини-плеер за край экрана - закрыть его", "Drag the mini player past the screen's edge to close it")
            .compare("Мини-плеер закрывается только крестиком, свайп переносит его к другому краю",
                    "Мини-плеер, утащенный на треть за левый или правый край, закрывается",
                    "The mini player closes only with its ✕, a swipe moves it to the other side",
                    "A mini player dragged a third of the way past the left or right edge closes")
            .asNew("0.5.31-beta");

    public static final Toggle COMPRESSOR_BUTTON = new Toggle("compressor_button", "Кнопка компрессора", "Compressor button", false)
            .about("Выравнивает тихое и громкое, включается прямо в плеере. Android 9+",
                    "Evens out quiet and loud, toggled right in the player. Android 9+")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_COMPRESSOR)
            .note("Долгое нажатие на кнопку открывает панель звука: компрессор и фильтры меняются прямо во время стрима",
                    "A long press on the button opens the audio panel: the compressor and the filters change while the stream plays");
    public static final Toggle AUDIO_FILTERS = new Toggle("audio_filters", "Фильтры звука", "Audio filters", false)
            .about("Усиление, басы, верхние частоты, голос, лимитер. Android 9+",
                    "Boost, bass, treble, voice, limiter. Android 9+").asNew("0.4.6-alpha");

    /** Player group in the menu. */
    public static final Toggle AMBILIGHT = new Toggle("ambilight", "Ambilight", "Ambilight", false)
            .about("Поля вокруг видео светятся его цветами, в плеере появляется кнопка",
                    "The bars around the video glow with its colours, with a button in the player")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_AMBILIGHT);

    public static final Toggle VOD_DETAILS_OVER_CHAT = new Toggle("vod_details_over_chat",
            "Описание поверх повтора чата", "Show video details over chat replay", false)
            .about("При нажатии на видео описание плавно появляется над сообщениями и исчезает без сдвига чата",
                    "Video details fade over the messages when you tap the player. Chat stays in place")
            .compare("Описание сдвигает чат", "Чат остаётся на месте", "Details resize the chat", "Chat stays in place")
            .note("В записях при вертикальном положении телефона", "For past broadcasts in portrait")
            .asNew("0.5.42-beta");
    public static final Toggle CHAPTERS_BUTTON = new Toggle("chapters_button", "Главы", "Chapters", false)
            .about("Список категорий записи с переходом к нужной",
                    "The VOD's categories, jump to any of them")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_CHAPTERS);
    public static final Toggle DOWNLOAD_BUTTON = new Toggle("download_button", "Скачивание", "Download", false)
            .about("Видео и клипы в Загрузки, папки - ниже",
                    "VODs and clips to Downloads, the folders are below")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_DOWNLOAD).asNew("0.4.0-alpha");
    /** Live recording (LiveRecord, RecordService, RecordSheet). */
    public static final Toggle LIVE_RECORD = new Toggle("live_record", "Запись трансляций", "Stream recording", false)
            .about("Кнопка записи в плеере live: файл в Загрузки/ReTwitch, можно с начала эфира",
                    "A record button in the live player: a file in Downloads/ReTwitch, even from the stream's start")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_RECORD)
            .note("Запись идёт в фоне, пока висит уведомление, и при выключенном экране. Если у канала включены записи "
                            + "трансляций, мод пишет их архив: он отстаёт от эфира на секунды, рекламы в нём нет, качество "
                            + "исходное, а при обрыве сети запись потом догоняет. Без архива пишется сам эфир: реклама "
                            + "вырезается, на её месте и на время без сети будет пропуск. Если запись прервётся, файл всё "
                            + "равно откроется, а в «Записи» её можно продолжить. Файл .ts, его играют VLC, MX Player и "
                            + "плеер мода. Час 1080p - около 2,7 ГБ.",
                    "Recording goes on in the background while its notification is up, and with the screen off. "
                            + "If the channel keeps VODs of its streams, the mod records that archive: seconds behind the "
                            + "stream, with no ads, in the source quality, and after a network drop it catches up. "
                            + "Without one it records the stream itself: ads are cut out, leaving a gap, as does time "
                            + "without network. A recording cut short still opens, and it can go on from Recordings. The "
                            + "file is .ts, VLC, MX Player and the mod's player play it. An hour of 1080p is about 2.7 GB.")
            .asNew("0.5.14-beta");
    public static final Toggle LIVE_RECORD_LABEL = new Toggle("live_record_label", "Метка REC на видео",
            "REC label on the video", false, true)
            .about("Время записи в углу видео, пока кнопки плеера скрыты",
                    "The recording's time in the video's corner while the player's buttons are hidden")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_REC_LABEL).asNew("0.5.14-beta");
    public static final Toggle LIVE_RECORD_ARCHIVE = new Toggle("live_record_archive", "Писать из архива канала",
            "Record from the channel's archive", false, true)
            .about("Без рекламы, в исходном качестве и с начала эфира, если у канала есть записи",
                    "No ads, source quality and from the stream's start, when the channel keeps VODs")
            .compare("Пишется сам эфир: реклама вырезана с пропуском, из РФ часто до 720p",
                    "Архив трансляции: без рекламы, исходное качество, отстаёт от эфира на секунды",
                    "The stream itself: ads cut out with a gap, from Russia often 720p at most",
                    "The stream's archive: no ads, source quality, seconds behind the stream")
            .note("Звук в архиве тот же, что в записи канала на Twitch. Если стример отдаёт в архив отдельную дорожку без "
                            + "музыки (Twitch VOD Track в OBS) или Twitch заглушил кусок за авторские права, в файле будет так же. "
                            + "Нужен звук как в эфире - выключите: запишется сам эфир",
                    "The archive has the same sound as the channel's recording on Twitch. If the streamer sends the archive a "
                            + "separate track without music (Twitch VOD Track in OBS) or Twitch muted a part for copyright, the file "
                            + "has it too. For the sound of the stream itself, turn this off: the stream itself is recorded")
            .asNew("0.5.14-beta");
    /** The chat along with a recording or a VOD download (ChatTape), for RecordPlayer. */
    public static final Toggle LIVE_RECORD_CHAT = new Toggle("live_record_chat", "Записывать чат", "Record the chat",
            false)
            .about("Чат сохраняется вместе с записью и скачанным видео, плеер мода показывает его как в Twitch",
                    "The chat is saved with a recording and a downloaded video, the mod's player shows it as Twitch does")
            .note("У архива канала и VOD это чат повтора Twitch, тот же, что под VOD: он качается вместе с видео. У эфира "
                            + "без архива мод сам подключается к чату канала на время записи. Большой чат - около 4 МБ "
                            + "на час. Смотреть: Записи > запись > «Смотреть с чатом».",
                    "For the channel's archive and a VOD it is Twitch's chat replay, the one under the VOD: it downloads "
                            + "along with the video. For a stream without an archive the mod joins the channel's chat "
                            + "for the recording. A busy chat is about 4 MB an hour. To watch: Recordings > a recording > "
                            + "\"Watch with the chat\".")
            .asNew("0.5.15-beta");
    public static final Toggle VOD_CHAT_SYNC = new Toggle("vod_chat_sync", "Смещение чата", "Chat offset", false)
            .about("Сдвигает чат записи относительно видео, своё для каждой",
                    "Shifts a VOD's chat against the video, per VOD")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_CHAT_SYNC);
    public static final Toggle VOD_UNMUTE = new Toggle("vod_unmute", "Анмут VOD", "Unmute VODs", false)
            .about("Возвращает звук при просмотре и скачивании записей, если оригинал доступен.",
                    "Restore audio when watching or downloading a VOD if the original is available.")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_VOD_UNMUTE)
            .note("Заново откройте запись. Мод проверит заглушённые участки в фоне. Зелёным отмечены доступные оригиналы, красным — остальные.",
                    "Reopen the VOD to check muted sections in the background. Green marks available originals. Other muted sections stay red.");

    public static final Toggle VOD_MUTED_MARKS = new Toggle("vod_muted_marks", "Заглушённые участки VOD", "Muted VOD sections", false)
            .about("Показывает красные участки на шкале даже при выключенном анмуте.",
                    "Mark muted sections in red even when Unmute VODs is off.")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_VOD_MARKS)
            .note("Заново откройте запись. Без анмута мод читает только метки плейлиста и не запрашивает оригиналы. С анмутом доступные участки станут зелёными.",
                    "Reopen the VOD. With unmuting off, only playlist markers are used. With it on, available originals turn green.");

    /** Sub-only VODs without a sub, after TwitchNoSub (SubVodsPatch, ads/SubVods). */
    public static final Toggle SUB_VODS = new Toggle("sub_vods", "Записи для подписчиков", "Sub-only VODs", false)
            .about("Смотреть их без подписки",
                    "Watch them without a sub")
            .look(SettingsPreview.VODS, SettingsPreview.V_SUB).asNew("0.3.8-alpha");

    public static final Toggle MIRROR_BUTTON = new Toggle("mirror_button", "Отражение видео", "Mirror video", false)
            .about("Зеркалит картинку по горизонтали",
                    "Flips the picture horizontally")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_MIRROR);

    public static final Toggle LATENCY_LABEL = new Toggle("latency_label", "Задержка на плеере", "Latency on the player", false)
            .about("Показывается вместе с кнопками",
                    "Shown with the controls")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_LATENCY);
    /** Feedback idea #82. */
    public static final Toggle BATTERY_LABEL = new Toggle("battery_label", "Заряд в полном экране", "Battery in full screen", false)
            .about("Процент батареи на плеере, вместе с кнопками",
                    "The battery percentage on the player, shown with the controls")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_BATTERY)
            .note("Только в горизонтальном режиме: в вертикальном он и так в строке состояния. ⚡ - идёт зарядка.",
                    "Landscape only: in portrait the status bar shows it anyway. ⚡ means it's charging.")
            .asNew("0.5.27-beta");
    public static final Toggle SHOW_CHATTERS_COUNT = new Toggle("show_chatters_count", "Зрители в чате", "Viewers in chat", false)
            .about("В скобках после числа зрителей",
                    "In brackets after the viewer count")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_CHATTERS)
            .note("Число из Twitch, обновляется раз в минуту. Если Twitch его не отдаёт, скобок нет.",
                    "The number comes from Twitch and updates once a minute. If Twitch doesn't give it, there are no brackets.")
            .asNew("0.5.2-beta");
    public static final Toggle LATENCY_HINT = new Toggle("latency_hint", "Задержка в поле ввода", "Latency in the chat input", false)
            .about("Вместо «Отправить сообщение»",
                    "Instead of \"Send a message\"")
            .look(SettingsPreview.INPUT, SettingsPreview.I_LATENCY);
    /** StreamSwitch: ⏮ ⏭ beside the live pause; the mode is PlayerSettings.getStreamArrowsMode. */
    public static final Toggle STREAM_ARROWS = new Toggle("stream_arrows", "Предыдущий и следующий стрим", "Previous and next stream", false)
            .about("Кнопки ⏮ ⏭ у паузы в плеере эфира, как на YouTube",
                    "⏮ ⏭ beside the pause in the live player, as on YouTube")
            .note("«Недавние»: каналы, которые вы открывали, назад и вперёд по истории; кто сейчас не в эфире, пропускается. "
                            + "«Отслеживаемые»: каналы в эфире по кругу, в порядке «Отслеживаемого».",
                    "Recent: the channels you opened, back and forward through the history; anyone offline now is skipped. "
                            + "Followed: the live channels in a loop, in Following's order.")
            .asNew("0.5.18-beta");

    public static final Toggle STATS_BUTTON = new Toggle("stats_button", "Статистика", "Stats", false)
            .about("Качество, битрейт, fps, задержка, буфер, сеть",
                    "Quality, bitrate, fps, latency, buffer, network")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_STATS);

    public static final Toggle HIDE_HYPE_TRAIN = new Toggle("hide_hype_train", "Hype Train", "Hype Train", false)
            .look(SettingsPreview.BANNERS, SettingsPreview.B_HYPE);
    public static final Toggle HIDE_PREDICTIONS = new Toggle("hide_prediction_banner", "Прогнозы", "Predictions", false)
            .about("Скрыть баннеры прогнозов над чатом", "Hide prediction banners above chat")
            .look(SettingsPreview.BANNERS, SettingsPreview.B_POLL).asNew("0.5.52-beta");
    public static final Toggle HIDE_POLLS = new Toggle("hide_poll_banner", "Опросы", "Polls", false)
            .about("Скрыть баннеры голосований над чатом", "Hide poll banners above chat")
            .compare("Над чатом виден опрос", "Баннер опроса скрыт", "Poll above chat", "Poll banner hidden").asNew("0.5.52-beta");
    public static final Toggle HIDE_RAID_BANNER = new Toggle("hide_raid_banner", "Рейды", "Raids", false)
            .look(SettingsPreview.BANNERS, SettingsPreview.B_RAID);
    public static final Toggle HIDE_SHOUTOUT = new Toggle("hide_shoutout", "Shoutout", "Shoutouts", false)
            .about("Рекомендации других каналов",
                    "Recommendations of other channels")
            .look(SettingsPreview.BANNERS, SettingsPreview.B_SHOUTOUT);
    public static final Toggle HIDE_DROPS_BANNER = new Toggle("hide_drops_banner", "Drops", "Drops", false)
            .look(SettingsPreview.BANNERS, SettingsPreview.B_DROPS);
    public static final Toggle HIDE_GIFT_BANNERS = new Toggle("hide_gift_banners", "Подарочные подписки и акции", "Gift subs and promotions", false)
            .look(SettingsPreview.BANNERS, SettingsPreview.B_GIFTS);
    public static final Toggle HIDE_SHARED_CHAT = new Toggle("hide_shared_chat", "Shared Chat и Stream Together", "Shared Chat and Stream Together", false)
            .look(SettingsPreview.BANNERS, SettingsPreview.B_SHARED);
    public static final Toggle HIDE_PINNED_CHEERS = new Toggle("hide_pinned_cheers", "Скрыть платные закрепы", "Hide paid pins", false)
            .about("Серая полоса над сообщениями, даже пустая",
                    "The grey strip above the messages, even when empty")
            .look(SettingsPreview.BANNERS, SettingsPreview.B_PAID_PIN);

    public static final Toggle HIDE_PLAYER_CAST = new Toggle("hide_player_cast", "Cast", "Cast", false)
            .about("Вывод на телевизор",
                    "Send to a TV")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_CAST);
    public static final Toggle HIDE_PLAYER_SHARE = new Toggle("hide_player_share", "Поделиться", "Share", false)
            .look(SettingsPreview.PLAYER, SettingsPreview.P_SHARE);
    public static final Toggle HIDE_PLAYER_CLIP = new Toggle("hide_player_clip", "Клип", "Clip", false)
            .about("Создание клипа",
                    "Create a clip")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_CLIP);
    /** Bottom bar of the landscape player: Full screen and Show chat (chat mode). */
    /** "Vertical view" is Compose: the row of buttons isn't a view, {@code VerticalOverlayPatch} skips it. */
    public static final Toggle HIDE_VERTICAL_BUTTONS = new Toggle("hide_vertical_buttons", "Кнопки сверху", "Buttons on top", false)
            .about("Аватар, отслеживание, подписка, рейтинг",
                    "Avatar, follow, subscribe, leaderboard")
            .look(SettingsPreview.VERTICAL, SettingsPreview.W_BUTTONS)
            .note("Применится при следующем открытии стрима", "Applies the next time a stream opens")
            .asNew("0.5.2-beta");
    public static final Toggle HIDE_VERTICAL_PANEL = new Toggle("hide_vertical_panel", "Панель снизу", "Bottom panel", false)
            .about("Поле ввода, кнопки, Drops и закреп. Сообщения остаются",
                    "The input, buttons, Drops and the pin. Messages stay")
            .look(SettingsPreview.VERTICAL, SettingsPreview.W_PANEL)
            .note("Применится при следующем открытии стрима. Писать в чат нельзя, опросов и прогнозов не будет. Свёрнутый чат возвращается кнопками плеера.",
                    "Applies the next time a stream opens. No writing in chat, no polls or predictions. A folded chat comes back from the player buttons.")
            .asNew("0.5.2-beta");
    public static final Toggle HIDE_PLAYER_FULLSCREEN = new Toggle("hide_player_fullscreen", "На весь экран и режим чата", "Full screen and chat mode", false)
            .about("Кнопки внизу плеера",
                    "The buttons at the bottom of the player")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_FULLSCREEN).asNew("0.3.2-alpha");
    /** Feedback idea #76. Squashed, not GONE: the mod's button strip anchors to these and follows their visibility. */
    public static final Toggle HIDE_PLAYER_ROTATE = new Toggle("hide_player_rotate", "Поворот экрана", "Rotate", false)
            .about("Кнопка полного экрана в углу плеера",
                    "The full screen button in the player's corner")
            .note("Свайп по видео на весь экран и выход «Назад» работают и без неё",
                    "The full screen swipe on the video and Back still work without it")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_ROTATE).asNew("0.5.27-beta");
    public static final Toggle HIDE_PLAYER_MUTE = new Toggle("hide_player_mute", "Звук", "Sound", false)
            .about("Кнопка выключения звука внизу плеера",
                    "The mute button at the bottom of the player")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_MUTE).asNew("0.5.27-beta");
    /** The ⌄ in the player's top left corner (back_button of the overlay); swiping down still minimizes. */
    public static final Toggle HIDE_PLAYER_MINIMIZE = new Toggle("hide_player_minimize", "Свернуть (⌄)", "Minimize (⌄)", false)
            .about("Стрелка в левом верхнем углу плеера. Свернуть можно и свайпом вниз",
                    "The arrow in the player's top left corner. Swiping down still minimizes")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_MINIMIZE).asNew("0.5.30-beta");
    /** Issue #70: sections of the player's Options sheet (stream_settings_fragment), UiHider.applyOptionsSheet. */
    public static final Toggle HIDE_OPTIONS_QUALITY = new Toggle("hide_options_quality", "Качество", "Quality", false)
            .about("Список качества в шторке «Параметры»", "The quality list in the Options sheet").asNew("0.5.39-beta");
    public static final Toggle HIDE_OPTIONS_VIEWING = new Toggle("hide_options_viewing", "Варианты просмотра", "Viewing options",
            false)
            .about("«Только чат», «Только звук», субтитры, «Не беспокоить»",
                    "Chat only, Audio only, captions, Do not disturb").asNew("0.5.39-beta");
    public static final Toggle HIDE_OPTIONS_SPEED = new Toggle("hide_options_speed", "Скорость", "Speed", false)
            .about("Скорость воспроизведения видео", "A video's playback speed").asNew("0.5.39-beta");
    public static final Toggle HIDE_OPTIONS_EXTERNAL = new Toggle("hide_options_external", "Внешнее воспроизведение",
            "External playback", false)
            .about("Звук в фоне и маленькое окно", "Background audio and the pop-out window").asNew("0.5.39-beta");
    public static final Toggle HIDE_OPTIONS_BROADCASTER = new Toggle("hide_options_broadcaster", "Действия со стримером",
            "Broadcaster options", false)
            .about("Заблокировать, пожаловаться, сообщить о проблеме", "Block, report, report a playback issue")
            .asNew("0.5.39-beta");
    public static final Toggle PIP_REPLAY = new Toggle("pip_replay", "Повтор записи в PiP", "Replay finished VODs in PiP", false)
            .about("Когда запись закончится, нажмите «Повторить» в окне PiP, чтобы посмотреть её с начала",
                    "When a VOD ends, tap Replay in the PiP window to watch it from the beginning")
            .compare("В конце записи остаётся кнопка воспроизведения", "В центре окна появляется кнопка повтора",
                    "Play stays on screen at the end", "Replay appears in the center")
            .asNew("0.5.45-beta");

    /** Issue #58: back / forward around Twitch's play/pause in the native theatre's PiP window (VodSeek.pipActions). */
    public static final Toggle PIP_SEEK = new Toggle("pip_seek", "Перемотка в окне PiP", "Seek in the PiP window", false)
            .about("Кнопки назад и вперёд рядом с паузой, когда видео играет в маленьком окне",
                    "Back and forward next to pause while a video plays in the small window")
            .note("Только записи: прямой эфир не перематывается",
                    "Videos only: a live stream doesn't seek")
            .asNew("0.5.39-beta");
    /** Issue #69: the overlay's settings_button; "Vertical view" draws its own in Compose, not covered. */
    public static final Toggle HIDE_PLAYER_SETTINGS = new Toggle("hide_player_settings", "Настройки (шестерёнка)",
            "Settings (gear)", false)
            .about("Шестерёнка в правом верхнем углу плеера", "The gear in the player's top right corner")
            .note("Без неё не открыть выбор качества, скорость и остальные параметры трансляции",
                    "Without it the quality, speed and other stream options can't be opened")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_SETTINGS).asNew("0.5.39-beta");
    /** The mini player's buttons, shown after a tap on it (issues #47, #48): INVISIBLE, the others keep their places. */
    public static final Toggle HIDE_MINI_LATENCY = new Toggle("hide_mini_latency", "Скрыть задержку в мини-плеере", "Hide latency in mini player", false)
            .about("Показывать задержку только в развёрнутом плеере", "Show the latency badge only in the expanded player")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_LATENCY).asNew("0.5.42-beta");
    public static final Toggle HIDE_MINI_CLOSE = new Toggle("hide_mini_close", "Закрыть (✕)", "Close (✕)", false)
            .about("Крестик мини-плеера. Закрыть можно и смахнув его, если это включено в жестах",
                    "The mini player's cross. Swiping it away still closes it if that's on in Gestures")
            .compare("После нажатия на мини-плеер в углу ✕", "Без ✕", "A tap on the mini player shows ✕ in its corner",
                    "No ✕")
            .asNew("0.5.38-beta");
    public static final Toggle HIDE_MINI_EXPAND = new Toggle("hide_mini_expand", "Развернуть", "Expand",  false)
            .about("Скрыть стрелки в углу мини-плеера. Чтобы развернуть его, нажмите сбоку от паузы",
                    "Hide the arrows in the mini player's corner. Tap beside the pause button to expand it")
            .compare("После нажатия на мини-плеер в углу кнопка «развернуть»", "Без кнопки",
                    "A tap on the mini player shows the expand button in its corner", "No button")
            .asNew("0.5.38-beta");
    /** Player metadata, theatre overlay and One Chat; the chat header strip is ChatHeaderSetting. */
    public static final Toggle HIDE_FOLLOW_SUB = new Toggle("hide_follow_sub", "Отслеживать и Подписаться", "Follow and Subscribe", false)
            .look(SettingsPreview.PLAYER, SettingsPreview.P_FOLLOW);
    public static final Toggle HIDE_UNFOLLOW = new Toggle("hide_unfollow", "Перестать отслеживать", "Unfollow", true)
            .about("В плеере и на странице канала",
                    "In the player and on the channel page")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_UNFOLLOW);
    /** The channel page's action row (UiHider.applyUnfollow); Unfollow is HIDE_UNFOLLOW. */
    public static final Toggle HIDE_PROFILE_FOLLOW = new Toggle("hide_profile_follow", "Отслеживать", "Follow", true)
            .about("Кнопка на странице канала, пока вы его не отслеживаете", "The channel page's button while you don't follow it")
            .compare("Под описанием канала кнопки «Отслеживать» и «Подписаться»", "Без «Отслеживать», «Подписаться» на всю ширину",
                    "Under the channel's description: Follow and Subscribe", "No Follow, Subscribe takes the full width")
            .asNew("0.5.22-beta");
    public static final Toggle HIDE_PROFILE_SUBSCRIBE = new Toggle("hide_profile_subscribe", "Подписаться", "Subscribe", true)
            .about("Кнопка на странице канала", "The channel page's button")
            .note("На RN-странице также скрывает кнопку Subscribed", "On the RN page, this also hides the Subscribed button")
            .compare("Под описанием канала кнопка «Подписаться»", "Кнопки нет",
                    "Under the channel's description: Subscribe", "No button")
            .asNew("0.5.22-beta");
    public static final Toggle HIDE_PROFILE_GIFT = new Toggle("hide_profile_gift", "Сделать подарок", "Gift A Sub", false)
            .about("Кнопка на странице канала, если вы уже подписаны", "The channel page's button once you're subscribed")
            .note("Только нативная страница: в RN нет отдельной кнопки подарка", "Native page only: RN has no separate gift button")
            .compare("Под описанием канала кнопка «Сделать подарок»", "Кнопки нет",
                    "Under the channel's description: Gift A Sub", "No button")
            .asNew("0.5.22-beta");
    /** Issue #13: mod_dashboard_button of profile_card_no_divider; Twitch names it Stream Manager on your own channel. */
    public static final Toggle HIDE_PROFILE_STREAM_MANAGER = new Toggle("hide_profile_stream_manager", "Управление стримами", "Stream Manager", false)
            .about("Кнопка в своём профиле", "The button on your own profile")
            .compare("Под числом фолловеров фиолетовая кнопка «Управление стримами»", "Кнопки нет",
                    "Under the follower count: a purple Stream Manager button", "No button")
            .note("Модератору на чужом канале на этом месте кнопка «Режим модератора», она тоже скрывается",
                    "A moderator sees Mod View there on other channels, it's hidden as well")
            .asNew("0.5.31-beta");
    public static final Toggle HIDE_PROFILE_EDIT = new Toggle("hide_profile_edit", "Редактировать профиль", "Edit Profile", false)
            .about("Скрывает кнопку в верхней части вашего профиля", "Hides the button at the top of your profile")
            .compare("Над баннером кнопки настроек и редактирования", "Над баннером только настройки",
                    "Settings and Edit Profile above the banner", "Only Settings above the banner")
            .asNew("0.5.48-beta");
    public static final Toggle HIDE_PROFILE_BACK = new Toggle("hide_profile_back", "Кнопка «Назад»", "Back button", true)
            .about("Стрелка в левом верхнем углу страницы канала", "The arrow at the top left of the channel page")
            .note("Только RN-страница. Вернуться можно системной кнопкой или жестом Android «Назад»",
                    "RN page only. You can still use Android's Back button or gesture")
            .look(SettingsPreview.PROFILE, SettingsPreview.PR_BACK)
            .asNew("0.5.58-beta");
    public static final Toggle HIDE_PROFILE_MENU = new Toggle("hide_profile_menu", "Меню канала", "Channel menu", true)
            .about("Кнопка ⋮ в правом верхнем углу страницы канала", "The three-dot button at the top right of the channel page")
            .note("Только RN-страница. Кнопка настроек в своём профиле остаётся",
                    "RN page only. The settings button on your own profile stays")
            .look(SettingsPreview.PROFILE, SettingsPreview.PR_MENU)
            .asNew("0.5.58-beta");
    /** Shelves of the channel page's Home tab (React Native, RnScript). */
    public static final Toggle HIDE_PROFILE_RECAPS = new Toggle("hide_profile_recaps", "Записи эфиров", "Stream recaps", true)
            .about("Полка последних записей трансляций на главной вкладке канала", "The latest stream recaps shelf on the channel's Home tab")
            .compare("Под вкладками канала - карточки записей прошлых эфиров", "Полки нет, ниже идут остальные",
                    "Under the channel's tabs: cards of past stream recaps", "No shelf, the rest moves up")
            .asNew("0.5.27-beta");
    public static final Toggle HIDE_PROFILE_FEATURED_CLIPS = new Toggle("hide_profile_featured_clips", "Избранные клипы", "Featured clips", true)
            .about("Полка избранных клипов на главной вкладке канала", "The featured clips shelf on the channel's Home tab")
            .compare("Карточка «Избранные клипы» в цвете канала и клипы рядом", "Полки нет",
                    "A Featured Clips card in the channel's colour with clips next to it", "No shelf")
            .note("Клипы, сделанные вами на своём канале, остаются", "Clips you made on your own channel stay")
            .asNew("0.5.27-beta");
    /** Issue #14: the clip shelf that isn't featured (native "clips_by_user", React Native kind "curated"). */
    public static final Toggle HIDE_PROFILE_USER_CLIPS = new Toggle("hide_profile_user_clips", "Мои клипы", "Clips I've made", true)
            .about("Полка «Мои клипы» на главной вкладке своего канала", "The Clips I've Made shelf on your channel's Home tab")
            .compare("Карточка «Мои клипы» с кнопкой «Показать все» и клипы рядом", "Полки нет",
                    "A Clips I've Made card with Show All and clips next to it", "No shelf")
            .asNew("0.5.31-beta");
    public static final Toggle HIDE_PROFILE_CATEGORIES = new Toggle("hide_profile_categories", "Эфиры по категориям", "Streams by category", true)
            .about("Сетка категорий, в которых стримит канал", "The grid of categories the channel streams in")
            .compare("Обложки категорий канала сеткой", "Сетки нет",
                    "The channel's category covers in a grid", "No grid")
            .asNew("0.5.27-beta");
    public static final Toggle HIDE_VIDEO_CARD_MENU = new Toggle("hide_video_card_menu", "Меню под видео", "Menu under videos", false)
            .about("Убрать троеточие под обложками записей", "Hide the three dots below video thumbnails")
            .compare("Меню рядом с названием", "Название без меню", "Menu beside the title", "Title without the menu")
            .asNew("0.5.42-beta");
    public static final Toggle BLACK_BACKGROUND = new Toggle("black_background", "Чёрный фон в тёмной теме", "Pitch black background in dark mode", true)
            .about("Чисто чёрный фон Twitch и SvagaMod, включая тему Material You",
                    "Use a pitch black background in Twitch and SvagaMod, including with Material You")
            .compare("Тёмно-серый фон", "Чёрный фон", "Dark grey background", "Black background")
            .note("Для Android 11 и новее", "Android 11 or later").asNew("0.5.52-beta");
    public static final Toggle SYSTEM_PALETTE = new Toggle("settings_system_palette", "Тема Material You", "Material You theme", true)
            .about("Цвета обоев или выбранная палитра для Twitch и SvagaMod", "Choose wallpaper colours or a palette for Twitch and SvagaMod")
            .compare("Фиолетовые переключатели", "Переключатели в цвет палитры", "Purple switches", "Switches match your palette")
            .note("Для Android 12 и новее. Выбранные цвета применятся после перезапуска", "Android 12 or later. Your selected colours apply after restart")
            .asNew("0.5.43-beta");
    public static final Toggle SEARCH_HISTORY = new Toggle("settings_search_history", "Запоминать поиск в настройках", "Save settings searches", false)
            .about("Показывать недавние запросы при нажатии на пустую строку поиска", "Show recent searches when you tap the empty search field")
            .compare("Пустая строка поиска", "Можно выбрать прошлый запрос", "Empty search field", "Pick a previous search")
            .note("При выключении история удаляется", "Turning this off deletes the search history").asNew("0.5.42-beta");
    public static final Toggle HIDE_PROFILE_STREAMERS = new Toggle("hide_profile_streamers", "Советует стримеров", "Suggested streamers", true)
            .about("Список стримеров, которых советует канал", "The list of streamers the channel suggests")
            .compare("Аватарки стримеров со зрителями или «Не в сети»", "Списка нет",
                    "Streamer avatars with viewers or Offline", "No list")
            .note("У каналов из команды на этом месте другие каналы команды, они тоже скрываются",
                    "A team's channel shows its team's other channels there, hidden as well")
            .asNew("0.5.27-beta");
    /** Presses Twitch's own "Start watching"; never an age verification. */
    public static final Toggle HIDE_MATURE_WARNING = new Toggle("hide_mature_warning", "Предупреждение 18+", "Mature content warning", false)
            .about("Стрим запускается сразу. Проверку возраста не обходит",
                    "The stream starts right away. Doesn't skip age verification")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_MATURE);
    public static final Toggle HIDE_BITS_BUTTON = new Toggle("hide_bits_button", "Кнопка Bits", "Bits button", false)
            .look(SettingsPreview.INPUT, SettingsPreview.I_BITS);
    public static final Toggle HIDE_CHAT_SETTINGS_BUTTON = new Toggle("hide_chat_settings_button", "Кнопка настроек чата (⋮)", "Chat settings button (⋮)", false)
            .look(SettingsPreview.INPUT, SettingsPreview.I_SETTINGS);
    public static final Toggle HIDE_EXTENSIONS = new Toggle("hide_extensions", "Расширения канала", "Channel extensions", false)
            .about("Значок в шапке и строка под ней",
                    "The header icon and the row under it")
            .look(SettingsPreview.HEADER, SettingsPreview.T_EXTENSIONS);
    public static final Toggle HIDE_LEADERBOARDS = new Toggle("hide_leaderboards", "Таблицы лидеров", "Leaderboards", false)
            .about("Значок в шапке и строка с топом",
                    "The header icon and the top supporters row")
            .look(SettingsPreview.HEADER, SettingsPreview.T_LEADERBOARD);
    /** A video's chat (chomments_view): the bar and the line above it (UiHider), portrait and full screen. */
    public static final Toggle HIDE_VOD_CHAT_HEADER = new Toggle("hide_vod_chat_header", "«Повтор чата»", "\"Chat Replay\"", false)
            .about("Полоса с заголовком над чатом видео",
                    "The title bar above a video's chat")
            .look(SettingsPreview.HEADER, SettingsPreview.T_REPLAY)
            .asNew("0.5.29-beta");
    /** The ⋮ at the end of every line in a video's chat (chomment_list_item, overflow_image_view). */
    public static final Toggle HIDE_VOD_ROW_MENU = new Toggle("hide_vod_row_menu", "⋮ у сообщений записи", "⋮ by a video's messages", false)
            .about("Меню у каждой строки чата видео: поделиться, пожаловаться",
                    "The menu on every line of a video's chat: share, report")
            .look(SettingsPreview.HEADER, SettingsPreview.T_ROW_MENU).asNew("0.5.30-beta");

    public static final Toggle HIDE_TAB_ACTIVITY = new Toggle("hide_tab_activity", "Вкладка «Активность»", "Activity tab", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_ACTIVITY);
    public static final Toggle HIDE_TAB_BROWSE = new Toggle("hide_tab_browse", "Вкладка «Просмотр»", "Browse tab", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_BROWSE);
    public static final Toggle HIDE_TAB_CREATE = new Toggle("hide_tab_create", "Кнопка «Создать» (+)", "Create (+) button", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_CREATE);
    public static final Toggle HOME_LONG_PRESS_SETTINGS = new Toggle("home_long_press_settings", "Настройки долгим нажатием на «Главную»", "Long-press Home for mod settings", true)
            .about("Открывать настройки мода долгим нажатием на вкладку «Главная»", "Open mod settings by holding the Home tab")
            .compare("Вход в настройки мода через профиль", "Долгое нажатие на «Главную» открывает настройки",
                    "Open mod settings through your profile", "Hold Home to open mod settings").asNew("0.5.52-beta");
    public static final Toggle HIDE_TAB_PROFILE = new Toggle("hide_tab_profile", "Вкладка «Профиль»", "Profile tab", true)
            .about("Настройки мода тогда открываются долгим нажатием на «Главную»",
                    "Mod settings then open with a long press on Home")
            .note("Вместе с вкладкой уходят и настройки Twitch, инвентарь Drops и ваш канал: на время включите вкладку обратно.",
                    "Twitch's settings, the Drops inventory and your channel go with the tab: turn it back on for a while.")
            .look(SettingsPreview.HOME, SettingsPreview.H_PROFILE).asNew("0.5.37-beta");
    public static final Toggle COMPACT_LIVE_TAB = new Toggle("compact_live_tab", "Компактный список", "Compact list", true)
            .about("Превью слева, ник и название справа. Категории остаются",
                    "Preview on the left, nick and title on the right. Categories stay")
            .look(SettingsPreview.HOME, SettingsPreview.H_COMPACT).asNew("0.5.1-beta");
    public static final Toggle STREAM_UPTIME = new Toggle("stream_uptime", "Сколько идёт эфир", "Stream uptime", true, false)
            .about("Время с начала трансляции в углу превью",
                    "Time since the stream started in the preview's corner")
            .compare("На превью только число зрителей",
                    "В правом верхнем углу превью - «2:15», сколько уже идёт эфир",
                    "A preview shows only the viewer count",
                    "The preview's top right corner shows \"2:15\", how long the stream has been on")
            .note("На превью главной, «Отслеживаемого», «В эфире» и других экранов на React Native; нативные экраны Twitch не покрыты. Время начала - анонимный запрос к Twitch раз в 10 минут на канал",
                    "On the previews of Home, Following, Live and other React Native screens; Twitch's native screens aren't covered. The start time is an anonymous Twitch request once per 10 minutes per channel")
            .asNew("0.5.22-beta");
    public static final Toggle HIDE_LIVE_FOLLOWED_SHELF = new Toggle("hide_live_followed_shelf", "Полка «From channels you follow»", "\"From channels you follow\" shelf", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_SHELF_FOLLOWED).asNew("0.5.1-beta");
    public static final Toggle HIDE_LIVE_CLIPS_SHELF = new Toggle("hide_live_clips_shelf", "Полка «Clips for you»", "\"Clips for you\" shelf", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_SHELF_CLIPS).asNew("0.5.1-beta");
    public static final Toggle HIDE_LIVE_MUTE = new Toggle("hide_live_mute", "Скрыть кнопку звука", "Hide the mute button", true)
            .about("Убирает кнопку звука с превью трансляций во вкладке «В эфире»",
                    "Removes the mute button from stream previews on the Live tab")
            .look(SettingsPreview.HOME, SettingsPreview.H_LIVE_MUTE).asNew("0.5.43-beta");
    public static final Toggle HIDE_LIVE_MORE = new Toggle("hide_live_more", "Скрыть меню «Ещё»", "Hide the More menu", true)
            .about("Убирает кнопку ⋮ с превью трансляций во вкладке «В эфире»",
                    "Removes the ⋮ button from stream previews on the Live tab")
            .look(SettingsPreview.HOME, SettingsPreview.H_LIVE_MORE).asNew("0.5.43-beta");
    public static final Toggle HIDE_LIVE_FOLLOW = new Toggle("hide_live_follow", "Скрыть кнопку «Отслеживать»", "Hide the Follow button", true)
            .about("Убирает кнопку рядом с именем канала во вкладке «В эфире»",
                    "Removes the button next to the channel name on the Live tab")
            .look(SettingsPreview.HOME, SettingsPreview.H_LIVE_FOLLOW).asNew("0.5.43-beta");
    public static final Toggle HIDE_CLIP_AVATAR = new Toggle("hide_clip_avatar", "Скрыть аватар канала", "Hide the channel avatar", true)
            .about("Убирает аватар, метку эфира и число зрителей с правого края клипа",
                    "Removes the channel avatar, live badge and viewer count from the right edge of the clip")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_AVATAR).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_REACTIONS = new Toggle("hide_clip_reactions", "Скрыть реакции", "Hide reactions", true)
            .about("Убирает кнопку реакции и её счётчик", "Removes the reaction button and its count")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_REACTIONS).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_COMMENTS = new Toggle("hide_clip_comments", "Скрыть комментарии", "Hide comments", true)
            .about("Убирает кнопку комментариев и их число", "Removes the comments button and its count")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_COMMENTS).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_SHARE = new Toggle("hide_clip_share", "Скрыть кнопку «Поделиться»", "Hide the Share button", true)
            .about("Убирает кнопку отправки клипа", "Removes the button for sharing the clip")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_SHARE).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_MUTE = new Toggle("hide_clip_mute", "Скрыть кнопку звука на клипах", "Hide the mute button on clips", true)
            .about("Убирает переключатель звука с клипа", "Removes the sound control from the clip")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_MUTE).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_ASPECT = new Toggle("hide_clip_aspect", "Скрыть переключатель формата", "Hide the aspect ratio button", true)
            .about("Убирает переключатель между вертикальной и горизонтальной версиями клипа",
                    "Removes the button for switching between portrait and landscape versions of the clip")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_ASPECT).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_MORE = new Toggle("hide_clip_more", "Скрыть меню «Ещё» на клипах", "Hide the More menu on clips", true)
            .about("Убирает кнопку ⋮ с действиями для клипа", "Removes the ⋮ menu for clip actions")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_MORE).asNew("0.5.44-beta");
    public static final Toggle HIDE_CLIP_FOLLOW = new Toggle("hide_clip_follow", "Скрыть кнопку «Отслеживать» на клипах", "Hide the Follow button on clips", true)
            .about("Убирает кнопку рядом с названием канала под клипом", "Removes the button next to the channel name below the clip")
            .look(SettingsPreview.HOME, SettingsPreview.H_CLIP_FOLLOW).asNew("0.5.44-beta");
    static final Toggle[] CLIP_BUTTONS = {
            HIDE_CLIP_AVATAR, HIDE_CLIP_REACTIONS, HIDE_CLIP_COMMENTS, HIDE_CLIP_SHARE,
            HIDE_CLIP_MUTE, HIDE_CLIP_ASPECT, HIDE_CLIP_MORE, HIDE_CLIP_FOLLOW
    };
    public static final Toggle DISABLE_BROWSE_HISTORY = new Toggle("disable_browse_history",
            "Не сохранять историю поиска Twitch", "Disable Twitch search history", true)
            .about("Скрывает недавние запросы во вкладке «Просмотр» и в поиске Twitch. Новые запросы не сохраняются на телефоне",
                    "Hides recent searches in Browse and Twitch search. New searches aren't saved on this device")
            .compare("Под строкой поиска видны недавние запросы", "Строка поиска без списка недавних запросов",
                    "Recent searches appear below the search box", "The search box has no recent searches underneath")
            .note("Если выключить настройку, прежние запросы снова станут видны",
                    "Turning this setting off brings back your earlier searches").asNew("0.5.43-beta");
    public static final Toggle FRIENDS_HOME = new Toggle("friends_home", "Друзья RTE", "RTE friends", true, false)
            .about("Кто из друзей смотрит, под разделом «В эфире»",
                    "Which friends are watching, under the Live section")
            .look(SettingsPreview.HOME, SettingsPreview.H_FRIENDS)
            .note("Первые 5 онлайн, остальные по кнопке. Тап открывает канал, который смотрит друг. Друзей добавляют на ext.rte.net.ru/friends.",
                    "The first 5 online, the rest behind a button. A tap opens the channel the friend watches. Friends are added on ext.rte.net.ru/friends.")
            .asNew("0.5.2-beta");
    /** retwitch-rn.js; the list is FavoriteChannels. */
    public static final Toggle FAVORITE_CHANNELS = new Toggle("favorite_channels", "Избранные каналы", "Favorite channels", true)
            .about("Свой раздел над «Каналами в эфире»", "A section of their own above Live channels")
            .look(SettingsPreview.HOME, SettingsPreview.H_FAVORITES)
            .note("Добавить или убрать канал - долгое нажатие на него в «Отслеживаемом» или ⋮ на странице канала. Кто не в эфире, показан "
                            + "бледным кружком, кто в эфире без подписки - кружком с красной рамкой; нажатие открывает канал.",
                    "To add or remove a channel, long-press it in Following, or use ⋮ on its channel page. Channels that are offline show as "
                            + "a faded circle, live ones you don't follow as a circle with a red ring; a tap opens the channel.")
            .asNew("0.5.22-beta");
    public static final Toggle FOLLOWING_STREAK_TAG = new Toggle("following_streak_tag", "Значок серии просмотров", "Watch streak tag", true)
            .about("На каналах, где серия ещё не продлена",
                    "On channels where the streak isn't extended yet")
            .look(SettingsPreview.HOME, SettingsPreview.H_STREAK).asNew("0.4.11-alpha");
    /** RnFollowingHook.strip: the server sends them oldest follow first. */
    public static final Toggle HIDE_FOLLOWING_LIVE_SORT = new Toggle("hide_following_live_sort", "Сортировка активных каналов", "Live Now sort button", true)
            .about("Скрывает кнопку в «Отслеживаемом». Выбранный порядок каналов сохраняется.",
                    "Hides the button in Following. Channels keep their selected order.")
            .compare("Рядом с заголовком эфиров есть кнопка сортировки", "Только заголовок эфиров",
                    "Live Now with a sort button", "Only the Live Now heading").asNew("0.5.49-beta");
    public static final Toggle HIDE_BROWSE_CATEGORY_SORT = new Toggle("hide_browse_category_sort", "Сортировка категорий", "Categories sort button", false)
            .about("Скрывает сортировку во вкладке «Категории» раздела «Просмотр»", "Hides the sort button on Browse > Categories")
            .compare("У вкладок кнопка сортировки", "Только вкладки, порядок категорий прежний",
                    "Sort button beside the tabs", "Only the tabs, categories keep their order").asNew("0.5.49-beta");
    public static final Toggle HIDE_BROWSE_STREAM_SORT = new Toggle("hide_browse_stream_sort", "Сортировка трансляций", "Live Channels sort button", false)
            .about("Скрывает сортировку во вкладке «Активные каналы» раздела «Просмотр»", "Hides the sort button on Browse > Live Channels")
            .compare("У вкладок кнопка сортировки", "Только вкладки, порядок трансляций прежний",
                    "Sort button beside the tabs", "Only the tabs, streams keep their order").asNew("0.5.49-beta");

    public static final Toggle OFFLINE_SORT = new Toggle("offline_channel_sort_menu", "Сортировка неактивных каналов", "Sort offline channels", true)
            .about("Кнопка сортировки появится рядом с заголовком неактивных каналов в «Отслеживаемом»",
                    "Adds a sort button beside Your Offline Channels in Following")
            .note("Выбранный порядок сохраняется, даже если скрыть кнопку. Время просмотра для сортировки считается только при включённой кнопке и вне приватного режима.",
                    "Hiding the button keeps the selected order. Watch-time sorting records local viewing time only while the button is enabled and private viewing is off.")
            .compare("Порядок Twitch", "Порядок на выбор", "Twitch order", "Choose the order").asNew("0.5.45-beta");

    public static final Toggle SORT_FOLLOWED_CATEGORIES = new Toggle("sort_followed_categories", "Категории по алфавиту", "Categories A to Z", true)
            .about("Отслеживаемые категории в «Отслеживаемом»", "Followed categories in Following")
            .compare("В порядке подписки, сначала самые старые", "По названию, от А до Я",
                    "In follow order, oldest first", "By name, from A to Z")
            .asNew("0.5.7-beta");
    /** UiHider.drawerSortKey (DrawerSortPatch): the drawer's own preference key. */
    public static final Toggle SEPARATE_DRAWER_SORT = new Toggle("separate_drawer_sort", "Своя сортировка у левой колонки",
            "Own sort for the left column", true)
            .about("Планшет: отслеживаемые каналы слева и список справа сортируются отдельно",
                    "Tablet: the followed channels on the left and the list on the right sort separately")
            .compare("Смена сортировки слева меняет и список справа", "Слева, например, «Рекомендовано», справа «По зрителям»",
                    "Changing the sort on the left changes the list on the right too",
                    "Say, Recommended on the left and By viewers on the right")
            .asNew("0.5.22-beta");
    public static final Toggle HIDE_FOLLOWING_CATEGORIES = new Toggle("hide_following_categories", "Категории", "Categories", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_CATEGORIES).asNew("0.4.11-alpha");
    public static final Toggle HIDE_FOLLOWING_CONTINUE = new Toggle("hide_following_continue", "Продолжить просмотр", "Continue watching", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_CONTINUE).asNew("0.4.11-alpha");
    /** Issue #57: RN Following asks for 10 viewed videos and keeps the first unfinished one; native shelf - ResumeWatchingPatch. */
    public static final Toggle HIDE_FINISHED_CONTINUE = new Toggle("hide_finished_continue", "Досмотренные видео",
            "Finished videos", true)
            .about("В «Продолжить просмотр» остаются недосмотренные видео",
                    "Continue Watching keeps unfinished videos")
            .note("Видео считается досмотренным, если осталось не больше 30 секунд и не больше 1% его длительности",
                    "A video counts as finished when at most 30 seconds and at most 1% of its length remain")
            .look(SettingsPreview.HOME, SettingsPreview.H_CONTINUE).asNew("0.5.39-beta");
    public static final Toggle HIDE_FOLLOWING_OFFLINE = new Toggle("hide_following_offline", "Каналы не в эфире", "Offline channels", true)
            .look(SettingsPreview.HOME, SettingsPreview.H_OFFLINE).asNew("0.4.11-alpha");
    /** The "stories will appear here" card, with the empty shelf only; RnScript. */
    public static final Toggle HIDE_STORIES_EMPTY = new Toggle("hide_stories_empty", "Табличка об историях", "Stories placeholder", true)
            .about("Пока у каналов нет историй. Сами истории остаются",
                    "While channels have no stories. Stories themselves stay")
            .compare("«Здесь будут появляться истории авторов, которых вы отслеживаете!» над вкладками",
                    "Таблички нет, истории появятся на её месте, как только будут",
                    "\"Stories from creators you follow will appear here!\" above the tabs",
                    "No card, stories take its place once there are any")
            .asNew("0.5.4-beta");
    /** Tag pills under live channels in Following (FollowingRowTags) and in the mod's own rows; RnScript. Issue #32. */
    public static final Toggle HIDE_STREAM_TAGS = new Toggle("hide_stream_tags", "Теги трансляций", "Stream tags", true)
            .about("«Русский», «Drops» и другие под каналами в «Отслеживаемом»",
                    "\"English\", \"Drops\" and others under channels in Following")
            .look(SettingsPreview.HOME, SettingsPreview.H_TAGS).asNew("0.5.37-beta");
    /** Issue #71: the category under a live channel in Following, and in the mod's larger previews; RnScript. */
    public static final Toggle HIDE_FOLLOWING_CATEGORY = new Toggle("hide_following_category", "Категория трансляции",
            "Stream category", true)
            .about("Игра или категория под каналами в «Отслеживаемом»",
                    "The game or category under channels in Following")
            .look(SettingsPreview.HOME, SettingsPreview.H_CATEGORY).asNew("0.5.39-beta");
    /** Issue #71: the category line of a Following row (a Pressable) was as wide as the row; RnScript. */
    public static final Toggle FOLLOWING_CATEGORY_TAP = new Toggle("following_category_tap", "Категория в «Отслеживаемом»",
            "Category in Following", true, true)
            .about("Нажатие на строку стрима открывало его категорию",
                    "A tap on a stream's row opened its category")
            .compare("Категория открывается нажатием в любом месте её строки",
                    "Только нажатием на название, правее открывается стрим",
                    "The category opens from anywhere on its line",
                    "Only from its name, right of it the stream opens")
            .asNew("0.5.39-beta");
    /** Following's live section when nobody is live ("They'll be back!"); RnScript. */
    public static final Toggle HIDE_LIVE_EMPTY = new Toggle("hide_live_empty", "Пустой раздел «В эфире»", "Empty \"Live Now\"", true)
            .about("Когда никто из отслеживаемых не в эфире",
                    "When nobody you follow is live")
            .compare("«Они вернутся!» и «Смотреть эфиры» на полэкрана",
                    "Сразу следующие разделы: продолжить просмотр, категории",
                    "\"They'll be back!\" and \"Explore Live\" over half the screen",
                    "The next sections right away: continue watching, categories")
            .note("С избранными каналами раздел остаётся: в нём их строка",
                    "With favorite channels the section stays: their row is in it")
            .asNew("0.5.30-beta");
    /** FeedTopChrome's StoriesShelf and CollapsedStoriesIcons; RnScript. */
    public static final Toggle HIDE_HOME_STORIES = new Toggle("hide_home_stories", "Истории", "Stories", true)
            .about("Полка историй над вкладками и их аватарки в строке вкладок",
                    "The stories shelf above the tabs and their avatars in the tab row")
            .compare("Оттяжка ленты вниз раскрывает полку историй", "Историй нет, оттяжка сразу обновляет ленту",
                    "Pulling the feed down opens the stories shelf", "No stories, a pull refreshes the feed right away")
            .asNew("0.5.18-beta");
    /** FeedTopChrome's FeedTabsRow (and the launch cover's placeholder tabs); RnScript. */
    public static final Toggle LIVE_TAB_TO_TOP = new Toggle("live_tab_to_top", "В начало по нажатию", "Tap Live to scroll to top", true)
            .about("Нажмите «В эфире» ещё раз, чтобы вернуться к началу списка", "Tap the active Live tab again to scroll to the first stream")
            .look(SettingsPreview.HOME, SettingsPreview.H_FOLLOWING).asNew("0.5.42-beta");
    public static final Toggle HIDE_FEED_TABS = new Toggle("hide_feed_tabs", "Вкладки главной", "Home tabs", true)
            .about("Строка «Отслеживаемое · В эфире · Клипы» над лентой", "The Following · Live · Clips row above the feed")
            .compare("Вкладки над лентой", "Ленты листаются свайпом вбок, начинается с вкладки из настройки «Открывать «Отслеживаемое»»",
                    "Tabs above the feed", "Feeds switch with a sideways swipe, starting from the tab set by Open Following")
            .asNew("0.5.18-beta");
    /** Issue #56: HomeTabsPager's scrollEnabled; the tab row (when shown) still switches feeds; RnScript. */
    public static final Toggle NO_HOME_SWIPE = new Toggle("no_home_swipe", "Без свайпа между вкладками", "No swipe between tabs",
            true)
            .about("«Отслеживаемое», «В эфире» и «Клипы» не листаются пальцем вбок",
                    "Following, Live and Clips don't change with a sideways swipe")
            .note("Вкладки переключаются нажатием на их названия. Если вкладки скрыты, остаётся та, с которой открывается главная",
                    "Tabs switch with a tap on their names. With the tabs hidden, home stays on the one it opens with")
            .asNew("0.5.39-beta");

    public static final Toggle HIDE_PROMOTIONS = new Toggle("hide_promotions", "Предложения Turbo и скидки", "Turbo offers and discounts", false)
            .about("Реклама Turbo и баннеры скидок на подписку",
                    "Turbo ads and subscription discount banners")
            .look(SettingsPreview.HOME, SettingsPreview.H_PROMO);
    /** UiHider: social_gift_subs_banner_compose (Twitch 32.0.0), in the player metadata and the profile card. */
    public static final Toggle HIDE_SOCIAL_GIFT_SUBS = new Toggle("hide_social_gift_subs", "Баннер подарочных подписок", "Gift subs banner", false)
            .about("«Tap Follow!» под плеером и на странице канала",
                    "\"Tap Follow!\" under the player and on the channel page")
            .compare("Под кнопкой «Отслеживать» баннер: подпишитесь на канал и получите подарочную подписку",
                    "Баннера нет, кнопка «Отслеживать» на месте",
                    "Under the Follow button a banner: follow the channel to get a gifted sub",
                    "No banner, the Follow button stays")
            .asNew("0.5.22-beta");

    /** Header row elements (UiHider); a row left with nothing visible hides the whole header. */
    public static final Toggle HIDE_CHAT_TITLE = new Toggle("hide_chat_header_title", "Заголовок «Чат»", "The \"Chat\" title", false)
            .look(SettingsPreview.HEADER, SettingsPreview.T_TITLE).asNew("0.3.5-alpha");
    /** One Compose view: Subscribe and Gift a Sub go together (Gift alone is HIDE_GIFT_BUTTON). */
    public static final Toggle HIDE_HEADER_BUTTONS = new Toggle("hide_chat_header_buttons", "Подписаться и Подарок", "Subscribe and Gift", false)
            .look(SettingsPreview.HEADER, SettingsPreview.T_BUTTONS)
            .asNew("0.3.5-alpha");
    /** Gate in the header button builder (PromoHook.giftButton); Subscribe stays. Was a ChatHeaderSetting mode. */
    public static final Toggle HIDE_GIFT_BUTTON = new Toggle("chat_header_no_gift", "Только Подарок", "Only Gift", false)
            .look(SettingsPreview.HEADER, SettingsPreview.T_GIFT)
            .asNew("0.3.3-alpha");
    /** Bug fix: Twitch centres each badge on the font's box, smaller ones end higher (EmoteChatHook.imageTop). */
    public static final Toggle BADGES_ON_BASELINE = new Toggle("badges_on_baseline",
            "Значки на одной линии", "Badges on one line", false, true)
            .about("Для новых сообщений", "For new messages")
            .compare("Значки разной высоты стоят вразнобой", "Низ у всех значков на одной линии, ник по центру",
                    "Badges of different heights sit at different levels", "All badges end on one line, the name stays centred")
            .asNew("0.5.7-beta");
    public static final Toggle UPDATE_CHECK = new Toggle("update_check",
            "Проверять обновления", "Check for updates", false, true)
            .about("Искать обновления при запуске. Если фоновая загрузка выключена, появится окно с новой версией",
                    "Check at startup. When background downloads are off, show a dialog if an update is available")
            .asNew("0.5.1-beta");
    /** A notification about a new version while the app is closed (UpdateCheckReceiver, twice a day). */
    public static final Toggle UPDATE_NOTIFY = new Toggle("update_notify",
            "Уведомлять об обновлении", "Notify about updates", false)
            .about("Проверка в фоне, уведомление один раз на версию",
                    "A background check, one notification per version")
            .note("Без разрешения на уведомления Android их не покажет",
                    "Android won't show it without the notification permission")
            .asNew("0.5.30-beta");
    public static final Toggle UPDATE_AUTO_DOWNLOAD = new Toggle("update_auto_download",
            "Загружать обновления в фоне", "Download updates in the background", false)
            .about("Автоматически по сети без тарификации. Уведомление придёт, когда APK готов к установке",
                    "Download automatically on an unmetered network. Get notified when the APK is ready to install")
            .compare("Скачивание по нажатию", "Обновление уже скачано к моменту уведомления",
                    "Tap to download", "The update is downloaded before the notification appears")
            .asNew("0.5.47-beta");
    public static final Toggle HIDE_LANDSCAPE_CHAT_INPUT = new Toggle("hide_landscape_chat_input", "Поле ввода в полном экране", "Input in fullscreen", false)
            .look(SettingsPreview.INPUT, SettingsPreview.I_FULLSCREEN);
    public static final Toggle HIDE_PORTRAIT_CHAT_INPUT = new Toggle("hide_portrait_chat_input", "Поле ввода в портрете", "Input in portrait", false)
            .about("Строка ввода под чатом. Написать в чат тогда можно только в полном экране",
                    "The input row under the chat. Then you can write only in fullscreen")
            .look(SettingsPreview.INPUT, SettingsPreview.I_PORTRAIT).asNew("0.5.30-beta");
    /** The input of the chat laid over the video in fullscreen ("One Chat"). */
    public static final Toggle HIDE_ONE_CHAT_INPUT = new Toggle("hide_one_chat_input", "Поле ввода в чате поверх видео", "Input in the chat over the video", false)
            .look(SettingsPreview.INPUT, SettingsPreview.I_OVERLAY);
    /** Issue #17: chat_restrictions_container above the input, one bar for every chat mode. */
    public static final Toggle CHAT_MODE_INDICATOR = new Toggle("chat_mode_indicator", "Значок режима в поле ввода", "Chat mode icon in the input", false)
            .about("Нажмите значок, чтобы увидеть действующий режим чата", "Tap the icon to see the active chat mode")
            .compare("Полоса режима скрыта", "В поле ввода виден значок информации",
                    "Chat mode bar hidden", "Information icon in the input").asNew("0.5.52-beta");
    public static final Toggle HIDE_CHAT_RESTRICTIONS = new Toggle("hide_chat_restrictions", "Режим чата над полем", "Chat mode above the input", false)
            .about("Полоса «Медленный режим», «Чат только для фолловеров» и подобные",
                    "The Slow Mode, Follower Only Chat and similar bar")
            .compare("Над полем ввода полоса с режимом чата и значком ⓘ", "Полосы нет, поле ввода сразу под сообщениями",
                    "Above the input: a bar with the chat mode and an ⓘ", "No bar, the input sits right under the messages")
            .asNew("0.5.31-beta");
    /** Landscape snackbar "Changed to No Chat / Column Chat / Chat Overlay" on every chat mode switch. */
    public static final Toggle HIDE_CHAT_MODE_POPUP = new Toggle("hide_chat_mode_popup", "Подсказка о режиме чата", "Chat mode popup", false)
            .about("«Режим чата: колонка» при смене режима в полном экране",
                    "\"Chat mode: column\" when switching in fullscreen")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_MODE_POPUP)
            .note("И разовое окно Twitch «Chat Overlay» о новом виде чата в полном экране: с ним Twitch сам включает "
                            + "оверлей чата",
                    "And Twitch's one-time Chat Overlay window about the new chat in full screen: with it Twitch turns "
                            + "the chat overlay on by itself");
    /** The points button beside the chat input, per orientation (UiHider); auto-claim works off the state, not the button. */
    public static final Toggle HIDE_POINTS_PORTRAIT = new Toggle("hide_points_portrait", "Баллы в портрете", "Points in portrait", false)
            .about("Кнопка баллов канала у поля ввода",
                    "The channel points button by the input")
            .look(SettingsPreview.INPUT, SettingsPreview.I_POINTS_PORTRAIT).asNew("0.5.4-beta");
    public static final Toggle HIDE_POINTS_LANDSCAPE = new Toggle("hide_points_landscape", "Баллы в полном экране", "Points in fullscreen", false)
            .about("Кнопка баллов канала у поля ввода",
                    "The channel points button by the input")
            .look(SettingsPreview.INPUT, SettingsPreview.I_POINTS_LANDSCAPE).asNew("0.5.4-beta");
    /** Twitch shows only the points icon in landscape; the balance stays hidden only while typing (UiHider). */
    public static final Toggle POINTS_BALANCE_LANDSCAPE = new Toggle("points_balance_landscape", "Баланс баллов в полном экране", "Points balance in fullscreen", false)
            .about("Число рядом со значком баллов",
                    "The number next to the points icon")
            .look(SettingsPreview.INPUT, SettingsPreview.I_BALANCE).asNew("0.5.2-beta");
    /** The fullscreen balance under the icon instead of beside it (UiHider.stackPoints). */
    public static final Toggle POINTS_BALANCE_UNDER_ICON = new Toggle("points_balance_under_icon", "Баланс под значком", "Balance under the icon", false)
            .about("Поле ввода станет шире",
                    "Leaves the input more room")
            .look(SettingsPreview.INPUT, SettingsPreview.I_BALANCE_UNDER).asNew("0.5.3-beta");
    /** Side chat: the emote button leaves its place to the field until the chat widens for typing (UiHider). */
    public static final Toggle EMOTE_BUTTON_TYPING_ONLY = new Toggle("emote_button_typing_only",
            "Смайлик только при наборе", "Emote button only while typing", false)
            .about("Кнопка появляется, когда вы пишете: открыта клавиатура или в поле есть текст. Поле ввода получает её место",
                    "The button shows while you write: the keyboard is up or the field has text. The input gets its room")
            .note("В портрете и в боковом чате; в боковом - вместе с исправлением «Поле ввода над клавиатурой». До 0.5.21 работало только в боковом чате",
                    "In portrait and in the side chat; in the side chat together with the Input above the keyboard fix. Before 0.5.21 it worked only in the side chat")
            .look(SettingsPreview.INPUT, SettingsPreview.I_EMOTE_IDLE).asNew("0.5.1-beta");
    /** Bug fix: in landscape the keyboard covered the chat input, and the field was ~23 px wide. */
    public static final Toggle LANDSCAPE_INPUT_VISIBLE = new Toggle("landscape_input_visible", "Поле ввода над клавиатурой", "Input above the keyboard", false, true)
            .about("На время набора в полном экране, и шире обычного",
                    "While typing in fullscreen, and wider than usual")
            .look(SettingsPreview.INPUT, SettingsPreview.I_RAISED);

    /** Bug fix: Twitch keeps the chat input focused after the keyboard closes, its cursor blinks on. */
    public static final Toggle IDLE_INPUT_CURSOR = new Toggle("idle_input_cursor", "Без мигающего курсора", "No blinking cursor", false, true)
            .about("После закрытия клавиатуры. Android 11+",
                    "After the keyboard closes. Android 11+")
            .look(SettingsPreview.INPUT, SettingsPreview.I_CURSOR).asNew("0.3.2-alpha");

    public static final Toggle NATIVE_SCREENS = new Toggle("native_screens", "Нативные страницы каналов и категорий",
            "Native channel and category pages", true, true)
            .about("В офлайн-чате работают сторонние смайлы и значки", "Third-party emotes and badges work in offline chat")
            .compare("Twitch может открыть чат без смайлов мода", "Чат открывается со смайлами мода",
                    "Twitch may open chat without mod emotes", "Chat opens with mod emotes")
            .note("Главная лента не меняется. Ручной выбор вида страницы канала в разделе «Оформление приложения» имеет приоритет.",
                    "The home feed stays the same. A channel page type selected manually in App appearance takes priority.")
            .asNew("0.5.64-beta");

    /** Bug fix: 31.9.0 defers the one global chat badge load on a cold start until a launch trace the RN home may never end. */
    public static final Toggle GLOBAL_BADGES_NOW = new Toggle("global_badges_now", "Значки сразу после запуска", "Badges right after launch", true, true)
            .about("VIP, модератор, стример, Prime",
                    "VIP, moderator, broadcaster, Prime")
            .compare("После холодного старта в чате нет общих значков, только сабовые",
                    "Значки на месте с первого сообщения",
                    "After a cold start chat has no global badges, only sub ones",
                    "Badges are there from the first message")
            .asNew("0.3.3-alpha");

    /** Bug fix: the layout picker's labels (Classic split, Vertical view) take the taps meant for pause (VerticalOverlayPatch). */
    public static final Toggle LAYOUT_PICKER_ICONS = new Toggle("layout_picker_icons",
            "Пауза под кнопками макета", "Pause under the layout buttons", false, true)
            .about("Стримы с вертикальным форматом", "Streams with a vertical format")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_LAYOUT)
            .asNew("0.5.10-beta");
    /** Twitch's Audio Only mode has no mute button: a muted player stayed silent (issue #10). */
    public static final Toggle AUDIO_ONLY_UNMUTE = new Toggle("audio_only_unmute",
            "Звук в режиме «Только звук»", "Sound in Audio Only", false, true)
            .about("Если плеер был без звука, а кнопки звука в этом режиме нет",
                    "If the player was muted: the mode has no mute button")
            .compare("Без звука, включить нечем", "Звук включается вместе с режимом",
                    "Silent, nothing to unmute it with", "Sound comes on with the mode")
            .asNew("0.5.30-beta");
    /**
     * Keeps Twitch's Eppo flag Android-Media3-Session off (ExperimentHook): with it on (half the users since 2026-10-26) the
     * system player in the notification shade comes from a Media3 session without Twitch's back 10 / forward 30 buttons.
     */
    public static final Toggle NOTIFICATION_SEEK = new Toggle("notification_seek",
            "Перемотка в уведомлении плеера", "Seek buttons in the player notification", true, true)
            .about("Кнопки «назад на 10 секунд» и «вперёд на 30» у видео в шторке",
                    "Back 10 seconds and forward 30 for videos in the notification shade")
            .note("Twitch проверяет новый плеер в шторке у половины пользователей, в нём этих кнопок нет. Исправление оставляет "
                            + "старый. Свой выбор на странице «Эксперименты» (Android-Media3-Session) главнее.",
                    "Twitch is testing a new notification player on half of the users, and it has no such buttons. The fix keeps "
                            + "the old one. Your own choice on the Experiments page (Android-Media3-Session) wins.")
            .asNew("0.5.37-beta");
    /** Twitch's "Message Copied!" toast after Copy (ChatCopySend.copiedToast). */
    public static final Toggle NO_COPY_TOAST = new Toggle("no_copy_toast",
            "Без «Сообщение скопировано»", "No \"Message Copied!\"", false, true)
            .about("Не показывать уведомление после «Копировать» и «Копировать и отправить»",
                    "No toast after Copy and Copy and send")
            .compare("После копирования всплывает «Сообщение скопировано»", "Без уведомления",
                    "\"Message Copied!\" pops up after a copy", "No toast")
            .note("На Android 13 и новее система сама показывает, что скопировано. На Android 12 и старше уведомление "
                            + "остаётся после «Копировать», но не после «Копировать и отправить».",
                    "Android 13 and newer shows its own confirmation of a copy. On Android 12 and older the toast stays after "
                            + "Copy, but not after Copy and send.")
            .asNew("0.5.38-beta");
    /** Twitch's layouts keep the screen on while the theatre is open, paused or not (LiveScreenOn, PR #50). */
    public static final Toggle SCREEN_OFF_PAUSED = new Toggle("screen_off_paused",
            "Экран гаснет на паузе", "Screen turns off when paused", false, true)
            .about("По тайм-ауту экрана Android, если стрим или видео на паузе или закончилось",
                    "On the Android screen timeout when a stream or video is paused or over")
            .compare("Пока открыт плеер, экран не гаснет никогда", "Экран гаснет, когда видео стоит",
                    "The screen never turns off while the player is open", "The screen turns off when the video stops")
            .note("Стрим без звука держит экран, как в Twitch.", "A muted stream keeps the screen on, as in Twitch.")
            .asNew("0.5.38-beta");
    /** Overlays over the player go transparent in picture-in-picture (PipOverlays). */
    public static final Toggle PIP_PLAYBACK_STATE = new Toggle("fix_pip_playback_state", "Кнопка воспроизведения в PiP", "PiP playback button", false, true)
            .about("Обновлять кнопку в маленьком окне, когда звук забирает другое приложение",
                    "Update the button in the small window when another app takes audio focus")
            .compare("На паузе всё ещё видна кнопка паузы", "На паузе видна кнопка воспроизведения",
                    "Pause still shows after playback pauses", "Play shows after playback pauses").asNew("0.5.52-beta");
    public static final Toggle PIP_CLEAN_VIDEO = new Toggle("pip_clean_video",
            "Только видео в окне PiP", "Only the video in picture-in-picture", false, true)
            .about("Уведомления о серии просмотров и другие плашки не закрывают маленькое окно",
                    "Watch streak notices and other callouts don't cover the small window")
            .compare("Плашки поверх видео в окне", "В окне только видео",
                    "Callouts over the video in the window", "Only the video in the window")
            .asNew("0.5.34-beta");
    /** VOD chat emote ranges from UTF-8 bytes to chars (VodChatEmotes). */
    public static final Toggle VOD_CHAT_EMOTES = new Toggle("vod_chat_emotes",
            "Эмоуты Twitch в чате VOD", "Twitch emotes in VOD chat", false, true)
            .about("Эмоут после русского текста или эмодзи оставался словом",
                    "An emote after Cyrillic text or an emoji stayed a word")
            .compare("«Привет Kappa» - Kappa словом", "Kappa картинкой, как в браузере",
                    "\"Привет Kappa\": Kappa as a word", "Kappa as a picture, as in the browser")
            .note("Сервер Twitch даёт место эмоута в байтах, а приложение считает символы. Ошибка есть и в Twitch без мода.",
                    "Twitch's server gives an emote's place in bytes, the app counts characters. The stock app has the bug too.")
            .asNew("0.5.17-beta");

    /** Landscape side chat at half the screen while a poll or prediction is open in it (UiHider). */
    public static final Toggle WIDE_CHAT_PANELS = new Toggle("wide_chat_panels", "Широкий чат для опросов", "Wide chat for polls", false)
            .about("Боковой чат расширяется, пока открыт опрос или прогноз",
                    "The side chat widens while a poll or prediction is open")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_WIDE_PANEL);
    /** Landscape side chat as a column over a full-width video, background opacity from TheatreSettings (TheatreDividerHook). */
    public static final Toggle CHAT_OVER_VIDEO = new Toggle("chat_over_video", "Чат поверх видео", "Chat over the video", false)
            .about("Видео на всю ширину, боковой чат лежит на нём полупрозрачной колонкой",
                    "The video takes the full width, the side chat lies on it as a see-through column")
            .compare("Видео сжато слева, справа колонка чата на чёрном", "Видео на весь экран, чат справа поверх него",
                    "The video is squeezed to the left, the chat column on black", "The video fills the screen, the chat on top of it on the right")
            .note("Режим «Чат рядом». Нажатие на полоску между видео и чатом открывает этот переключатель и прозрачность прямо в плеере. Пока видны кнопки плеера, они поверх чата. Во время рекламы «картинка в картинке» и в записях - обычная колонка.",
                    "The Chat next to video mode. A tap on the strip between the video and the chat opens this switch and the opacity right in the player. While the player buttons show, they're above the chat. During picture-by-picture ads and in VODs it's the usual column.")
            .asNew("0.5.17-beta");

    /**
     * Bug fix: IVS only treats a master URL containing "://usher.ttvnw.net" as
     * a Twitch channel (low latency, prefetch); VAFT's local URL lost that.
     */
    public static final Toggle VAFT_LOW_LATENCY = new Toggle("vaft_low_latency", "Низкая задержка без рекламы", "Low latency with ad blocking", false, true)
            .about("Выключите, если стримы перестали запускаться",
                    "Turn it off if streams stop starting")
            .compare("С блокировкой рекламы стрим идёт на несколько секунд позже",
                    "Задержка такая же, как без блокировки",
                    "With ad blocking the stream runs a few seconds late",
                    "Latency is the same as without ad blocking");

    /** A label on the video while VAFT replaces or cuts an ad break (ads/AdBreakLabel). */
    public static final Toggle VAFT_BLOCKING_LABEL = new Toggle("vaft_blocking_label", "Показывать плашку блокировки", "Show the ad blocking label", false)
            .about("Надпись на видео, пока идёт подмена",
                    "A label on the video during an ad break")
            .look(SettingsPreview.PLAYER, SettingsPreview.P_AD_LABEL);

    /** Diagnostics: the detailed VAFT log file (ads/VaftLog), for freeze reports. */
    public static final Toggle VAFT_LOG = new Toggle("vaft_log", "Лог блокировки рекламы", "Ad blocking log", false)
            .about("Плеер, смена каналов и загрузка эмоутов. Файл в Загрузках, без токенов",
                    "Player, channel switches and emote loading. A file in Downloads, no tokens");

    /** Diagnostics: UI frames, our hooks' cost and main-thread stalls to a file (UiStallLog). */
    public static final Toggle BAN_DIAG_LOG = new Toggle("ban_diag_log", "Лог банов и удалений", "Bans and deletions log", false)
            .about("Для отчёта о пропавших сообщениях. Файл в Загрузках",
                    "For reports of vanished messages. A file in Downloads")
            .asNew("0.4.7-alpha");
    public static final Toggle UI_STALL_LOG = new Toggle("ui_stall_log", "Лог подвисаний", "UI stall log", false)
            .about("Для отчёта о подвисаниях и паузах плеера. Файл в Загрузках",
                    "For lag and player pause reports. A file in Downloads");

    /** Bug fix: a re-signed app fails Play Integrity, and Twitch then refuses login (FixLoginPatch). */
    public static final Toggle FIX_LOGIN = new Toggle("fix_login", "Вход с изменённым приложением", "Signing in on a modified app", true, true)
            .about("Убирает ошибку «This app version/OS is not currently supported»",
                    "Removes the \"This app version/OS is not currently supported\" error")
            .compare("Twitch проверяет приложение через Play Integrity и может отказать во входе",
                    "Проверка не отправляется",
                    "Twitch checks the app through Play Integrity and can refuse the login",
                    "The check is not sent");

    public static final Toggle BLOCK_DISPLAY_ADS = new Toggle("block_display_ads", "Баннеры и спонсорские карточки", "Banners and sponsored cards", false)
            .about("Реклама в ленте и спонсорское оформление каналов",
                    "Ads in the feed and sponsored channel skins")
            .look(SettingsPreview.HOME, SettingsPreview.H_ADS)
            .note("Display-реклама, headliner над «Отслеживаемым», промо-карточки, скины каналов и плашка «Includes Paid Promotion» на плеере.",
                    "Display ads, the headliner above Following, sponsored cards, channel skins and the \"Includes Paid Promotion\" label on the player.");

    public static final Toggle HIDE_BOTS = new Toggle("hide_bots", "Боты", "Bots", false)
            .about("Nightbot, StreamElements и боты канала из BTTV",
                    "Nightbot, StreamElements and channel bots from BTTV")
            .look(SettingsPreview.CHAT, SettingsPreview.C_BOTS);

    public static final Toggle RTE_FRIENDS = new Toggle("rte_friends", "Сообщать, что смотрю", "Share what I watch", false)
            .about("Друзья RTE видят ваш стрим",
                    "RTE friends see your stream")
            .asNew("0.4.0-alpha");
    public static final Toggle FRIEND_BUTTON = new Toggle("friend_button", "Кнопка в карточке зрителя", "Button on the viewer card", false)
            .about("Добавить в друзья RTE из чата",
                    "Add an RTE friend from the chat")
            .compare("В друзья добавляют только на сайте",
                    "В карточке зрителя кнопка «Добавить в друзья» и статус заявки",
                    "Friends are added on the website only",
                    "The viewer card has an \"Add friend\" button and the request status")
            .note("Кнопка открывает ext.rte.net.ru/friends, заявка подтверждается там.",
                    "The button opens ext.rte.net.ru/friends, the request is confirmed there.")
            .asNew("0.5.2-beta");
    public static final Toggle CHAT_PROXY = new Toggle("chat_proxy", "Чат через прокси", "Chat through a proxy", true)
            .about("Если чат Twitch не подключается",
                    "If Twitch chat won't connect")
            .compare("Чат подключается напрямую к Twitch",
                    "Чат идёт через прокси ReYohoho, а если он недоступен - напрямую",
                    "Chat connects to Twitch directly",
                    "Chat goes through the ReYohoho proxy, and directly while it is down")
            .asNew("0.4.0-alpha");
    /** Twitch's "Cookies and ad preferences" dialog at start (PromotionsPatch: ConsentDataUpdated). */
    public static final Toggle HIDE_COOKIE_CONSENT = new Toggle("hide_cookie_consent", "Окно про cookie", "Cookie dialog", false)
            .about("«Файлы cookie и предпочтения рекламы» при запуске",
                    "\"Cookies and ad preferences\" at start")
            .compare("При запуске окно с кнопками «Принять», «Настроить», «Отклонить»",
                    "Окна нет, Twitch не получает ни согласия, ни отказа",
                    "At start a dialog with Accept, Customize and Decline",
                    "No dialog, Twitch gets neither consent nor refusal")
            .note("Выбор, сделанный раньше, остаётся. Где Twitch это показывает, выбор есть и в его настройках: «Файлы cookie и предпочтения рекламы».",
                    "A choice made earlier stays. Where Twitch shows it, the choice is also in its settings: \"Cookies and ad preferences\".")
            .asNew("0.5.14-beta");

    public static final Toggle BLOCK_TRACKERS = new Toggle("block_trackers", "Блокировать трекеры", "Block trackers", true)
            .about("Comscore, Sentry, Crashlytics, Open Measurement",
                    "Comscore, Sentry, Crashlytics, Open Measurement")
            .compare("Приложение отправляет статистику сторонним сервисам",
                    "Эти отправки заблокированы",
                    "The app sends statistics to third-party services",
                    "These are blocked");

    /** Chat group in the menu. */
    public static final Toggle FIRST_MESSAGE = new Toggle("first_message", "Первое сообщение зрителя", "A viewer's first message", false)
            .about("Выделяет того, кто пишет на канале впервые",
                    "Marks someone writing on the channel for the first time")
            .look(SettingsPreview.CHAT, SettingsPreview.C_FIRST);

    public static final Toggle FFZ_BADGES = new Toggle("ffz_badges", "FrankerFaceZ", "FrankerFaceZ", false)
            .look(SettingsPreview.CHAT, SettingsPreview.C_BADGE_FFZ);
    public static final Toggle CHATTERINO_BADGES = new Toggle("chatterino_badges", "Chatterino", "Chatterino", false)
            .look(SettingsPreview.CHAT, SettingsPreview.C_BADGE_CHATTERINO);
    public static final Toggle DANKCHAT_BADGES = new Toggle("dankchat_badges", "DankChat", "DankChat", false)
            .look(SettingsPreview.CHAT, SettingsPreview.C_BADGE_DANKCHAT);
    public static final Toggle CHATSEN_BADGES = new Toggle("chatsen_badges", "Chatsen", "Chatsen", false)
            .look(SettingsPreview.CHAT, SettingsPreview.C_BADGE_CHATSEN);
    public static final Toggle HOMIES_BADGES = new Toggle("homies_badges", "Chatterino Homies", "Chatterino Homies", false)
            .about("Личные значки зрителей",
                    "Viewers' personal badges")
            .look(SettingsPreview.CHAT, SettingsPreview.C_BADGE_HOMIES);

    public static final Toggle EMOTE_INPUT_IMAGES = new Toggle("emote_input_images", "Картинки в поле ввода", "Images in the chat input", false)
            .about("Эмоуты видно ещё до отправки",
                    "Emotes show before you send")
            .look(SettingsPreview.INPUT, SettingsPreview.I_IMAGES)
            .note("7TV, BTTV, FFZ и эмоуты Twitch, которые можно отправить с этого аккаунта.",
                    "7TV, BTTV, FFZ and the Twitch emotes this account can send.")
            .asNew("0.5.2-beta");

    /** The global 7TV/BTTV/FFZ sets stay loaded, lookups just skip them (EmoteCache.globalSets). */
    public static final Toggle NO_GLOBAL_EMOTES = new Toggle("no_global_emotes", "Только эмоуты канала", "Channel emotes only", false)
            .about("Без глобальных 7TV, BTTV и FFZ: в чате, подсказках и панели только наборы канала",
                    "No global 7TV, BTTV and FFZ: chat, suggestions and the panel show the channel's sets only")
            .note("Канал без своих 7TV, BTTV или FFZ остаётся без этих разделов в панели. Панель обновится при следующем открытии канала.",
                    "A channel without its own 7TV, BTTV or FFZ emotes has no such sections in the panel. The panel updates on the next channel you open.")
            .look(SettingsPreview.PICKER, SettingsPreview.K_NO_GLOBAL)
            .asNew("0.5.14-beta");

    public static final Toggle FFZ_GIANT_EMOTES = new Toggle("ffz_giant_emotes", "Гигантские эмоуты", "Giant emotes", false)
            .about("Эмоут за награду FFZ:GE крупным планом",
                    "An emote from an FFZ:GE reward, large")
            .look(SettingsPreview.CHAT, SettingsPreview.C_GIANT);

    public static final Toggle EMOTE_FAVORITES = new Toggle("emote_favorites", "Избранные эмоуты", "Favorite emotes", false)
            .about("Долгое нажатие на эмоут в панели, сабовые тоже",
                    "Long press an emote in the panel, sub ones too")
            .look(SettingsPreview.PICKER, SettingsPreview.K_FAVORITES);
    public static final Toggle EMOTE_FAVORITES_PER_CHANNEL = new Toggle("emote_favorites_per_channel", "Своё избранное на каждом канале", "Separate favorites per channel", false)
            .compare("Один список на все каналы",
                    "На каждом канале свой список",
                    "One list for all channels",
                    "Each channel has its own list");
    public static final Toggle FAVORITES_FIRST_AUTOCOMPLETE = new Toggle("favorites_first_autocomplete", "Избранные первыми в подсказках", "Favorites first in suggestions", false)
            .look(SettingsPreview.PICKER, SettingsPreview.K_FIRST);
    public static final Toggle FREQUENT_EMOTES = new Toggle("frequent_emotes", "Учитывать подсказки в «Часто используемых»", "Count suggestions in Frequently Used", false)
            .about("Эмоуты Twitch, отправленные из подсказки, тоже попадут в этот раздел",
                    "Twitch emotes sent from a suggestion land there too")
            .look(SettingsPreview.PICKER, SettingsPreview.K_FREQUENT);
    public static final Toggle PICKER_NO_STICKY_HEADERS = new Toggle("picker_no_sticky_headers", "Без закреплённых заголовков", "No sticky headers", false)
            .about("Заголовок раздела уезжает вместе с эмоутами",
                    "A section title scrolls away with its emotes")
            .look(SettingsPreview.PICKER, SettingsPreview.K_STICKY);
    /** Bug fix: with the picker sheet open, a tap on Send or the chat input only closed the sheet. */
    public static final Toggle PICKER_OUTSIDE_TAP = new Toggle("picker_outside_tap", "Кнопки при открытых эмоутах", "Buttons with emotes open", false, true)
            .about("«Отправить» и поле ввода работают с первого нажатия",
                    "Send and the chat input work on the first tap")
            .compare("Первое нажатие только закрывает панель эмоутов",
                    "Сообщение уходит сразу, поле ввода открывает клавиатуру",
                    "The first tap only closes the emote panel",
                    "The message goes right away, the input opens the keyboard");

    public static final Toggle AUTOMOD_CHAT = new Toggle("automod_chat", "AutoMod в чате", "AutoMod in chat", false)
            .about("Для модераторов: задержанные сообщения прямо в чате, с кнопками",
                    "For moderators: held messages right in chat, with buttons")
            .look(SettingsPreview.CHAT, SettingsPreview.C_AUTOMOD).asNew("0.4.2-alpha");

    public static final Toggle MOD_ACTIONS = new Toggle("mod_actions", "Модерация из меню сообщения", "Moderation from the message menu", false)
            .about("Для модераторов: удалить, таймаут, бан и разбан по долгому нажатию",
                    "For moderators: delete, timeout, ban and unban on a long press")
            .look(SettingsPreview.MENU, SettingsPreview.M_MOD)
            .note("Как в reFrosty. Что можно удалить или забанить, решает Twitch: при отказе будет подсказка с причиной.",
                    "As in reFrosty. Twitch decides what may be deleted or banned: a refusal shows the reason.")
            .asNew("0.5.10-beta");

    public static final Toggle VOD_STICKY_SCROLL = new Toggle("vod_sticky_scroll", "Не сбрасывать прокрутку в записях", "Keep scroll position in VODs", false)
            .about("Чат записи не уезжает вниз, пока вы читаете выше",
                    "A VOD's chat stays put while you read higher up")
            .compare("Каждая пачка сообщений возвращает чат записи вниз",
                    "Автопрокрутка работает только у конца",
                    "Each batch of messages takes a VOD's chat back down",
                    "Autoscroll only works near the bottom").asNew("0.4.2-alpha");

    /** Twitch's chat SDK hands messages to the UI in batches once a second (ChatBatchingPatch). */
    public static final Toggle CHAT_REALTIME = new Toggle("chat_realtime", "Сообщения без пачек", "Messages without batches", false)
            .about("Сразу, по одному, как в веб-версии",
                    "Right away, one by one, as on the web")
            .look(SettingsPreview.CHAT, SettingsPreview.C_REALTIME)
            .asNew("0.4.11-alpha");

    /** Issue #60: the chat rules state's willShowRules (ChatRulesPatch -> LiveChatHook.chatRules). */
    public static final Toggle SKIP_CHAT_RULES = new Toggle("skip_chat_rules", "Без окна «Правила чата»", "No \"Chat rules\" sheet",
            false)
            .about("Не показывать правила канала при первом нажатии на поле ввода",
                    "The channel's rules don't pop up on the first tap on the chat field")
            .note("Правила канала от этого не отменяются: модераторы банят по ним как раньше",
                    "The channel's rules still apply: moderators ban by them as before")
            .asNew("0.5.39-beta");

    public static final Toggle NEW_MESSAGES_COUNT = new Toggle("new_messages_count", "Счётчик новых сообщений", "New message count", false)
            .about("Сколько пришло, пока вы читаете выше", "How many came in while you read higher up")
            .look(SettingsPreview.CHAT, SettingsPreview.C_NEW_COUNT)
            .note("Считаются сообщения канала, пришедшие по IRC: скрытые фильтрами тоже.",
                    "Counts the channel's messages as they come over IRC, filtered ones included.")
            .asNew("0.5.10-beta");

    public static final Toggle PREDICTION_ALL_IN = new Toggle("prediction_all_in", "Ва-банк в прогнозе",
            "All-in predictions", false)
            .about("Кнопка максимальной ставки с подтверждением исхода и суммы",
                    "A maximum-stake button with confirmation of the outcome and amount")
            .compare("Сумму нужно вводить вручную", "Кнопка «Ва-банк» предлагает максимальную доступную ставку",
                    "The amount must be typed manually", "All in offers the maximum available stake")
            .note("Не больше остатка лимита 250 000 баллов на прогноз. Без подтверждения баллы не тратятся",
                    "Up to the remaining 250,000-point limit per prediction. Points are not spent without confirmation")
            .asNew("0.5.57-beta");

    public static final Toggle REWARD_STATUS = new Toggle("reward_status", "Кулдаун наград за баллы", "Reward cooldowns", false)
            .about("Таймер на иконке награды, ❌ если она закончилась",
                    "A timer on the reward's icon, ❌ if it's out of stock")
            .compare("Что награда недоступна, видно только после нажатия",
                    "Видно сразу, ещё до нажатия",
                    "You only learn a reward is unavailable by tapping it",
                    "You see it right away, before tapping")
            .asNew("0.5.6-beta");

    /** DeletedMessagesHook.tintRow; colour and opacity in ChatSettings. */
    public static final Toggle DELETED_BACKGROUND = new Toggle("deleted_background", "Фон удалённых", "Deleted message background", false)
            .about("Строка закрашивается целиком, вместе с ником, как в браузере",
                    "The whole row is tinted, name included, as on the web")
            .look(SettingsPreview.CHAT, SettingsPreview.C_DELETED_BG)
            .asNew("0.5.7-beta");

    public static final Toggle CHAT_SYNC = new Toggle("chat_sync", "Чат вровень со стримом", "Chat in step with the stream", false)
            .about("Сообщения ждут задержку видео",
                    "Messages wait for the video's delay")
            .compare("Чат реагирует на то, чего на видео ещё не было",
                    "Сообщение появляется, когда видео дошло до того же момента",
                    "Chat reacts to what the video hasn't shown yet",
                    "A message shows up when the video reaches the same moment")
            .note("Задержка берётся у плеера и добавляется к задержке чата канала. Свои сообщения не ждут. Только трансляции.",
                    "The delay comes from the player and adds to the channel's chat delay. Your own messages don't wait. Live only.")
            .asNew("0.5.2-beta");

    public static final Toggle COLORED_ME = new Toggle("colored_me", "Цветные /me", "Coloured /me", false)
            .about("Текст /me цветом ника",
                    "/me text in the nick's colour")
            .look(SettingsPreview.CHAT, SettingsPreview.C_ME).asNew("0.4.11-alpha");
    public static final Toggle USER_HISTORY = new Toggle("user_history", "История сообщений зрителя", "A viewer's message history", false)
            .about("В его карточке: что он писал, пока чат открыт",
                    "On their card: what they wrote while the chat was open")
            .look(SettingsPreview.MENU, SettingsPreview.M_HISTORY)
            .asNew("0.4.18-alpha");
    public static final Toggle REPLY_THREADS = new Toggle("reply_threads", "Ветка ответов", "Reply threads", false)
            .about("Нажатие на «В ответ ...» над сообщением показывает всю ветку",
                    "A tap on \"Replying to ...\" above a message shows the whole thread")
            .compare("Нажатие на ответ открывает карточку автора",
                    "Нажатие на «В ответ ...» открывает первое сообщение и все ответы на него",
                    "A tap on a reply opens its author's card",
                    "A tap on \"Replying to ...\" opens the first message and every reply to it")
            .note("Открывается ветка самого Twitch, та же, что по долгому нажатию > «Ответить». В горизонтальном режиме ответ - плашка с ником внутри сообщения, нажимать на неё. В оверлее чата не работает",
                    "It opens Twitch's own thread, the same as a long press > Reply. In landscape a reply is a pill with the name inside the message: tap it. Doesn't work in the chat overlay")
            .asNew("0.5.22-beta");
    public static final Toggle SWIPE_PASTE = new Toggle("swipe_paste", "Вставить свайпом вправо", "Swipe right to paste", false)
            .about("Вставить текст сообщения в поле чата", "Paste the message text into the chat input")
            .compare("Копирование через меню сообщения", "Свайп вправо вставляет текст для отправки",
                    "Copy from the message menu", "Swipe right to insert the text before sending").asNew("0.5.52-beta");
    public static final Toggle SWIPE_REPLY = new Toggle("swipe_reply", "Ответ свайпом", "Swipe to reply", false)
            .about("Смахните сообщение влево, чтобы ответить на него",
                    "Swipe a message left to reply to it")
            .compare("Ответить можно только через долгое нажатие > «Ответить»",
                    "Сообщение, смахнутое влево, сразу становится ответом",
                    "Replying takes a long press > Reply",
                    "Swiping a message left starts a reply to it")
            .note("Делает то же, что «Ответить» в меню сообщения: на ответ в ветке откроется ветка. Только чат трансляции, в оверлее чата не работает",
                    "Does what Reply in the message menu does: on a reply in a thread, the thread opens. Live chat only, not in the chat overlay")
            .asNew("0.5.35-beta");
    public static final Toggle ROBOTTY_HISTORY = new Toggle("robotty_history", "Больше истории чата", "More chat history", false)
            .about("Сообщения до вашего входа - из сервиса Robotty: в самом чате и в карточке зрителя",
                    "Messages from before you came in, from the Robotty service: in the chat and on a viewer card")
            .compare("Чат начинается с короткой истории Twitch, карточка помнит только то, что пришло при вас",
                    "Чат начинается с последних 200 сообщений, в карточке - до 800 последних сообщений канала",
                    "The chat starts with Twitch's short history, a card knows only what came while you were there",
                    "The chat starts with the last 200 messages, a card has up to the channel's last 800")
            .note("Имя канала уходит стороннему сервису recent-messages.robotty.de (через прокси эмоутов RTE, если он включён), когда вы открываете чат или карточку зрителя. Если сервис не ответил за 4 секунды, остаётся история Twitch",
                    "The channel's name goes to the third-party service recent-messages.robotty.de (through the RTE emote proxy when it's on) when you open a chat or a viewer card. If it doesn't answer within 4 seconds, Twitch's history stays")
            .asNew("0.5.22-beta");
    public static final Toggle COMPACT_CHAT_ROWS = new Toggle("compact_chat_rows", "Убрать интервалы между сообщениями", "Remove gaps between messages", false)
            .about("Убрать вертикальные отступы обычных сообщений чата", "Remove the vertical padding of regular chat messages")
            .compare("Между сообщениями есть промежутки", "Сообщения прилегают друг к другу",
                    "Space between messages", "Messages next to each other").asNew("0.5.52-beta");
    public static final Toggle CHAT_ALTERNATING = new Toggle("chat_alternating", "Чередование строк", "Alternating rows", false)
            .about("Строки через одну темнее",
                    "Every other row is darker")
            .look(SettingsPreview.CHAT, SettingsPreview.C_ALT).asNew("0.4.18-alpha");
    public static final Toggle CHAT_OFF = new Toggle("chat_off", "Чат выключен", "Chat off", false)
            .about("Для слабых телефонов: чат не рисуется, пока не попросите",
                    "For slow phones: the chat isn't drawn until you ask for it")
            .compare("Чат под плеером и сбоку в полном экране, со смайлами",
                    "На месте чата «Чат выключен · Показать», в полном экране видео на всю ширину",
                    "The chat under the player and beside it in full screen, with emotes",
                    "\"Chat is off · Show\" in the chat's place, the video takes the full width in full screen")
            .note("Включить чат до перезапуска приложения: «Показать» на его месте или кнопка чата на плеере. Чат при этом "
                            + "подключён: баллы, упоминания и мод-логи работают. Не действует в вертикальном виде",
                    "To turn the chat on until the app restarts: Show in its place or the chat button on the player. The chat "
                            + "stays connected: points, mentions and mod logs work. Vertical view isn't covered")
            .asNew("0.5.29-beta");
    public static final Toggle CHAT_PINCH_TEXT = new Toggle("chat_pinch_text", "Размер щипком", "Pinch to resize", false)
            .about("Двумя пальцами прямо в чате, как фото",
                    "With two fingers right in the chat, like a photo")
            .compare("Размер текста - только здесь, в настройках",
                    "Щипок по чату меняет размер на лету",
                    "Text size is set only here, in the settings",
                    "A pinch on the chat changes it on the fly")
            .note("Шаги те же, что у «Размера текста». Значки уже показанных сообщений меняются, когда сообщение перерисуется",
                    "The same steps as Text size. Badges of messages already shown change when the message is drawn again")
            .asNew("0.5.22-beta");
    public static final Toggle COLORED_MENTIONS = new Toggle("colored_mentions", "Цветные упоминания", "Coloured mentions", false)
            .about("@ник цветом и раскраской этого зрителя, если он уже писал",
                    "@nick in that viewer's colour and paint, once they have written")
            .look(SettingsPreview.CHAT, SettingsPreview.C_COLOR_MENTION)
            .asNew("0.4.11-alpha");
    public static final Toggle BARE_MENTIONS = new Toggle("bare_mentions", "Упоминания без @", "Mentions without @", false, true)
            .about("Реагировать и на ник без @ в тексте сообщения", "Also detect your nick without @ in messages")
            .compare("Только @ник", "@ник или ник", "Only @nick", "@nick or nick")
            .note("Логин или отображаемое имя целиком, без учёта регистра. Подсветка, звук и вибрация включаются отдельно.",
                    "Matches your whole login or display name regardless of case. Highlight, sound and vibration have separate switches.")
            .asNew("0.5.64-beta");
    public static final Toggle REPLY_ALERTS = new Toggle("reply_alerts", "Ответы вам", "Replies to you", false)
            .about("Как упоминание: подсветка, вибрация и звук, что из них включено",
                    "Like a mention: highlight, vibration and sound, whichever is on")
            .look(SettingsPreview.CHAT, SettingsPreview.C_REPLY).asNew("0.5.5-beta");

    public static final Toggle COPY_SEND = new Toggle("copy_send", "«Копировать и отправить»", "\"Copy and send\"", false)
            .about("Новый пункт в меню по долгому нажатию на сообщение",
                    "A new item in a message's long-press menu")
            .look(SettingsPreview.MENU, SettingsPreview.M_COPY_SEND);
    /** Twitch's "This link will take you to ..." dialog before opening a link. */
    public static final Toggle NO_LINK_DISCLAIMER = new Toggle("no_link_disclaimer", "Ссылки без предупреждения", "Links without a warning", false)
            .about("Не спрашивать «Эта ссылка ведёт на...»",
                    "Skip \"This link goes to...\"")
            .look(SettingsPreview.MENU, SettingsPreview.M_LINK);

    public static final Toggle PREVENT_MOD_CLEAR = new Toggle("prevent_mod_clear", "Не очищать чат", "Keep chat on /clear", false)
            .about("Сообщения остаются, когда модератор чистит чат",
                    "Messages stay when a moderator clears chat")
            .look(SettingsPreview.CHAT, SettingsPreview.C_NO_CLEAR);

    /** IRC lines for every viewer; moderators also get who acted (PubSub). */
    public static final Toggle MOD_LOGS = new Toggle("mod_logs", "Мод-логи", "Mod logs", false)
            .about("Баны, таймауты и удаления строкой в чате. Модераторы видят, кто это сделал",
                    "Bans, timeouts and deletions as chat lines. Moderators see who did it")
            .look(SettingsPreview.CHAT, SettingsPreview.C_MOD_LOG);

    public static final Toggle RAID_CARD = new Toggle("raid_card", "Строка о рейде", "Raid line", false)
            .about("Если вы пришли на канал вместе с рейдом",
                    "When you arrive with a raid")
            .look(SettingsPreview.CHAT, SettingsPreview.C_RAID);

    // Menu groups. Declared after every switch: an array initialised earlier would hold nulls.
    // The chat header switches became ChatHeaderSetting (keys migrated there).

    static final Toggle[] CHAT_FILTERS = {
            HIDE_BOTS, HIDE_NATIVE_GIFS, HIDE_ANNOUNCEMENTS, HIDE_SUB_NOTICES, HIDE_REDEMPTIONS, HIDE_MILESTONES, HIDE_NOTICE_STRIPE,
    };

    /** Other clients' chat badges; order = ThirdPartyBadges.URLS. */
    public static final Toggle[] THIRD_PARTY_BADGES = {
            FFZ_BADGES, CHATTERINO_BADGES, DANKCHAT_BADGES, CHATSEN_BADGES, HOMIES_BADGES,
    };

    /** Banners above chat. */
    static final Toggle[] BANNERS = {
            HIDE_HYPE_TRAIN, HIDE_PREDICTIONS, HIDE_POLLS, HIDE_RAID_BANNER, HIDE_SHOUTOUT, HIDE_DROPS_BANNER, HIDE_SHARED_CHAT,
            HIDE_GIFT_BANNERS,
    };

    /** Interface page sections, by where the thing is on screen (top to bottom). */
    static final Toggle[] UI_PLAYER = {
            HIDE_PLAYER_CAST, HIDE_PLAYER_SHARE, HIDE_PLAYER_CLIP, HIDE_PLAYER_FULLSCREEN, HIDE_PLAYER_MUTE, HIDE_PLAYER_ROTATE,
            HIDE_PLAYER_MINIMIZE, HIDE_PLAYER_SETTINGS, HIDE_FOLLOW_SUB, HIDE_UNFOLLOW,
            HIDE_MATURE_WARNING, HIDE_CHAT_MODE_POPUP,
    };
    /** The player's Options sheet, top to bottom; all of them hidden take the gear away too. */
    static final Toggle[] UI_OPTIONS = {
            HIDE_OPTIONS_QUALITY, HIDE_OPTIONS_VIEWING, HIDE_OPTIONS_SPEED, HIDE_OPTIONS_EXTERNAL, HIDE_OPTIONS_BROADCASTER,
    };
    /** After the whole-header choice (ChatHeaderSetting): the header row's elements, left to right, then their rows. */
    static final Toggle[] UI_CHAT_HEADER = {
            HIDE_CHAT_TITLE, HIDE_HEADER_BUTTONS, HIDE_GIFT_BUTTON, HIDE_EXTENSIONS, HIDE_LEADERBOARDS,
    };
    /** Only what the input page's live preview shows. */
    static final Toggle[] UI_CHAT_INPUT = {
            HIDE_BITS_BUTTON, HIDE_CHAT_SETTINGS_BUTTON, EMOTE_BUTTON_TYPING_ONLY, HIDE_POINTS_PORTRAIT, HIDE_POINTS_LANDSCAPE,
            POINTS_BALANCE_LANDSCAPE, POINTS_BALANCE_UNDER_ICON, LATENCY_HINT,
    };

    public static final Toggle CHANNEL_DROPS = new Toggle("channel_drops", "Drops канала", "Channel Drops", false)
            .about("Показать награды канала и свой прогресс в настройках чата Twitch", "Show channel rewards and your progress in Twitch chat settings")
            .compare("В настройках чата нет списка наград", "Награды и прогресс просмотра", "No rewards list in chat settings", "Rewards and watch progress")
            .asNew("0.5.52-beta");
    public static final Toggle CLIP_QUALITY = new Toggle("clip_playback_quality", "Качество клипа", "Clip quality", false)
            .about("Кнопка HD в плеере клипов позволяет выбрать разрешение и запоминает его для следующих клипов",
                    "Tap HD in the clip player to choose a resolution and remember it for the next clips")
            .compare("Качество выбирает Twitch", "Вы выбираете качество клипа", "Twitch picks the quality", "You choose the clip quality")
            .note("После включения откройте клип заново, чтобы увидеть все доступные разрешения",
                    "Reopen the clip after enabling this option to see all available resolutions")
            .asNew("0.5.52-beta");
    public static final Toggle STOP_CLOSED_CLIP = new Toggle("fix_stop_closed_clip", "Останавливать закрытый клип", "Stop a closed clip", false, true)
            .about("Остановить звук клипа при выходе из его плеера", "Stop clip audio when you leave its player")
            .compare("Два клипа могут звучать одновременно", "Слышен только открытый клип",
                    "Two clips can be audible at once", "Only the open clip is audible").asNew("0.5.51-beta");
    public static final Toggle CHAT_LINK_PIP = new Toggle("fix_chat_link_pip", "Картинка в картинке при открытии ссылки из чата", "Picture in picture for chat links", false, true)
            .about("Продолжайте смотреть трансляцию в маленьком окне, пока читаете страницу в браузере.",
                    "Keep watching in a small window while you read the page in your browser.")
            .compare("Браузер открывается, воспроизведение останавливается", "Видео играет поверх браузера",
                    "Opening the browser stops playback", "The video keeps playing over the browser")
            .note("Для этого нужен автоматический переход в PiP в Twitch и разрешение Android на картинку в картинке.",
                    "Requires automatic picture in picture in Twitch and the Android picture-in-picture permission.")
            .asNew("0.5.50-beta");

    public static final Toggle HIDE_CATEGORY_HEART = new Toggle("hide_category_heart", "Сердце категории", "Category heart", false)
            .about("Скрывает кнопку отслеживания в шапке открытой категории.", "Hides the follow button in the category header.")
            .compare("Рядом с названием категории есть сердце", "Остаётся название категории",
                    "A heart beside the category name", "Only the category name").asNew("0.5.50-beta");
    public static final Toggle HIDE_CATEGORY_SORT = new Toggle("hide_category_sort", "Сортировка внутри категории", "Sort inside a category", false)
            .about("Скрывает кнопку фильтров и сортировки рядом с вкладками открытой категории.",
                    "Hides the sort and filter button beside the tabs inside a category.")
            .compare("У вкладок категории есть кнопка сортировки", "Только вкладки категории",
                    "Category tabs with a sort button", "Only the category tabs").asNew("0.5.50-beta");
    public static final Toggle HIDE_BROWSE_STREAM_MORE = new Toggle("hide_browse_stream_more", "Меню карточек трансляций", "Live channel card menus", false)
            .about("Скрыть три точки у трансляций во вкладке «Просмотр»", "Hide the three dots on live channel cards in Browse")
            .compare("На карточке есть меню с тремя точками", "Карточка без меню",
                    "A three-dot menu on the card", "The card without its menu").asNew("0.5.51-beta");
    public static final Toggle HIDE_CATEGORY_MORE = new Toggle("hide_category_more", "Меню карточек категории", "Category card menus", false)
            .about("Скрывает три точки на карточках в открытой категории.", "Hides the three dots on cards inside a category.")
            .compare("На карточке есть меню с тремя точками", "Карточка без меню",
                    "A three-dot menu on the card", "The card without its menu").asNew("0.5.50-beta");

    /** Bug fixes (on by default), on their own page so they aren't switched off by accident. */
    static final Toggle[] FIXES = {NATIVE_SCREENS, NO_MANIFEST_CACHE, FRESH_RN_PREVIEWS, FEED_TAB_INDICATOR, ALL_FOLLOWED_CATEGORIES, LANDSCAPE_INPUT_VISIBLE, IDLE_INPUT_CURSOR,
            GLOBAL_BADGES_NOW, BADGES_ON_BASELINE, LAYOUT_PICKER_ICONS, AUDIO_ONLY_UNMUTE, FOLLOWING_CATEGORY_TAP, NOTIFICATION_SEEK, SCREEN_OFF_PAUSED, NO_COPY_TOAST, PIP_CLEAN_VIDEO, PIP_PLAYBACK_STATE, CHAT_LINK_PIP, STOP_CLOSED_CLIP, VOD_CHAT_EMOTES, VAFT_LOW_LATENCY, PICKER_OUTSIDE_TAP, FIX_LOGIN};

    private Toggles() {
    }

    public static boolean on(Toggle toggle) {
        try {
            Context context = AppContext.get();
            if (context == null) return false;
            SharedPreferences p = prefs(context);
            if ((toggle == HIDE_PREDICTIONS || toggle == HIDE_POLLS) && !p.contains(toggle.key))
                return p.getBoolean("hide_predictions", false);
            return p.getBoolean(toggle.key, toggle.defaultOn);
        } catch (Throwable t) {
            return false;
        }
    }

    static void set(Context context, Toggle toggle, boolean value) {
        prefs(context).edit().putBoolean(toggle.key, value).apply();
        if (toggle == VOD_UNMUTE && !value) VodTimeline.stop();
        if (toggle == OFFLINE_SORT && !value) OfflineChannelSort.stop();
        if (toggle == SEARCH_HISTORY && !value) {
            SettingsSearchHistory.clear(context);
        }
        if (toggle == UPDATE_AUTO_DOWNLOAD) ModUpdate.autoChanged(context);
        if (toggle == UPDATE_NOTIFY) {
            // The alarm was set only on the next app start, so a fresh "on" missed releases until then (issue #22).
            ModUpdate.schedule(context);
            ModUpdate.refresh();
        }
    }

    private static volatile SharedPreferences prefs;

    static SharedPreferences prefs(Context context) {
        // The same instance every Context returns (cached per file by the framework); skips its locked lookup.
        SharedPreferences p = prefs;
        if (p == null) {
            p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs = p;
        }
        return p;
    }
}
