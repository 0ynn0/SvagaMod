package tv.retwitch.mod.emotes;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.style.URLSpan;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tv.retwitch.mod.CrashReporter;
import tv.retwitch.mod.AppContext;
import tv.retwitch.mod.ChannelTracker;
import tv.retwitch.mod.ChatSettings;
import tv.retwitch.mod.FirstMessageHighlight;
import tv.retwitch.mod.SenderBodyMarker;
import tv.retwitch.mod.Toggles;
import tv.retwitch.mod.TwitchAuth;
import tv.retwitch.mod.UiHider;

/**
 * Twitch's structured @mention tokens and standalone nicknames share one alert path.
 * Only the message body is checked, before the sender, timestamp and badges are added.
 * A non-rendering span survives Twitch's row assembly and scrolling, so even a one-word
 * mention cannot highlight unrelated rows containing the same substring.
 */
public final class MentionHighlighter {

    private static final String TAG = "RTMention";

    /** Don't vibrate for messages processed within this window of a channel open (backlog). */
    private static final long HISTORY_GRACE_MS = 3000L;
    /** Floor between two buzzes, so a burst of mentions can't machine-gun the motor. */
    private static final long MIN_VIBRATE_INTERVAL_MS = 700L;

    private static volatile Names cachedNames;
    private static boolean watchingAccount;
    private static final SharedPreferences.OnSharedPreferenceChangeListener ACCOUNT = (prefs, key) -> {
        synchronized (MentionHighlighter.class) {
            cachedNames = null;
        }
    };
    /** The row model's {@code ReplyParentInfo} field. */
    private static Field replyField;
    /** The row being bound replies to the user, read once by {@link #applyHighlight}. UI thread. */
    private static boolean rowReply;

    /** The body builder can run away from the main thread. Both values belong to the same build. */
    private static final class BuildState {
        String messageId;
        boolean mentionsMe;
    }

    private static final ThreadLocal<BuildState> BUILD = ThreadLocal.withInitial(BuildState::new);
    private static final AlertGate ALERTS = new AlertGate();

    /** A reply and its body share one message id. Two people can send the exact same text. */
    static final class AlertGate {
        private long lastAlert = -MIN_VIBRATE_INTERVAL_MS;
        private final Map<String, Boolean> seen = new LinkedHashMap<String, Boolean>() {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > 128;
            }
        };

