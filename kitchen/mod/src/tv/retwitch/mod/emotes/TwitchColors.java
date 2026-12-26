package tv.retwitch.mod.emotes;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Twitch's own chat colour, independent of the optional nickname font and paints. */
final class TwitchColors {
    static final class Ink extends ForegroundColorSpan {
        Ink(int color) { super(color); }
    }

    static Ink ink(Spanned text, int start, int end) {
        if (text == null) return null;
        Ink[] colors = text.getSpans(start, end, Ink.class);
        return colors.length == 0 ? null : colors[0];
    }

    final String id, login;
    final int color;
    private final long expires;

    private TwitchColors(String id, String login, int color, long ttl) {
        this.id = id;
        this.login = login;
        this.color = color;
        expires = SystemClock.elapsedRealtime() + ttl;
    }

    private static final Pattern RGB = Pattern.compile("#[a-fA-F0-9]{6}");
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,19}");
    private static final Map<String,TwitchColors> cache = new LinkedHashMap<String,TwitchColors>(256,0.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String,TwitchColors> eldest) {
            return size() > 8000;
        }
    };
    private static final LinkedHashSet<String> pending = new LinkedHashSet<>();
    private static final Executor io = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean busy;

    private static int parse(String value) {
        return RGB.matcher(value).matches() ? SvagaStyle.color(value) : 0;
    }

    private static void refresh() {
        // Cards can be open even if the chat styling settings are all disabled.
        main.post(CardCosmetics::refreshName);
        if (tv.retwitch.mod.Toggles.on(tv.retwitch.mod.Toggles.COLORED_MENTIONS)) EmoteChatHook.requestRefresh();
    }

    private static void store(TwitchColors user) {
        if (user.id != null) cache.put("#" + user.id, user);
        if (!user.login.isEmpty()) cache.put(user.login, user);
    }

    /** Prefer live IRC tags, including when a public profile request is still in flight. */
    static synchronized void live(String id, String login, String value) {
        if (id == null || !ID.matcher(id).matches()) return;
        int color = parse(value);
        if (color == 0) return;
        TwitchColors old = cache.get("#" + id);
        if (login.isEmpty() && old != null) login = old.login;
        boolean changed = old != null && old.color != color || pending.contains("#" + id) || pending.contains(login);
        store(new TwitchColors(id, login, color, 300000));
        if (changed) refresh();
    }

    static synchronized TwitchColors find(String login, String id, boolean fetch) {
        String key = id != null && ID.matcher(id).matches() ? "#" + id : login;
        if (key.isEmpty()) return null;
        TwitchColors hit = cache.get(key);
        if (fetch && (hit == null || hit.expires <= SystemClock.elapsedRealtime()) && pending.size() < 128) {
            pending.add(key);
            if (!busy) schedule();
        }
        return hit;
    }

    // One bounded batch for a burst of mentions. Never make a network call while binding a row.
    private static void schedule() {
        busy = true;
        main.postDelayed(() -> io.execute(TwitchColors::load), 350);
    }

    private static void load() {
        List<String> keys = new ArrayList<>();
        synchronized (TwitchColors.class) {
            for (String key : pending) {
                keys.add(key);
                if (keys.size() == 16) break;
            }
        }
        JSONObject data = null;
        try {
            StringBuilder query = new StringBuilder("query{");
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                boolean byId = key.startsWith("#");
                query.append("u").append(i).append(":user(").append(byId ? "id:" : "login:")
                        .append(JSONObject.quote(byId ? key.substring(1) : key)).append("){id login chatColor}");
            }
            String body = new JSONObject().put("query",query.append('}').toString()).toString();
            Request request = new Request.Builder().url("https://gql.twitch.tv/gql")
                    .header("Client-ID","kimne78kx3ncx6brgo4mv6wki5h1ko")
                    .post(RequestBody.create(MediaType.parse("application/json"),body)).build();
            try (Response response = EmoteHttp.sharedClient().newCall(request).execute()) {
                if (response.isSuccessful()) data = new JSONObject(response.body().string()).optJSONObject("data");
            }
        } catch (Exception ignored) {
            // Keep the host text usable offline.
        } finally {
            complete(keys, data);
        }
    }

    static synchronized void complete(List<String> keys, JSONObject data) {
        boolean changed = false;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            pending.remove(key);
            TwitchColors old = cache.get(key);
            if (old != null && old.expires > SystemClock.elapsedRealtime()) continue;
            JSONObject profile = data == null ? null : data.optJSONObject("u" + i);
            String login = profile == null || profile.isNull("login") ? "" : SvagaChat.login(profile.optString("login"));
            String id = profile == null ? "" : profile.optString("id");
            if (login.isEmpty() || !ID.matcher(id).matches() || !key.equals(login) && !key.equals("#" + id)) {
                cache.put(key, new TwitchColors(old == null ? null : old.id, old == null ? "" : old.login,
                        old == null ? 0 : old.color, 60000));
                continue;
            }
            TwitchColors live = cache.get("#" + id);
            int color = live != null && live.expires > SystemClock.elapsedRealtime() && live.color != 0
                    ? live.color : parse(profile.optString("chatColor"));
            store(new TwitchColors(id, login, color, 300000));
            changed = true;
        }
        busy = false;
        if (!pending.isEmpty()) schedule();
        if (changed) refresh();
    }
}
