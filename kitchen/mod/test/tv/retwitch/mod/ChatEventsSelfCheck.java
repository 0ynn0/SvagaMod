package tv.retwitch.mod;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * JVM self-check for the pure chat-event logic: blacklist matching, mod-log and IRC ban lines.
 * Run from kitchen/:
 *   javac -cp /opt/android-sdk/platforms/android-36/android.jar:libs/okhttp-4.12.0.jar:libs/okio-jvm-3.6.0.jar:libs/kotlin-stdlib-2.0.0.jar:libs/bugsnag-android-core-6.11.0.jar -d work/selfcheck mod/src/tv/retwitch/mod/ads/*.java mod/src/tv/retwitch/mod/*.java mod/src/tv/retwitch/mod/emotes/*.java mod/test/tv/retwitch/mod/ChatEventsSelfCheck.java
 *   java -ea -cp work/selfcheck:/opt/android-sdk/platforms/android-36/android.jar:libs/okhttp-4.12.0.jar:libs/okio-jvm-3.6.0.jar:libs/kotlin-stdlib-2.0.0.jar tv.retwitch.mod.ChatEventsSelfCheck
 */
public final class ChatEventsSelfCheck {

    public static final class RoomModes {
        final String id;
        final boolean follow;
        RoomModes(String id, boolean follow) { this.id = id; this.follow = follow; }
        public RoomModes getChannelInfo() { return this; }
        public String getTuid() { return id; }
        public boolean getFollowRequired() { return follow; }
        public boolean getSubscriptionRequired() { return false; }
        public boolean getEmoteOnly() { return false; }
        public int getSlowModeDuration() { return follow ? 17 : 0; }
    }