        synchronized boolean accept(String id, long now, long sinceOpen) {
            if (id != null && !id.isEmpty() && seen.put(id, Boolean.TRUE) != null) return false;
            if (sinceOpen < HISTORY_GRACE_MS || now - lastAlert < MIN_VIBRATE_INTERVAL_MS) return false;
            lastAlert = now;
            return true;
        }
    }

    private static final Object MENTION = new Object();
    private static final Object WORD = new Object();

    private MentionHighlighter() {
    }

    private static Names names() {
        Names cached = cachedNames;
        if (cached != null) return cached;
        synchronized (MentionHighlighter.class) {
            if (cachedNames == null) {
                if (!watchingAccount && AppContext.get() != null) {
                    TwitchAuth.watchAccount(ACCOUNT);
                    watchingAccount = true;
                }
                Names resolved = new Names(TwitchAuth.getUsername(), TwitchAuth.getDisplayName(), TwitchAuth.getUserId());
                if (watchingAccount) cachedNames = resolved;
                return resolved;
            }
            return cachedNames;
        }
    }

    private static boolean isMe(Object userId) {
        String me = names().id;
        return !me.isEmpty() && me.equals(userId);
    }

    /** Compiled once per account. Match the login and a localised display name as whole words. */
    static final class Names {
        final String login, display, id;
        private final Pattern pattern;

        Names(String login, String display, String id) {
            this.login = login;
            this.display = display;
            this.id = id;
            String alternatives = login.isEmpty() ? "" : Pattern.quote(login);
            if (!display.isEmpty() && !display.equalsIgnoreCase(login)) {
                alternatives += (alternatives.isEmpty() ? "" : "|") + Pattern.quote(display);
            }
            pattern = alternatives.isEmpty() ? null : Pattern.compile(
                    "(?<![\\p{L}\\p{N}\\p{M}_@/])@?(?:" + alternatives + ")(?![\\p{L}\\p{N}\\p{M}_@])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }

        boolean matchesToken(String name) {
            return !name.isEmpty() && (name.equalsIgnoreCase(login) || name.equalsIgnoreCase(display));
        }

        boolean inBody(CharSequence text, String sender) {
            if (pattern == null || text == null || !id.isEmpty() && id.equals(sender)) return false;
            Matcher match = pattern.matcher(text);
            while (match.find()) {
                if (text instanceof Spanned && ((Spanned) text).getSpans(match.start(), match.end(), URLSpan.class).length > 0) {
                    continue;
                }
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Token-based detection (injected into Twitch's chat body builder)
    // ------------------------------------------------------------------

    /**
     * Injected at the entry of Twitch's chat body builder (once per message):
     * clears the per-build "mentions me" flag before the token loop runs. Runs
     * inside Twitch's own code with no try/catch on the smali side -- must
     * never throw.
     */
    public static void beginMessage(String messageId) {
        try {
            BuildState state = BUILD.get();
            state.messageId = messageId;
            state.mentionsMe = false;
        } catch (Throwable t) {
            Log.w(TAG, "beginMessage failed", t);
            CrashReporter.report(TAG, "beginMessage failed", t);
        }
    }

    /**
     * Injected at the mention-token branch of the builder: {@code rawLogin} is
     * the token's target login (no '@'). Flips the per-build flag when it's the
     * logged-in user. Runs inside Twitch's own code -- must never throw.
     */
    public static void noteMention(String rawLogin) {
        try {
            if (rawLogin == null) {
                return;
            }
            if (names().matchesToken(rawLogin.trim())) BUILD.get().mentionsMe = true;
        } catch (Throwable t) {
            Log.w(TAG, "noteMention failed", t);
            CrashReporter.report(TAG, "noteMention failed", t);
        }
    }

    private static boolean marked(CharSequence text, Object marker) {
        return text instanceof Spanned && ((Spanned) text).getSpanStart(marker) >= 0;
    }

    // ------------------------------------------------------------------
    // Replies: Twitch strips a reply's "@parent" from its tokens (31.9.0
    // ac6.f), so noteMention never sees them. Ids, not logins: on that path
    // ReplyParentInfo.parentUserLogin holds the id too.
    // ------------------------------------------------------------------

    /** For each live chat message. Tags, not the row: rebinding a row while scrolling must not alert. Never throws. */
    public static void onChatMessage(Map<?, ?> tags) {
        try {
            if (tags != null && Toggles.on(Toggles.REPLY_ALERTS) && !"1".equals(String.valueOf(tags.get("historical")))
                    && isMe(tags.get("reply-parent-user-id")) && !isMe(tags.get("user-id"))) {
                Object id = tags.get("id");
                alert(id == null ? null : id.toString());
            }
        } catch (Throwable t) {
            Log.w(TAG, "onChatMessage failed", t);
            CrashReporter.report(TAG, "onChatMessage failed", t);
        }
    }

    /** At the entry of the message row bind. The row model has the parent, history rows included. Never throws. */
    public static void onRowBind(Object row) {
        rowReply = false;
        tv.retwitch.mod.ReplyThreads.onRowBind(null, null);
        try {
            boolean alerts = ChatSettings.isMentionHighlightEnabled() && Toggles.on(Toggles.REPLY_ALERTS);
            if (row == null || !alerts && !tv.retwitch.mod.ReplyThreads.wanted() && !Toggles.on(Toggles.SWIPE_REPLY) && !Toggles.on(Toggles.SWIPE_PASTE)) {
                return;
            }
            if (replyField == null) {
                for (Field f : row.getClass().getDeclaredFields()) {
                    if (f.getType().getName().endsWith(".ReplyParentInfo")) {
                        f.setAccessible(true);
                        replyField = f;
                    }
                }
            }
            Object reply = replyField == null ? null : replyField.get(row);
            tv.retwitch.mod.ReplyThreads.onRowBind(row, reply);
            rowReply = alerts && reply != null && isMe(reply.getClass().getMethod("getParentUserID").invoke(reply));
        } catch (Throwable t) {
            Log.w(TAG, "onRowBind failed", t);
            CrashReporter.report(TAG, "onRowBind failed", t);
        }
    }

    // ------------------------------------------------------------------
    // Consumers (hooked from EmoteChatHook)
    // ------------------------------------------------------------------

    /**
     * Per-row-bind: paints {@code textView}'s background with the highlight
     * colour if {@code text} contains a mention of the user, or
     * clears it to transparent otherwise (so a recycled row never keeps a
     * previous message's highlight). No-op when the feature is off.
     */
    public static void applyHighlight(TextView textView, CharSequence text) {
        try {
            if (textView == null) {
                Log.w(TAG, "applyHighlight: null textView");
                return;
            }
            tv.retwitch.mod.ReplyThreads.bindHeader(textView);
            boolean first = FirstMessageHighlight.isFirst();
            boolean reply = rowReply;
            rowReply = false;
            Terms terms = terms();
            // Leave Twitch's own row background alone unless one of our highlights is on.
            if (!ChatSettings.isMentionHighlightEnabled() && !Toggles.on(Toggles.FIRST_MESSAGE) && terms.isEmpty()) {
                return;
            }
            boolean mentioned = reply || ChatSettings.isMentionHighlightEnabled() && marked(text, MENTION);
            boolean word = !mentioned && !terms.isEmpty() && (marked(text, WORD) || terms.byNick(text));
            tintReplyHeader(textView, reply);
            FirstMessageHighlight.apply(textView, first, mentioned ? ChatSettings.getMentionColor()
                    : word ? ChatSettings.getWordsColor() : Color.TRANSPARENT);
        } catch (Throwable t) {
            Log.w(TAG, "applyHighlight failed", t);
            CrashReporter.report(TAG, "applyHighlight failed", t);
        }
    }

    /** The "Replying to" line above the text. Not the row container: the end of Twitch's bind resets its background. */
    private static void tintReplyHeader(TextView text, boolean reply) {
        if (text.getParent() instanceof View) {
            View header = ((View) text.getParent()).findViewById(UiHider.id(text.getContext(), "chat_message_header"));
            if (header != null) {
                header.setBackground(reply ? new ColorDrawable(ChatSettings.getMentionColor()) : null);
            }
        }
    }

    /** One alert at build time, even when the message contains both @login and login. */
    static SpannedString onMessageBody(SpannedString text) {
        try {
            BuildState state = BUILD.get();
            if (text == null || text.length() == 0) return text;
            String sender = ChatCosmetics.buildingSender();
            boolean mentioned = state.mentionsMe ? !isMe(sender)
                    : Toggles.on(Toggles.BARE_MENTIONS) && names().inBody(text, sender);
            if (!mentioned && !terms().inBody(text)) return text;
            SpannableString marked = new SpannableString(text);
            marked.setSpan(mentioned ? MENTION : WORD, 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (mentioned) alert(state.messageId);
            return new SpannedString(marked);
        } catch (Throwable t) {
            Log.w(TAG, "onMessageBody failed", t);
            CrashReporter.report(TAG, "onMessageBody failed", t);
            return text;
        }
    }

    private static void alert(String messageId) {
        boolean buzz = ChatSettings.isMentionVibrateEnabled();
        boolean sound = ChatSettings.isMentionSoundEnabled();
        if (!buzz && !sound) return;
        if (!ALERTS.accept(messageId, SystemClock.elapsedRealtime(), ChannelTracker.getMillisSinceChannelOpen())) return;
        Log.d(TAG, "mention alert");
        if (buzz) {
            vibrate();
        }
        if (sound) {
            sound();
        }
    }

    private static void sound() {
        try {
            Context context = AppContext.get();
            String picked = ChatSettings.getMentionSoundUri();
            android.net.Uri uri = picked.isEmpty()
                    ? android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                    : android.net.Uri.parse(picked);
            android.media.Ringtone tone = context == null ? null : android.media.RingtoneManager.getRingtone(context, uri);
            if (tone == null) {
                return;
            }
            // As media: a notification sound with headphones plugged in also plays on the speaker.
            tone.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (Build.VERSION.SDK_INT >= 28) {
                tone.setVolume(Math.max(5, Math.min(100, ChatSettings.getMentionSoundVolume())) / 100f);
            }
            tone.play();
        } catch (Throwable t) {
            Log.w(TAG, "sound failed", t);
        }
    }

    private static void vibrate() {
        try {
            Context context = AppContext.get();
            if (context == null) {
                return;
            }
            Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
                Log.w(TAG, "vibrate: no vibrator available (vibrator="
                        + (vibrator == null ? "null" : "present, hasVibrator=false") + ")");
                return;
            }
            long ms = Math.max(10, Math.min(1000, ChatSettings.getMentionVibrateMs()));
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (Throwable t) {
            // Missing VIBRATE permission or a vendor quirk -- never propagate.
            Log.w(TAG, "vibrate failed", t);
            CrashReporter.report(TAG, "vibrate failed", t);
        }
    }

    private static volatile Terms cachedTerms;

    /** Parsed {@link ChatSettings#getHighlightWords()}, re-parsed only when it changes. */
    private static Terms terms() {
        String raw = ChatSettings.getHighlightWords();
        Terms cached = cachedTerms;
        if (cached == null || !cached.raw.equals(raw)) {
            cached = new Terms(raw);
            cachedTerms = cached;
        }
        return cached;
    }

    /**
     * Highlight terms: comma-separated words (whole word, any case, in the
     * message body) and {@code @nick}s (rows authored by that viewer).
     */
    static final class Terms {
        final String raw;
        final Pattern words;
        final List<String> nicks = new ArrayList<>();

        Terms(String raw) {
            this.raw = raw;
            StringBuilder alternatives = new StringBuilder();
            for (String part : raw.split(",")) {
                String term = part.trim().toLowerCase(Locale.ROOT);
                if (term.startsWith("@")) {
                    if (term.length() > 1) {
                        nicks.add(term.substring(1));
                    }
                } else if (!term.isEmpty()) {
                    alternatives.append(alternatives.length() == 0 ? "" : "|").append(Pattern.quote(term));
                }
            }
            words = alternatives.length() == 0 ? null : Pattern.compile(
                    "(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")(?![\\p{L}\\p{N}_])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }

        boolean isEmpty() {
            return words == null && nicks.isEmpty();
        }

        boolean inBody(CharSequence body) {
            return words != null && words.matcher(body).find();
        }

        boolean byNick(CharSequence row) {
            if (nicks.isEmpty() || row == null) {
                return false;
            }
            String lower = row.toString().toLowerCase(Locale.ROOT);
            for (String nick : nicks) {
                if (SenderBodyMarker.authoredBy(lower, nick)) {
                    return true;
                }
            }
            return false;
        }
    }
}
