package tv.retwitch.mod.emotes;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import tv.retwitch.mod.CrashReporter;
import tv.retwitch.mod.ChatSettings;
import tv.retwitch.mod.TwitchAuth;
import tv.retwitch.mod.ads.VaftLog;

/**
 * In-memory roster of ReYohoho (RTE) chat badges, keyed by Twitch numeric
 * user id. This is the Android counterpart of the browser extension's
 * {@code reyohoho_badges} module: we bulk-fetch the whole
 * {@code userId -> badgeUrl} table in a single HTTP round-trip and look it
 * up synchronously while chat renders, instead of hammering the backend with
 * one request per chat author.
 *
 * <p>The roster is refreshed in the background every
 * {@link #REFRESH_INTERVAL_MS} and the fetch is ETag-conditional, so an
 * unchanged roster comes back as a cheap {@code 304 Not Modified} and the
 * in-memory map is left untouched. Whenever the map actually changes we nudge
 * a chat re-injection pass ({@link EmoteChatHook#requestRefresh}) so badges
 * appear on messages already on screen without waiting for new ones.
 *
 * <p>{@link #getBadgeUrl} is a plain synchronous map read safe to call from
 * the chat render path. All network I/O happens on a dedicated background
 * thread. Every entry point swallows {@link Throwable} -- this is reachable
 * from injected chat-render code that must never crash Twitch.
 */
public final class RteBadgeStore {

    private static final String TAG = "RTEBadges";

    /**
     * Same backend host the browser extension talks to for cosmetics
     * (badges/paints). Deliberately hit directly rather than through the
     * ReYohoho stream proxy -- it's our own API, not a third-party CDN.
     */
    private static final String API_BASE = "https://ext.rte.net.ru:8443";
    private static final String BADGE_USERS_PATH = "/api/badge-users";
    private static final String STAFF_USERS_PATH = "/api/staff-users";
    /** Nick paints, as the extension's seventv/cosmetics: [{twitchId, paintId}] + {paints: [...]}. */
    private static final String USER_PAINTS_PATH = "/api/user-paints";
    private static final String PAINTS_PATH = "/api/paints";

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    /** Matches the extension: 5 min background refresh (server cache TTL is ~60s). */
    private static final long REFRESH_INTERVAL_MS = TimeUnit.MINUTES.toMillis(5);

    /**
     * How long after self-registering to pull the roster again, so whoever
     * just marked themselves as an extension user sees their own badge quickly
     * without waiting a full {@link #REFRESH_INTERVAL_MS}. Mirrors the
     * extension's {@code POST_REGISTER_REFRESH_DELAY_MS}.
     */
    private static final long POST_REGISTER_REFRESH_DELAY_MS = TimeUnit.SECONDS.toMillis(5);