    public static void main(String[] args) {
        // Copy and right-swipe paste must not include the link preview's image placeholder.
        assert "text https://i.imgur.com/example.png".equals(
                DeletedMessagesHook.copyText("text https://i.imgur.com/example.png\n￼"));
        assert "first\nsecond".equals(DeletedMessagesHook.copyText("first\nsecond"));
        assert DeletedMessagesHook.copyText(null) == null;

        // With the indicator off, the SDK still sends updates. Enabling the icon must see the latest one.
        ChatModeIndicator.onState(new RoomModes("mode-room", true));
        assert ChatModeIndicator.currentModes("mode-room").contains("17");
        ChatModeIndicator.onState(new RoomModes("another-mode-room", true));
        ChatModeIndicator.onState(new RoomModes("mode-room", false));
        assert ChatModeIndicator.currentModes("mode-room").isEmpty();
        assert ChatModeIndicator.currentModes("another-mode-room").contains("17");

        FirstMessageHighlight.OwnFirst first = new FirstMessageHighlight.OwnFirst();
        assert !first.claim("123", "viewer");
        first.update("123", "viewer", true);
        assert !first.claim("124", "viewer") && !first.claim("123", "other");
        assert first.claim("123", "viewer") && !first.claim("123", "viewer");
        first.update("123", "viewer", true);
        assert !first.claim("123", "viewer");
        first.update("123", "other", true);
        assert first.claim("123", "other");
        first.update("456", "other", true);
        first.update("456", "", false);
        assert !first.claim("456", "other");

        assert ChatSettings.gifPixels(128, 100) == 128 && ChatSettings.gifPixels(72, 50) == 36;
        assert ChatSettings.gifPixels(1, 10) == 1 && ChatSettings.gifPixels(-1, 50) == -1;
        assert ChatSettings.gifPixels(100, -500) == 10 && ChatSettings.gifPixels(100, 1000) == 100;

        // Whole words, any case, phrases, Cyrillic.
        Pattern p = ChatBlacklist.compile("cat\n  \nBad Word\nспойлер\n");
        assert p.matcher("I love my CAT!").find();
        assert !p.matcher("category").find();
        assert !p.matcher("bobcat").find();
        assert p.matcher("that is a bad word here").find();
        assert !p.matcher("badword").find();
        assert p.matcher("Осторожно, СПОЙЛЕР: ...").find();
        assert !p.matcher("спойлеры").find();
        // Regex characters in an entry are literal.
        Pattern q = ChatBlacklist.compile("a.b\n(x)");
        assert q.matcher("say a.b now").find() && !q.matcher("say axb now").find();
        assert q.matcher("(x)").find();
        assert ChatBlacklist.compile("\n \n") == null;

        Set<String> users = ChatBlacklist.parseUsers("@SomeUser\n other \n\n");
        assert users.equals(new java.util.HashSet<>(Arrays.asList("someuser", "other")));
        assert ChatBlacklist.hidesSender(Arrays.asList("123", "someuser", "SomeUser"), users);
        assert !ChatBlacklist.hidesSender(Arrays.asList("123", "nobody"), users);

        Locale.setDefault(Locale.ENGLISH);
        assert "10 min".equals(ModLogs.duration("600"));
        assert "1 d".equals(ModLogs.duration("86400"));
        assert "1 min 30 s".equals(ModLogs.duration("90"));
        assert "13 d 21 h 20 min".equals(ModLogs.duration("1200000"));
        assert "14 d".equals(ModLogs.duration("1209600"));
        assert "0 s".equals(ModLogs.duration("0"));
        assert "x".equals(ModLogs.duration("x"));
        assert "⚖ mod timed out bob for 10 min, reason: spam"
                .equals(ModLogs.describe("timeout", "mod", "bob", Arrays.asList("bob", "600", "spam")));
        assert "⚖ mod banned bob".equals(ModLogs.describe("ban", "mod", "bob", Arrays.asList("bob", "")));
        assert "⚖ A moderator deleted a message from bob: \"hi\""
                .equals(ModLogs.describe("delete", "", "bob", Arrays.asList("bob", "hi", "id")));
        assert ModLogs.describe("mod", "mod", "bob", Collections.<String>emptyList()) == null;

        // IRC CLEARCHAT / CLEARMSG lines (tags as Twitch's parser leaves them, content = trailing param).
        assert "[timeout, bob, ⚖ bob was timed out for 10 min]".equals(Arrays.toString(ModLogs.describeIrc(
                "CLEARCHAT", tags("room-id", "1", "target-user-id", "42", "ban-duration", "600"), "bob")));
        assert "[ban, bob, ⚖ bob was permanently banned]".equals(Arrays.toString(ModLogs.describeIrc(
                "CLEARCHAT", tags("room-id", "1", "target-user-id", "42"), "bob")));
        assert ModLogs.describeIrc("CLEARCHAT", tags("room-id", "1"), null) == null;
        assert ModLogs.describeIrc("CLEARCHAT", tags("target-user-id", "0"), "bob") == null;
        assert ModLogs.describeIrc("CLEARCHAT", tags("target-user-id", "42"), "") == null;
        assert "[delete, Bob, ⚖ A message from Bob was deleted]".equals(Arrays.toString(ModLogs.describeIrc(
                "CLEARMSG", tags("login", "Bob", "target-msg-id", "abc"), "hi")));
        assert ModLogs.describeIrc("CLEARMSG", tags("target-msg-id", "abc"), "hi") == null;
        assert ModLogs.describeIrc("PRIVMSG", tags("login", "bob"), "hi") == null;
        Locale.setDefault(new Locale("ru"));
        assert "⚖ bob отстранён на 1 мин 30 с".equals(ModLogs.describeIrc(
                "CLEARCHAT", tags("target-user-id", "42", "ban-duration", "90"), "bob")[2]);
        assert "⚖ Сообщение bob удалено".equals(ModLogs.describeIrc(
                "CLEARMSG", tags("login", "bob", "target-msg-id", "x"), "")[2]);
        Locale.setDefault(Locale.ENGLISH);

        // The same action on the same user from IRC and PubSub: one line within 5 s.
        assert ModLogs.claim("timeout", "Bob", 1000);
        assert !ModLogs.claim("timeout", "bob", 3000);
        assert ModLogs.claim("ban", "bob", 3000);
        assert ModLogs.claim("timeout", "bob", 7000);

        // Fields of the IRC model by type.
        Field[] f = ModLogs.ircFields(FakeIrc.class);
        assert f != null && "a".equals(f[0].getName()) && "c".equals(f[1].getName()) && "f".equals(f[2].getName());

        System.out.println("ChatEventsSelfCheck OK");
    }

    private static Map<String, String> tags(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    /** The shape of 31.8.0 {@code lim}: messageTags, prefix, command, channel, ctcpEvent, content. */
    @SuppressWarnings("unused")
    static final class FakeIrc {
        enum Command { PRIVMSG, CLEARCHAT, CLEARMSG }

        // Like 31.8.0 g8c: the CTCP enum also has a CLEARCHAT constant, after the command field.
        enum Ctcp { NONE, ACTION, CLEARCHAT }

        static String STATIC_NOISE;
        final Map<String, String> a = null;
        final String b = null;
        final Command c = null;
        final String d = null;
        final Ctcp e = null;
        final String f = null;
    }
}
