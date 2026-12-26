package tv.retwitch.mod.emotes;

import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tv.retwitch.mod.AppContext;
import tv.retwitch.mod.ChannelTracker;
import tv.retwitch.mod.ChatSettings;
import tv.retwitch.mod.SvagaApi;

import static tv.retwitch.mod.SvagaApi.media;
import static tv.retwitch.mod.SvagaApi.str;

public final class SvagaChat {
    // A long list of font previews must not starve authenticated viewer requests.
    private static final java.util.concurrent.Executor FONT_IO = java.util.concurrent.Executors.newFixedThreadPool(3);
    private static final Map<TextView, Viewer> previews = new java.util.WeakHashMap<>();
    private static volatile Map<String, Viewer> viewers = Collections.emptyMap();
    private static final Pattern LOGIN = Pattern.compile("[a-z0-9_]{1,25}");
    private static final Pattern FONT = Pattern.compile("url\\((https://fonts\\.gstatic\\.com/[^)]+\\.ttf)\\)");
    private static final Map<String, Typeface> fonts = new ConcurrentHashMap<>();
    private static final Map<String, Long> attempts = new ConcurrentHashMap<>();
    private static String tag;
    private static long next;
    private static boolean busy, queued;

    static boolean active() {
        return SvagaApi.ROOM.equals(ChannelTracker.getCurrentChannelId());
    }

    static String login(String name) {
        String s = name.trim().toLowerCase(Locale.ROOT);
        int start = s.lastIndexOf(" (");
        if (start >= 0 && s.endsWith(")")) s = s.substring(start + 2, s.length() - 1);
        return LOGIN.matcher(s).matches() ? s : "";
    }

    /** Fetch on demand, coalescing a save during an in-flight snapshot into one more request. */
    public static synchronized void update(boolean force) {
        if (!active() || !(ChatSettings.svagaNames() || ChatSettings.svagaBadges())) return;
        if (busy) { queued |= force; return; }
        if (!force && SystemClock.elapsedRealtime() < next) return;
        busy = true;
        String[] etag = {force ? null : tag};
        SvagaApi.IO.execute(() -> {
            boolean ok = false;
            try {
                JSONObject data = SvagaApi.request("GET", "/api/v3/channels/olesha/snapshot", null, null, etag);
                if (data != null) {
                    viewers = parse(data);
                    tag = etag[0];
                    EmoteChatHook.requestRefresh();
                }
                ok = true;
            } catch (Exception ignored) {
                // Keep the last complete snapshot when offline.
            } finally {
                synchronized (SvagaChat.class) {
                    busy = false;
                    next = SystemClock.elapsedRealtime() + (ok ? 60000 : 15000);
                    if (queued) { queued = false; update(true); }
                }
            }
        });
    }

    static Map<String, Viewer> parse(JSONObject data) throws Exception {
        JSONObject users = data.getJSONObject("viewers");
        JSONObject badges = data.optJSONObject("badges");
        JSONObject presets = data.optJSONObject("font_presets");
        Map<String, Viewer> result = new HashMap<>();
        for (Iterator<String> it = users.keys(); it.hasNext();) {
            String key = it.next();
            JSONObject user = users.optJSONObject(key);
            if (user == null || login(key).isEmpty()) continue;
            JSONObject font = presets == null ? null : presets.optJSONObject(str(user, "font_preset_id"));
            result.put(login(key), new Viewer(user, badges, font));
        }
        return result;
    }

    static final class Viewer {
        final NickPaint paint;
        final JSONObject font;
        final LinkedHashSet<String> badges = new LinkedHashSet<>();

        Viewer(JSONObject user, JSONObject catalog, JSONObject font) {
            paint = SvagaStyle.parse(user);
            this.font = font;
            JSONArray ids = user.optJSONArray("badge_ids");
            if (ids != null && catalog != null) {
                for (int i = 0; i < ids.length(); i++) add(catalog.optJSONObject(ids.optString(i)));
            }
            for (String field : new String[]{"tra_badges", "collectible_badges", "tsr_badges"}) {
                JSONArray list = user.optJSONArray(field);
                if (list != null) for (int i = 0; i < list.length(); i++) add(list.optJSONObject(i));
            }
        }