    // A slow paint lookup, staff request or registration must not delay the main roster's retries.
    private static final ScheduledExecutorService AUX = Executors.newScheduledThreadPool(2, r -> {
        Thread thread = new Thread(r, "SvagaMod-Cosmetics");
        thread.setDaemon(true);
        return thread;
    });
    private static final Roster BADGES = new Roster(BADGE_USERS_PATH, Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "SvagaMod-Badges");
        thread.setDaemon(true);
        return thread;
    }));
    private static final Roster STAFF = new Roster(STAFF_USERS_PATH, AUX);
    private static volatile Map<String, NickPaint> paints = Collections.emptyMap();

    private static final AtomicBoolean started = new AtomicBoolean(false);
    private static String registeredUser; // Only the periodic registration task reads and writes this.

    private RteBadgeStore() {
    }

    /**
     * Kicks off the first roster load and schedules the periodic refresh.
     * Idempotent and cheap -- safe to call from the chat render path (e.g.
     * the first time a sender is seen). Does nothing on repeat calls.
     */
    public static void ensureStarted() {
        try {
            if (!started.compareAndSet(false, true)) {
                return;
            }
            Log.i(TAG, "starting badge roster (" + API_BASE + BADGE_USERS_PATH
                    + ", refresh every " + TimeUnit.MILLISECONDS.toMinutes(REFRESH_INTERVAL_MS) + " min)");
            BADGES.executor.execute(BADGES);
            STAFF.executor.execute(STAFF);
            AUX.scheduleWithFixedDelay(() -> {
                try {
                    registerSelf();
                    if (ChatSettings.isNickPaintsEnabled()) refreshPaints();
                } catch (Throwable t) {
                    Log.w(TAG, "cosmetics refresh failed", t);
                    CrashReporter.report(TAG, "cosmetics refresh failed", t);
                }
            }, 0, REFRESH_INTERVAL_MS, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            Log.w(TAG, "ensureStarted failed", t);
            CrashReporter.report(TAG, "ensureStarted failed", t);
        }
    }

    /**
     * Self-reports the logged-in user's numeric id to the ReYohoho badge
     * backend ({@code POST /api/badge-users} with a {@code {"userId": "..."}}
     * body), which marks them as an extension/mod user so they get a badge --
     * the Android counterpart of the extension's {@code registerCurrentUser}.
     * Runs once per account from app start ({@link RteFriends#install}), as the
     * extension does. Retried on the periodic cosmetics task until it succeeds. On success,
     * nudges a roster refresh shortly after so their own badge shows up quickly.
     */
    private static void registerSelf() {
        // Like the extension: sent on every start, whatever the badge setting.
        String userId = TwitchAuth.getUserId();
        if (userId == null || userId.isEmpty() || userId.equals(registeredUser)) return;
        RequestBody body = RequestBody.create(JSON, "{\"userId\":\"" + userId + "\"}");
        Request request = new Request.Builder()
                .url(API_BASE + BADGE_USERS_PATH)
                .header("Accept", "application/json")
                .post(body)
                .build();
        try (Response response = EmoteHttp.sharedClient().newCall(request).execute()) {
            if (!response.isSuccessful()) {
                Log.w(TAG, "self-register failed: HTTP " + response.code());
                return;
            }
            registeredUser = userId;
            Log.i(TAG, "self-registered (HTTP " + response.code() + ")");
            // Serialise with the first GET. Avoid a second full download for existing users.
            BADGES.executor.execute(() -> {
                try {
                    if (BADGES.failures == 0 && !BADGES.users.containsKey(userId)) {
                        BADGES.schedule(POST_REGISTER_REFRESH_DELAY_MS);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "post-registration refresh failed", t);
                    CrashReporter.report(TAG, "post-registration refresh failed", t);
                }
            });
        } catch (IOException e) {
            Log.w(TAG, "self-register error: " + e);
        }
    }

    /** @return this user's RTE badge image URL, or {@code null} if they have none / roster not loaded yet. */
    public static String getBadgeUrl(String userId) {
        if (userId == null || userId.isEmpty()) {
            return null;
        }
        return BADGES.users.get(userId);
    }

    /** @return this user's "ReYohoho Staff" badge image URL, or {@code null}. */
    public static String getStaffBadgeUrl(String userId) {
        return userId == null ? null : STAFF.users.get(userId);
    }

    /**
     * 7TV paints of users without an RTE one, as the extension's cosmetics fallback
     * ({@code userByConnection} on 7TV GQL): userId -> NickPaint, NO_PAINT once looked up, PENDING
     * while queued, {@link Failed} after a failed lookup. Bounded LRU; lookups beyond a short queue
     * are dropped and retried on that user's next message.
     */
    private static final Map<String, Object> SEVENTV_PAINTS = Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, Object>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
                    return size() > 3000;
                }
            });
    private static final Object NO_PAINT = new Object();
    private static final Object PENDING = new Object();
    private static final java.util.concurrent.ThreadPoolExecutor SEVENTV_LOOKUPS = new java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new java.util.concurrent.ArrayBlockingQueue<Runnable>(32), r -> {
                Thread t = new Thread(r, "RTSevenTvPaints");
                t.setDaemon(true);
                return t;
            });
    /*
     * 7TV slow or refusing (on 2026-11-18 the clients' paint lookups, retried on every message, took the RTE
     * proxies down): after a failed lookup none start for SEVENTV_PAUSE_MS, doubling up to SEVENTV_MAX_PAUSE_MS,
     * and that user is not asked again for SEVENTV_FAILED_RETRY_MS.
     */
    private static final long SEVENTV_PAUSE_MS = 10_000L;
    private static final long SEVENTV_MAX_PAUSE_MS = 5 * 60_000L;
    private static final long SEVENTV_FAILED_RETRY_MS = 2 * 60_000L;
    private static volatile long sevenTvPausedUntil;
    private static int sevenTvFailures; // the lookup thread only

    /** A failed lookup in {@link #SEVENTV_PAINTS}: the user is asked again only after SEVENTV_FAILED_RETRY_MS. */
    private static final class Failed {
        final long at;

        Failed(long at) {
            this.at = at;
        }
    }

    private static final String SEVENTV_GQL = "https://7tv.io/v3/gql";
    private static final String SEVENTV_PAINT_QUERY = "query GetUserPaint($id: String!) { userByConnection(id: $id, "
            + "platform: TWITCH) { style { paint { id color function angle shape image_url repeat stops { at color } "
            + "shadows { x_offset y_offset radius color } } } } }";

    /** @return this user's RTE nick paint, else their 7TV one if already looked up, else {@code null}. */
    static NickPaint getPaint(final String userId) {
        if (userId == null) {
            return null;
        }
        NickPaint paint = paints.get(userId);
        if (paint != null) {
            return paint;
        }
        return getSevenTvPaint(userId);
    }

    static NickPaint getSevenTvPaint(String userId) {
        if (userId == null) return null;
        Object cached = SEVENTV_PAINTS.get(userId);
        long now = System.currentTimeMillis();
        boolean retryDue = cached instanceof Failed && now - ((Failed) cached).at >= SEVENTV_FAILED_RETRY_MS;
        if ((cached == null || retryDue) && now >= sevenTvPausedUntil && userId.matches("[0-9]+")) {
            SEVENTV_PAINTS.put(userId, PENDING);
            try {
                SEVENTV_LOOKUPS.execute(() -> lookupSevenTv(userId));
            } catch (java.util.concurrent.RejectedExecutionException e) {
                SEVENTV_PAINTS.remove(userId);
            }
        }
        return cached instanceof NickPaint ? (NickPaint) cached : null;
    }

    /** Whether a paint may still come for this user, so a row built now may get it later: the RTE list or the 7TV lookup. */
    static boolean paintPending(String userId) {
        return userId != null && (paints.isEmpty() || SEVENTV_PAINTS.get(userId) == PENDING);
    }

    /** The paint already known, for drawing: never queues a lookup. */
    static NickPaint knownPaint(String userId) {
        NickPaint paint = paints.get(userId);
        if (paint != null) {
            return paint;
        }
        Object cached = SEVENTV_PAINTS.get(userId);
        return cached instanceof NickPaint ? (NickPaint) cached : null;
    }

    private static void lookupSevenTv(String userId) {
        // Queued before a failure paused the lookups: no request; the user's next message after the pause asks again
        if (System.currentTimeMillis() < sevenTvPausedUntil) {
            SEVENTV_PAINTS.remove(userId);
            return;
        }
        try {
            // Through the RTE proxy one GET per user: the proxy asks 7TV and caches the answer for an hour for
            // every viewer of every client. Without it, the GQL POST straight to 7TV.
            String cachedUrl = EmoteProxy.onProxyHost("7tv-paint/" + userId);
            Request request;
            if (cachedUrl != null) {
                request = new Request.Builder().url(cachedUrl).build();
            } else {
                JSONObject body = new JSONObject().put("operationName", "GetUserPaint")
                        .put("variables", new JSONObject().put("id", userId)).put("query", SEVENTV_PAINT_QUERY);
                request = new Request.Builder().url(EmoteProxy.wrap(SEVENTV_GQL))
                        .post(RequestBody.create(JSON, body.toString())).build();
            }
            try (Response response = EmoteHttp.sharedClient().newCall(request).execute()) {
                ResponseBody rb = response.body();
                if (!response.isSuccessful() || rb == null) {
                    sevenTvFailed(userId);
                    return;
                }
                JSONObject user = new JSONObject(rb.string()).optJSONObject("data");
                user = user == null ? null : user.optJSONObject("userByConnection");
                JSONObject style = user == null ? null : user.optJSONObject("style");
                JSONObject def = style == null ? null : style.optJSONObject("paint");
                NickPaint paint = def == null ? null : NickPaint.parse(def);
                sevenTvFailures = 0;
                SEVENTV_PAINTS.put(userId, paint != null ? paint : NO_PAINT);
                if (paint != null) {
                    // Rows built while it loaded hold a pending span (NickPaint.Span#pending).
                    EmoteChatHook.redrawPaintedRows();
                    // Recompose mixed sender styles even when coloured mentions are off.
                    if (SvagaChat.active() || tv.retwitch.mod.Toggles.on(tv.retwitch.mod.Toggles.COLORED_MENTIONS))
                        EmoteChatHook.requestRefresh();
                }
            }
        } catch (Throwable t) {
            sevenTvFailed(userId);
            Log.w(TAG, "7TV paint lookup failed for " + userId + ": " + t);
        }
    }

    /** A failed lookup: pause the lookups (10 s, doubling up to 5 min) and remember the user as failed. */
    private static void sevenTvFailed(String userId) {
        long now = System.currentTimeMillis();
        sevenTvFailures++;
        long pause = Math.min(SEVENTV_MAX_PAUSE_MS, SEVENTV_PAUSE_MS << Math.min(sevenTvFailures - 1, 10));
        sevenTvPausedUntil = now + pause;
        SEVENTV_PAINTS.put(userId, new Failed(now));
    }

    private static void refreshPaints() {
        try {
            JSONArray users = new JSONArray(get(USER_PAINTS_PATH));
            JSONArray defs = new JSONObject(get(PAINTS_PATH)).optJSONArray("paints");
            Map<String, NickPaint> byId = new HashMap<>();
            for (int i = 0; defs != null && i < defs.length(); i++) {
                JSONObject def = defs.optJSONObject(i);
                NickPaint paint = def == null ? null : NickPaint.parse(def);
                if (paint != null) {
                    byId.put(def.optString("id"), paint);
                }
            }
            Map<String, NickPaint> next = new HashMap<>();
            for (int i = 0; i < users.length(); i++) {
                JSONObject entry = users.optJSONObject(i);
                NickPaint paint = entry == null ? null : byId.get(entry.optString("paintId"));
                if (paint != null && !entry.optString("twitchId").isEmpty()) {
                    next.put(entry.optString("twitchId"), paint);
                }
            }
            paints = Collections.unmodifiableMap(next);
            Log.i(TAG, "nick paints loaded: " + next.size() + " users, " + byId.size() + " paints");
            EmoteChatHook.redrawPaintedRows(); // rows built before the list came hold a pending span
        } catch (Throwable t) {
            Log.w(TAG, "nick paints refresh failed: " + t);
        }
    }

    private static String get(String path) throws IOException {
        Request request = new Request.Builder().url(API_BASE + path).header("Accept", "application/json").build();
        try (Response response = EmoteHttp.sharedClient().newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("HTTP " + response.code() + " for " + path);
            }
            return body.string();
        }
    }

    /** One chain of requests per list. Only the owner's executor touches the timer and validator. */
    private static final class Roster implements Runnable {
        final String path;
        final ScheduledExecutorService executor;
        volatile Map<String, String> users = Collections.emptyMap();
        private ScheduledFuture<?> next;
        private String etag;
        private int failures;

        Roster(String path, ScheduledExecutorService executor) {
            this.path = path;
            this.executor = executor;
        }

        void schedule(long delayMs) {
            if (next != null) next.cancel(false);
            next = executor.schedule(this, delayMs, TimeUnit.MILLISECONDS);
        }

        @Override public void run() {
            try {
                next = null;
                long delay = REFRESH_INTERVAL_MS;
                try {
                    String result = fetch();
                    failures = 0;
                    Log.i(TAG, path + " " + result);
                    VaftLog.log("RTE " + path + " " + result);
                } catch (Throwable t) {
                    delay = retryMs(++failures);
                    String reason = t instanceof IOException ? t.getMessage() : t.getClass().getSimpleName();
                    String message = path + " failed (" + reason + "), keeping " + users.size()
                            + " users, retry in " + delay / 1000 + "s";
                    Log.w(TAG, message);
                    VaftLog.log("RTE " + message);
                    if (!(t instanceof IOException)) CrashReporter.report(TAG, "roster refresh failed", t);
                }
                schedule(delay);
            } catch (Throwable t) {
                Log.w(TAG, "scheduling badge refresh failed", t);
                CrashReporter.report(TAG, "scheduling badge refresh failed", t);
            }
        }

        private String fetch() throws IOException {
            Request.Builder request = new Request.Builder().url(API_BASE + path)
                    .header("Accept", "application/json")
                    // Revalidate after registration and after bad payloads, even inside OkHttp's freshness window.
                    .header("Cache-Control", "no-cache");
            if (etag != null) request.header("If-None-Match", etag);
            try (Response response = EmoteHttp.sharedClient().newCall(request.build()).execute()) {
                if (response.code() == 304 && etag != null) return "unchanged (304)";
                ResponseBody body = response.body();
                if (response.code() != 200 || body == null) throw new IOException("HTTP " + response.code());
                Map<String, String> parsed = parse(body.string(), STAFF_USERS_PATH.equals(path));
                if (parsed == null) throw new IOException("invalid roster");
                boolean changed = !users.equals(parsed);
                if (changed) users = Collections.unmodifiableMap(parsed);
                etag = response.header("ETag");
                if (changed) {
                    EmoteChatHook.requestRefresh();
                    CardCosmetics.badgesChanged();
                }
                return users.size() + " users" + (changed ? " (changed)" : " (unchanged)");
            }
        }
    }

    static long retryMs(int failures) {
        return Math.min(120_000L, 3_000L << Math.min(6, Math.max(0, failures - 1)));
    }

    /** Reject empty primary lists and unrecognised shapes without replacing the last good snapshot or ETag. */
    static Map<String, String> parse(String json, boolean allowEmpty) {
        if (json == null || json.isEmpty()) return null;
        try {
            JSONArray list = new JSONArray(json);
            Map<String, String> result = new HashMap<>(Math.max(16, list.length() * 2));
            // The same versioned image is shared by thousands of users. Validate and retain it once.
            Map<String, String> urls = new HashMap<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject entry = list.optJSONObject(i);
                if (entry == null || entry.isNull("userId") || entry.isNull("badgeUrl")) continue;
                String userId = entry.optString("userId").trim();
                if (!TwitchAuth.isDigits(userId)) continue;
                String badgeUrl = entry.optString("badgeUrl");
                String checked = urls.get(badgeUrl);
                if (checked == null) {
                    HttpUrl url = HttpUrl.parse(badgeUrl);
                    if (url == null || !url.isHttps()) continue;
                    checked = url.toString();
                    urls.put(badgeUrl, checked);
                }
                result.put(userId, checked);
            }
            return !result.isEmpty() || allowEmpty && list.length() == 0 ? result : null;
        } catch (org.json.JSONException ignored) {
            return null;
        }
    }
}
