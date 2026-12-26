package tv.retwitch.mod.emotes;

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tv.retwitch.mod.CrashReporter;
import tv.retwitch.mod.Toggles;

/**
 * RTE's coloured chat text, applied where a row's parts come together (the span group constructor,
 * sender and message side by side): a /me message takes the sender's colour, an {@code @name} takes
 * the colour and nick paint of that user. Users are learned from the rows built so far, as RTE
 * learns them from the chat. The Svaga+ snapshot also covers logins that have not written yet.
 */
public final class ChatDecor {

    private static final String TAG = "RTChatDecor";
    /** A name after @, not the tail of an e-mail. Display names can be non-Latin. */
    static final Pattern MENTION = Pattern.compile("(?<![\\p{L}\\p{N}_])@([\\p{L}\\p{N}_]+)");
    /** Under every other span of the message: links and mentions keep their own colour. */
    private static final int LOWEST = 255 << Spanned.SPAN_PRIORITY_SHIFT;

    private static final class User {
        final int color;
        final String id, login;

        User(int color, String id, String login) {
            this.login = login;
            this.color = color;
            this.id = id;
        }
    }

    private static final Map<String, User> USERS = new LinkedHashMap<String, User>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, User> eldest) {
            return size() > 4000;
        }
    };
    /** Sender model of the span group being built on this thread, from {@link ChatCosmetics#injectBadges}. */
    private static final ThreadLocal<Object> SENDER = new ThreadLocal<>();

    private ChatDecor() {
    }

    static void noteSender(Object sender) {
        SENDER.set(sender);
    }

    // A localized sender label can omit the login. Use the same model as the mention index.
    static String senderLogin(String shown, String id) {
        String login = SvagaChat.login(shown);
        Object sender = SENDER.get();
        if (!login.isEmpty() || sender == null || id == null) return login;
        try {
            for (Field f : sender.getClass().getDeclaredFields()) {
                if (f.getType() != String.class) continue;
                f.setAccessible(true);
                String value = (String) f.get(sender);
                if (value == null || id.equals(value)) continue;
                login = SvagaChat.login(value);
                if (!login.isEmpty()) break;
            }
        } catch (IllegalAccessException ignored) {}
        return login;
    }

    /** The sender part of a /me row has no ": " after the name. */
    static boolean isAction(String sender) {
        return !sender.trim().endsWith(":");
    }

    /**
     * Injected at the entry of the span group constructor with its sender, the part between them and
     * the message: returns the message to use. Never throws.
     */
    public static CharSequence onSpanGroup(CharSequence sender, CharSequence between, CharSequence message) {
        Object model = SENDER.get();
        SENDER.remove();
        try {
            boolean colorAction = Toggles.on(Toggles.COLORED_ME);
            boolean colorMentions = Toggles.on(Toggles.COLORED_MENTIONS);
            boolean svaga = SvagaChat.active();
            if ((!colorAction && !colorMentions && !svaga) || message == null) {
                return message;
            }
            Spanned from = sender instanceof Spanned ? (Spanned) sender : new SpannableString("");
            ForegroundColorSpan[] colors = from.getSpans(0, from.length(), ForegroundColorSpan.class);
            int color = colors.length > 0 ? colors[0].getForegroundColor() : 0;
            if ((colorMentions || svaga) && colors.length > 0 && model != null) {
                learn(model, color, from.subSequence(from.getSpanStart(colors[0]), from.getSpanEnd(colors[0])).toString());
            }
            SpannableStringBuilder out = null;
            if (colorAction && colors.length > 0 && isAction(from.toString())) {
                out = new SpannableStringBuilder(message);
                out.setSpan(new ForegroundColorSpan(color), 0, out.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE | LOWEST);
            }
            if (colorMentions) {
                Matcher matcher = MENTION.matcher(message);
                boolean marked = false;
                while (matcher.find()) {
                    String token = matcher.group(1);
                    User user = user(token);
                    String login = loginFor(token, user);
                    if (user == null && login.isEmpty()) continue;
                    if (out == null) out = new SpannableStringBuilder(message);
                    if (user != null) {
                        out.setSpan(new StyleSpan(Typeface.BOLD), matcher.start(), matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    SvagaChat.markMention(out, login, user == null ? null : user.id,
                            matcher.start(), matcher.end(), user == null ? 0 : user.color, svaga);
                    marked = true;
                }
                if (marked) SvagaChat.refresh(out, out);
            }
            return out == null ? message : new SpannableString(out);
        } catch (Throwable t) {
            Log.w(TAG, "onSpanGroup failed", t);
            CrashReporter.report(TAG, "onSpanGroup failed", t);
            return message;
        }
    }

    /** Remembers the sender under its login and display name, the model's String fields. */
    private static void learn(Object model, int color, String shown) throws IllegalAccessException {
        String id = ChatCosmetics.extractUserId(model);
        String login = SvagaChat.login(shown);
        java.util.List<String> aliases = new java.util.ArrayList<>(2);
        for (Field f : model.getClass().getDeclaredFields()) {
            if (f.getType() != String.class) continue;
            f.setAccessible(true);
            String value = (String) f.get(model);
            if (value == null || value.isEmpty() || value.equals(id)) continue;
            aliases.add(value.toLowerCase(Locale.ROOT));
            if (login.isEmpty()) login = SvagaChat.login(value);
        }
        User user = new User(color, id, login);
        synchronized (USERS) {
            for (String alias : aliases) USERS.put(alias, user);
        }
    }

    static int colorFor(String login, String id) {
        User user = user(login);
        return user != null && (id == null || id.equals(user.id)) ? user.color : 0;
    }

    static String loginFor(String name) {
        return loginFor(name, user(name));
    }

    private static String loginFor(String name, User user) {
        String login = SvagaChat.login(name);
        return login.isEmpty() && user != null ? user.login : login;
    }

    private static User user(String name) {
        synchronized (USERS) {
            return USERS.get(name.toLowerCase(Locale.ROOT));
        }
    }
}