        private void add(JSONObject badge) {
            if (badge == null || !badge.optBoolean("active", true)) return;
            String url = str(badge, "image_url");
            url = media(url.isEmpty() ? str(badge, "url") : url);
            if (url != null) badges.add(url);
        }
    }

    static Iterable<String> badges(String login) {
        Viewer viewer = viewers.get(login);
        return viewer == null || !ChatSettings.svagaBadges() ? Collections.emptyList() : viewer.badges;
    }

    /** Preserve identity and native colour across late paint, font and profile updates. */
    private static final class Name {
        final String login, userId;
        final int color;
        final boolean mention, svaga;

        Name(String login, String userId, int color, boolean mention, boolean svaga) {
            this.login = login;
            this.userId = userId;
            this.color = color;
            this.mention = mention;
            this.svaga = svaga;
        }
    }

    static void mark(SpannableStringBuilder out, String login, String userId, int start, int end, int color) {
        update(false);
        out.setSpan(new Name(login, userId, color, false, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static void markMention(SpannableStringBuilder out, String login, String userId, int start, int end, int color, boolean svaga) {
        if (svaga) update(false);
        out.setSpan(new Name(login, userId, color, true, svaga), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static boolean needsColor(String login) {
        Viewer viewer = ChatSettings.svagaNames() ? viewers.get(login) : null;
        NickPaint paint = viewer == null ? null : viewer.paint;
        return paint == null || !paint.hasFill();
    }

    /** Senders, mentions and card titles all resolve the same individual style components. */
    static NickPaint.Span resolveName(String login, String userId, NickPaint.Span current, int color, boolean svaga) {
        boolean paints = userId != null && ChatSettings.isNickPaintsEnabled();
        if (!svaga) {
            NickPaint paint = paints ? RteBadgeStore.getPaint(userId) : null;
            if (paint == null) return null;
            return current != null && current.shows(paint) && current.secondary == null
                    ? current : new NickPaint.Span(paint);
        }
        Viewer viewer = ChatSettings.svagaNames() ? viewers.get(login) : null;
        NickPaint seven = paints ? RteBadgeStore.getSevenTvPaint(userId) : null;
        return resolve(viewer, current, seven, color);
    }

    static SpannableStringBuilder refresh(Spanned line, SpannableStringBuilder builder) {
        for (Name name : line.getSpans(0, line.length(), Name.class)) {
            Spanned source = builder == null ? line : builder;
            int a = source.getSpanStart(name), b = source.getSpanEnd(name);
            if (a < 0 || a >= b) continue;
            NickPaint.Span[] old = source.getSpans(a, b, NickPaint.Span.class);
            NickPaint.Span current = old.length == 0 ? null : old[0];
            String id = name.userId;
            int color = name.color;
            if (name.mention) {
                if (color == 0) color = ChatDecor.colorFor(name.login, id);
                boolean needId = id == null && ChatSettings.isNickPaintsEnabled();
                boolean needColor = color == 0 && (!name.svaga || needsColor(name.login));
                TwitchColors profile = TwitchColors.find(name.login, id, needId || needColor);
                if (profile != null) {
                    if (profile.color != 0) color = profile.color;
                    if (id == null) id = profile.id;
                }
            }
            NickPaint.Span replacement = resolveName(name.login, id, current, color, name.svaga);
            TwitchColors.Ink ink = name.mention ? TwitchColors.ink(source, a, b) : null;
            int plain = name.mention && replacement == null ? color : 0;
            if (current == replacement && plain == (ink == null ? 0 : ink.getForegroundColor())) continue;
            if (builder == null) builder = new SpannableStringBuilder(line);
            if (ink != null) builder.removeSpan(ink);
            if (plain != 0) builder.setSpan(new TwitchColors.Ink(plain), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (current != null) builder.removeSpan(current);
            if (replacement != null) builder.setSpan(replacement, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private static NickPaint.Span resolve(Viewer viewer, NickPaint.Span current, NickPaint secondary, int color) {
        if (viewer != null && viewer.paint == null && viewer.font == null) viewer = null;
        if (viewer == null && secondary == null) return null;
        Typeface type = viewer == null ? null : font(viewer.font);
        NickPaint primary = viewer == null ? null : viewer.paint;
        NickPaint fill = primary != null && primary.hasFill() ? primary : secondary;
        Drawable image = fill == null || fill.imageUrl == null ? null : fill == primary
                ? EmoteImageCache.getPreviewIfReady(fill.imageUrl, 32, 256, false)
                : EmoteImageCache.getIfReady(fill.imageUrl);
        if (current != null && current.viewer == viewer && current.secondary == secondary
                && current.type == type && current.image == image && current.color == color) return current;
        return new NickPaint.Span(viewer, secondary, type, image, color);
    }

    public static void preview(TextView view, String login, JSONObject style, JSONObject font) {
        Viewer viewer = new Viewer(style, null, font);
        previews.put(view, viewer);
        drawPreview(view, login, viewer, 0);
    }

    private static void drawPreview(TextView view, String login, Viewer viewer, int attempt) {
        if (previews.get(view) != viewer || attempt > 0 && !view.isAttachedToWindow()) return;
        SpannableStringBuilder out = new SpannableStringBuilder(login);
        NickPaint.Span span = resolve(viewer, null, null, view.getCurrentTextColor());
        if (span != null && !login.isEmpty()) {
            out.setSpan(span, 0, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.attach(view);
        }
        view.setText(out);
        if (viewer.paint != null && viewer.paint.imageUrl != null && span != null
                && span.image == null && attempt < 12) {
            view.postDelayed(() -> drawPreview(view,login,viewer,attempt+1),500);
        }
    }

    // Only rebind rows still displaying this family. ListView recycles its children.
    private static void fontReady(String family) {
        for (TextView view : new java.util.ArrayList<>(previews.keySet())) {
            Viewer viewer = previews.get(view);
            if (viewer != null && family.equals(str(viewer.font,"font_family")) && view.isAttachedToWindow())
                drawPreview(view,view.getText().toString(),viewer,0);
        }
    }

    public static Drawable badge(String url) {
        return EmoteImageCache.getBadgeIfReady(media(url));
    }

    private static Typeface font(JSONObject preset) {
        String family = str(preset, "font_family");
        if (family.isEmpty() || !family.matches("[\\p{L}0-9 _-]{1,64}")) return null;
        Typeface face = fonts.get(family);
        if (face != null) return face;
        synchronized (attempts) {
            long now = SystemClock.elapsedRealtime();
            Long last = attempts.get(family);
            if (last == null || now - last > 300000) {
                attempts.put(family, now);
                FONT_IO.execute(() -> loadFont(family, media(str(preset, "cdn_path"))));
            }
        }
        return null;
    }

    private static byte[] download(String url, int size) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            // Google Fonts supplies TTF instead of web-only WOFF2 to older Android clients.
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; U; Android 4.1.1; en-us) AppleWebKit/534.30 "
                    + "(KHTML, like Gecko) Version/4.0 Mobile Safari/534.30");
            if (c.getResponseCode() != 200) throw new java.io.IOException();
            return SvagaApi.read(c.getInputStream(), size);
        } finally { c.disconnect(); }
    }

    private static void loadFont(String family, String url) {
        android.content.Context context = AppContext.get();
        if (context == null) return;
        File file = new File(context.getCacheDir(), "svaga-" + family + ".ttf");
        try {
            if (!file.isFile()) {
                if (url == null || url.endsWith(".woff2")) {
                    String css = "https://fonts.googleapis.com/css2?family=" + URLEncoder.encode(family, "UTF-8");
                    Matcher m = FONT.matcher(new String(download(css, 65536), StandardCharsets.UTF_8));
                    if (!m.find()) return;
                    url = m.group(1);
                }
                Files.write(file.toPath(), download(url, 4 << 20));
            }
            Typeface typeface = new Typeface.Builder(file).build();
            if (typeface == null) { file.delete(); return; }
            fonts.put(family, typeface);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> fontReady(family));
            EmoteChatHook.requestRefresh();
        } catch (Exception ignored) { file.delete(); }
    }
}
