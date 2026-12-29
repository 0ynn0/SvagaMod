package tv.retwitch.mod.ads;

import android.net.Uri;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import tv.retwitch.mod.CrashReporter;
import tv.retwitch.mod.PrivateClipPlayback;
import tv.retwitch.mod.QualityProxy;
import tv.retwitch.mod.VodUnmute;

/**
 * Local HLS playlist proxy that runs VAFT on the device, the way Thream does.
 *
 * <p>Twitch's live player (IVS) fetches playlists natively, so there is no
 * single Java parse method to hook. Instead {@link tv.retwitch.mod.UsherHook}
 * points the player at {@code http://127.0.0.1:<port>/<secret>/master/<session>/<usher URL>}
 * (or {@code master?r=<session>&u=<encoded>} with the low-latency toggle off):
 * <ul>
 *   <li>{@code master}: fetches the real usher master playlist and rewrites
 *       every variant URL to {@code media?u=...} on this server (remembering
 *       each variant's {@code RESOLUTION}/{@code CODECS} and which master it came from);</li>
 *   <li>{@code media}: fetches the real media playlist; if it carries ad
 *       markers, serves a clean backup stream ({@link SsaiSwapEngine}) or, if
 *       none is available, the playlist with ad segments stripped
 *       ({@link SsaiAdBlock}). Segments themselves still go straight to the
 *       CDN -- only playlists pass through here.</li>
 *   <li>{@code vod}: a sub-only VOD's CDN media playlist, when usher refused
 *       the VOD's master and {@link SubVods} built one ({@link #wrapMaster}).</li>
 * </ul>
 * Cleartext to {@code 127.0.0.1} is allowed by {@code LocalhostCleartextPatch}.
 *
 * <p>A stream proxy's master goes through here too, even with VAFT off (then
 * passed on as is): when the proxy fails (no answer, an error, no playlist),
 * Twitch's own usher master is served instead -- like kizu's proxy fallback,
 * without which a dead proxy meant a stream that never started. An HTTP proxy
 * (TTV LOL PRO) is the same route: the master is usher's, fetched through it.
 *
 * <p>Security: bound to loopback only, every path carries a random per-process
 * secret, and upstream URLs are limited to Twitch video hosts plus the hosts of
 * masters we wrapped ourselves (a selected stream proxy) and their variants, so
 * other apps on the device can't use it as an open proxy.
 */
public final class VaftServer {

    private static final String TAG = "RTVaft";
    private static final String HOST = "127.0.0.1";
    private static final String[] ALLOWED_HOST_SUFFIXES = {".ttvnw.net", ".live-video.net", ".twitch.tv"};
    private static final int MAX_VARIANTS = 32;

    private static ServerSocket server;
    private static String secret;

    /** Some stream proxies serve variants on their own hosts. */
    private static final java.util.Set<String> allowedHosts =
            java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Identical usher paths may belong to a preview, a PiP player or a new theatre. */
    private static final class Route {
        final QualityProxy.Session session = new QualityProxy.Session();
        final boolean vod, vaft;
        final String subVodId, audioMarksId;
        final String path;
        volatile byte[] manifestId;

        Route(Uri source, boolean vod, boolean subVod, boolean vaft, boolean audioMarks) {
            this.vod = vod;
            this.vaft = vaft;
            this.path = source.getPath();
            String id = source.getLastPathSegment();
            String video = id == null ? null : id.replace(".m3u8", "");
            this.subVodId = subVod ? video : null;
            this.audioMarksId = audioMarks && video != null && video.matches("[0-9]{1,20}") ? video : null;
        }
    }

    private static final java.util.Map<String, Route> routes = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, Route>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Route> entry) {
                    return size() > MAX_VARIANTS;
                }
            });
    /** Ad markers not recognised, logged once each. */
    private static final java.util.Set<String> reportedMarkers =
            java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Sequence bookkeeping per master, shared by its variants (see {@link MediaSequencer}). */
    private static final ConcurrentHashMap<String, MediaSequencer> sequencers = new ConcurrentHashMap<>();
    private static final AtomicLong masters = new AtomicLong();

    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "RTVaftWorker");
            t.setDaemon(true);
            return t;
        }
    });

    private VaftServer() {
    }

    private static Route route(Uri request) {
        List<String> path = request.getPathSegments();
        if (path.size() < 2 || !path.get(0).equals(secret) || !"master".equals(path.get(1))) return null;
        return routes.get(path.size() > 2 ? path.get(2) : request.getQueryParameter("r"));
    }

    /** IVS getPath() can contain the prefetched master text instead of its URL. Keep only a digest. */
    private static byte[] manifestId(String text) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(text.trim().getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            return null;
        }
    }

    /** Look up the audible player's exact request, never the last preview to finish. */
    public static QualityProxy.Session session(String path) {
        if (path.startsWith("#EXTM3U")) {
            byte[] id = manifestId(path);
            if (id != null) synchronized (routes) {
                for (Route route : routes.values()) {
                    if (java.util.Arrays.equals(id, route.manifestId)) return route.session;
                }
            }
            return null;
        }
        Route route = route(Uri.parse(path));
        return route != null ? route.session : null;
    }

    public static Uri wrapMaster(Uri usher, boolean vod, boolean subVod, boolean vaft, boolean audioMarks) {
        try {
            String id = Long.toString(masters.incrementAndGet());
            routes.put(id, new Route(usher, vod, subVod, vaft, audioMarks));
            String base = baseUrl();
            if (tv.retwitch.mod.Toggles.on(tv.retwitch.mod.Toggles.VAFT_LOW_LATENCY)) {
                // Unencoded, so the URL still contains "://usher.ttvnw.net": IVS
                // (TwitchLink::isUsherUrl) then plays it as a Twitch channel --
                // low latency with prefetch segments, its own usher parameters
                // appended to our query (which is usher's). Encoded, IVS falls
                // back to plain HLS, several seconds behind.
                return Uri.parse(base + "master/" + id + "/" + usher);
            }
            return Uri.parse(base + "master?r=" + id + "&u=" + Uri.encode(usher.toString()));
        } catch (Throwable t) {
            Log.w(TAG, "local server unavailable; playing direct", t);
            CrashReporter.report(TAG, "local server unavailable; playing direct", t);
            return usher;
        }
    }

    public static String offlineSortEndpoint() throws IOException {
        return baseUrl() + "offline-sort";
    }

    public static String clipEndpoint() throws IOException {
        return baseUrl() + "clip.mp4";
    }

    private static synchronized String baseUrl() throws IOException {
        if (server == null || server.isClosed()) {
            final ServerSocket socket = new ServerSocket(0, 16, InetAddress.getByName(HOST));
            byte[] random = new byte[16];
            new SecureRandom().nextBytes(random);
            StringBuilder hex = new StringBuilder();
            for (byte b : random) {
                hex.append(String.format("%02x", b));
            }
            secret = hex.toString();
            server = socket;
            Thread acceptor = new Thread(new Runnable() {
                @Override
                public void run() {
                    acceptLoop(socket);
                }
            }, "RTVaftAccept");
            acceptor.setDaemon(true);
            acceptor.start();
            Log.i(TAG, "local playlist proxy on " + HOST + ":" + socket.getLocalPort());
        }
        return "http://" + HOST + ":" + server.getLocalPort() + "/" + secret + "/";
    }

    private static void acceptLoop(ServerSocket socket) {
        try {
            while (!socket.isClosed()) {
                final Socket client = socket.accept();
                WORKERS.execute(new Runnable() {
                    @Override
                    public void run() {
                        handle(client);
                    }
                });
            }
        } catch (Throwable t) {
            Log.w(TAG, "accept loop ended", t);
            CrashReporter.report(TAG, "accept loop ended", t);
        } finally {
            synchronized (VaftServer.class) {
                if (server == socket) {
                    server = null;
                }
            }
        }
    }

    private static void handle(Socket client) {
        boolean head = false;
        long failedSince = System.currentTimeMillis();
        String failedTarget = null;
        try {
            client.setSoTimeout(15_000);
            InputStream in = client.getInputStream();
            String requestLine = readLine(in);
            String header;
            String range = null;
            do {
                header = readLine(in);
                if (header != null && header.regionMatches(true, 0, "Range:", 0, 6)) {
                    range = header.substring(6).trim();
                }
            } while (header != null && !header.isEmpty());

            String[] parts = requestLine != null ? requestLine.split(" ") : new String[0];
            head = parts.length > 0 && "HEAD".equals(parts[0]);
            if (parts.length < 2) {
                respond(client, 400, "text/plain", "bad request", head);
                return;
            }
            Uri request = Uri.parse("http://" + HOST + parts[1]);
            List<String> path = request.getPathSegments();
            String kind = path.size() == 2 && path.get(0).equals(secret) ? path.get(1) : null;
            if ("offline-sort".equals(kind)) {
                if ("GET".equals(parts[0]) || "POST".equals(parts[0])) {
                    respond(client, 200, "application/json", tv.retwitch.mod.OfflineChannelSort.response(request, "POST".equals(parts[0])), false);
                } else {
                    respond(client, 405, "text/plain", "method not allowed", head);
                }
                return;
            }
            if ("clip.mp4".equals(kind)) {
                if (head || "GET".equals(parts[0])) {
                    PrivateClipPlayback.serve(client, request, range, head);
                } else {
                    respond(client, 405, "text/plain", "method not allowed", head);
                }
                return;
            }
            String target = request.getQueryParameter("u");
            String inPath = masterTargetInPath(parts[1], secret);
            if (inPath != null) {
                kind = "master";
                target = inPath;
            }
            if ("audio.mp4".equals(kind)) {
                if (!head && !"GET".equals(parts[0])) {
                    respond(client, 405, "text/plain", "method not allowed", false);
                } else if (!VodUnmute.serve(client.getOutputStream(), target, range, head,
                        request.getQueryParameter("v"), request.getQueryParameter("t"))) {
                    respond(client, 404, "text/plain", "not found", head);
                }
                return;
            }
            if (kind == null || !isAllowed(target)) {
                respond(client, 404, "text/plain", "not found", head);
                return;
            }
            failedTarget = kind + " " + VaftLog.describe(target);

            Route route = "master".equals(kind) ? route(request) : null;
            if (route != null && !route.path.equals(Uri.parse(target).getPath())) {
                respond(client, 404, "text/plain", "not found", head);
                return;
            }
            if ("master".equals(kind) && VaftLog.isOn()) {
                VaftLog.log("master request " + VaftLog.describe(target) + ": " + masterRequestProfile(target));
            }
            long started = System.currentTimeMillis();
            Upstream upstream = "master".equals(kind) ? fetchMaster(target, route) : fetch(target);
            String body = upstream.body;
            int code = upstream.code;
            if (code != 200) {
                VaftLog.log(kind + " " + VaftLog.describe(target) + ": HTTP " + code + " passed on");
                // Pass errors (offline channel, expired token...) through so the
                // player reacts exactly as it would to Twitch directly.
                respond(client, code, "application/vnd.apple.mpegurl", body, head);
                return;
            }

            String out;
            if ("master".equals(kind)) {
                out = route != null && route.audioMarksId != null ? rewriteMaster(body, "sound-" + route.audioMarksId)
                        : route != null && !route.vaft ? body : rewriteMaster(body, "media");
                if (route != null) route.manifestId = manifestId(out);
                if (VaftLog.isOn()) {
                    VaftLog.log("master " + VaftLog.describe(target) + " (" + (System.currentTimeMillis() - started)
                            + " ms), video heights " + masterVideoHeights(body));
                }
            } else if ("media".equals(kind)) {
                out = processMedia(request.getQueryParameter("s"), target, body,
                        request.getQueryParameter("res"), request.getQueryParameter("c"),
                        System.currentTimeMillis() - started);
            } else if (kind.matches("sound-[0-9]{1,20}")) {
                out = VodUnmute.media(target, body, baseUrl() + "audio.mp4", kind.substring(6),
                        tv.retwitch.mod.Toggles.on(tv.retwitch.mod.Toggles.VOD_UNMUTE) ? SsaiSwapEngine.client() : null);
            } else if ("vod".equals(kind)) {
                out = SubVods.fixMedia(target, body);
            } else {
                respond(client, 404, "text/plain", "not found", head);
                return;
            }
            respond(client, 200, "application/vnd.apple.mpegurl", out, head);
        } catch (Throwable t) {
            Log.w(TAG, "request failed: " + t.getClass().getSimpleName());
            VaftLog.log((failedTarget != null ? failedTarget : "request") + " failed after "
                    + (System.currentTimeMillis() - failedSince) + " ms: " + t.getClass().getSimpleName());
            if (!(t instanceof IOException)) { // the network (player gone, timeouts, upstream down) isn't a bug: 82% of all reports
                CrashReporter.report(TAG, "request failed", t);
            }
            try {
                respond(client, 502, "text/plain", "upstream error", head);
            } catch (Throwable ignored) {
                // client already gone
            }
        } finally {
            try {
                client.close();
            } catch (Throwable ignored) {
                // best-effort
            }
        }
    }

    /** Only playback-profile fields, never tokens, signatures or account/session identifiers. */
    static String masterRequestProfile(String url) {
        try {
            String query = new java.net.URI(url).getRawQuery();
            java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
            if (query != null) for (String pair : query.split("&")) {
                int split = pair.indexOf('=');
                if (split < 0) continue;
                String key = java.net.URLDecoder.decode(pair.substring(0, split), "UTF-8");
                if (!java.util.Arrays.asList("token", "allow_source", "fast_bread", "supported_codecs",
                        "platform", "player_backend", "include_unavailable").contains(key)) continue;
                String value = java.net.URLDecoder.decode(pair.substring(split + 1), "UTF-8");
                if ("token".equals(key)) {
                    value = new org.json.JSONObject(value).optString("player_type", "unknown");
                    key = "player_type";
                }
                values.put(key, value.matches("[a-zA-Z0-9_,.-]{1,64}") ? value : "other");
            }
            return values.toString();
        } catch (Exception ignored) {
            return "profile unavailable";
        }
    }

    private static final class Upstream {
        final int code;
        final String body;

        Upstream(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static Upstream fetch(String url) throws IOException {
        Response upstream = SsaiSwapEngine.client().newCall(new Request.Builder().url(url).build()).execute();
        try {
            ResponseBody rb = upstream.body();
            return new Upstream(upstream.code(), rb != null ? rb.string() : "");
        } finally {
            upstream.close();
        }
    }

    /**
     * The master, retried with an anonymous token when usher refuses the account's (403: the channel bans
     * the account from viewing, which Twitch applies to logged-in viewers only).
     */
    private static Upstream fetchMaster(String target, Route route) throws IOException {
        Upstream master = fetchMaster0(target, route);
        if (master.code != 403 || route == null || route.vod
                || !tv.retwitch.mod.Toggles.on(tv.retwitch.mod.Toggles.BAN_BYPASS)) {
            return master;
        }
        Uri anonymous = SsaiSwapEngine.withAnonymousToken(Uri.parse(target));
        Upstream retried = anonymous != null ? fetch(anonymous.toString()) : null;
        VaftLog.log("master " + VaftLog.describe(target) + ": HTTP 403, anonymous "
                + (retried != null ? "HTTP " + retried.code : "token unavailable"));
        if (retried == null || retried.code != 200) {
            return master;
        }
        return retried;
    }

    /** Only master failures enter the router. Media polls and CDN segments never affect its history. */
    private static Upstream fetchMaster0(String target, Route route) throws IOException {
        if (route == null) return fetch(target);
        String body = route.session.master(target, route.vod,
                !route.vod && masterRequestProfile(target).contains("player_type=android_pip"));
        if (body != null) return new Upstream(200, body);
        if (route.session.failed()) notifyProxyFailed();
        Upstream usher = fetch(target);
        if (route.subVodId != null && usher.code != 200) {
            String built = SubVods.master(route.subVodId);
            if (built != null) {
                VaftLog.log("vod " + route.subVodId + ": usher HTTP " + usher.code + ", master from the CDN");
                return new Upstream(200, masterFromCdn(route.audioMarksId, built));
            }
        }
        return usher;
    }

    static String masterFromCdn(String audioMarksId, String built) throws IOException {
        return rewriteMaster(built, audioMasterKind(audioMarksId));
    }

    static String audioMasterKind(String audioMarksId) {
        return audioMarksId != null ? "sound-" + audioMarksId : "vod";
    }

    private static void notifyProxyFailed() {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.Context context = tv.retwitch.mod.AppContext.get();
                    if (context != null) {
                        android.widget.Toast.makeText(context, tv.retwitch.mod.Strings.proxyFailedToast(),
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "proxy toast failed", t);
                    CrashReporter.report(TAG, "proxy toast failed", t);
                }
            }
        });
    }

    /** Upstream URL of wrapMaster's low-latency form {@code /<secret>/master/<url>}, else null. */
    static String masterTargetInPath(String requestTarget, String secret) {
        String prefix = "/" + secret + "/master/";
        if (!requestTarget.startsWith(prefix)) {
            return null;
        }
        String target = requestTarget.substring(prefix.length());
        int slash = target.indexOf('/');
        if (slash > 0 && target.substring(0, slash).matches("[0-9]+")) target = target.substring(slash + 1);
        // In case a client collapses the "//" inside our path.
        return target.startsWith("https:/") && !target.startsWith("https://")
                ? "https://" + target.substring("https:/".length()) : target;
    }

    private static boolean isAllowed(String url) {
        if (url == null || !url.startsWith("https://")) {
            return false;
        }
        String host = Uri.parse(url).getHost();
        if (host == null) {
            return false;
        }
        if (allowedHosts.contains(host)) {
            return true;
        }
        for (String suffix : ALLOWED_HOST_SUFFIXES) {
            if (host.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** Only numeric heights go in the log; a playlist also contains signed URLs and session data. */
    static String masterVideoHeights(String master) {
        java.util.Set<Integer> heights = new java.util.TreeSet<>();
        for (String line : master.split("\n")) {
            line = line.trim();
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue;
            int height = SsaiSwapEngine.height(SsaiSwapEngine.attribute(line, "RESOLUTION"));
            if (height > 0) heights.add(height);
        }
        return heights.toString();
    }

    /** Routes every variant of a master playlist through {@code kind} ({@code media} or {@code vod}) here. */
    static String rewriteMaster(String master, String kind) throws IOException {
        String base = baseUrl();
        long stream = masters.incrementAndGet();
        String[] lines = master.split("\n", -1);
        StringBuilder out = new StringBuilder(master.length() * 2);
        String resolution = null;
        String codecs = null;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                resolution = SsaiSwapEngine.attribute(line, "RESOLUTION");
                codecs = SsaiSwapEngine.attribute(line, "CODECS");
                out.append(raw).append('\n');
            } else if ((line.startsWith("#EXT-X-MEDIA:") || line.startsWith("#EXT-X-I-FRAME-STREAM-INF:")
                    || line.startsWith("#EXT-X-RENDITION-REPORT:")) && line.contains("URI=\"https://")) {
                // Alternate renditions are playlists too (Thream routes them as well).
                int start = line.indexOf("URI=\"") + 5;
                int end = line.indexOf('"', start);
                String renditionHost = Uri.parse(line.substring(start, end)).getHost();
                if (renditionHost != null) {
                    allowedHosts.add(renditionHost);
                }
                out.append(line, 0, start)
                        .append(base).append(kind).append("?u=").append(Uri.encode(line.substring(start, end)))
                        .append("&s=").append(stream).append(line.substring(end)).append('\n');
            } else if (!line.isEmpty() && !line.startsWith("#") && line.startsWith("https://")) {
                String variantHost = Uri.parse(line).getHost();
                if (variantHost != null) {
                    allowedHosts.add(variantHost);
                }
                out.append(base).append(kind).append("?u=").append(Uri.encode(line)).append("&s=").append(stream);
                if (resolution != null) {
                    out.append("&res=").append(Uri.encode(resolution));
                }
                if (codecs != null) {
                    out.append("&c=").append(Uri.encode(codecs));
                }
                out.append('\n');
                resolution = null;
                codecs = null;
            } else {
                out.append(raw).append('\n');
            }
        }
        out.setLength(Math.max(0, out.length() - 1));
        return out.toString();
    }

    /** The VAFT decision for one media-playlist poll. */
    static String processMedia(String stream, String variantUrl, String text, String resolution, String codecs,
            long upstreamMs) {
        if (sequencers.size() > MAX_VARIANTS) {
            sequencers.clear();
        }
        // Two variants of a new master can arrive at once.
        MediaSequencer sequencer = sequencers.computeIfAbsent(stream, s -> new MediaSequencer());
        String out;
        String decision;
        if (!SsaiAdBlock.isAdBreak(text)) {
            SsaiSwapEngine.onCleanPrimary();
            AdBreakLabel.hide(variantUrl);
            reportUnknownMarkers(text);
            out = sequencer.rewrite(variantUrl, "primary", text);
            decision = SsaiAdBlock.hasAdTags(text) ? "clean (ad markers only)" : "clean";
        } else {
            String backup = SsaiSwapEngine.fetchCleanBackup(text, resolution, codecs);
            if (backup != null) {
                Log.i(TAG, "ad break -> clean backup stream");
                out = sequencer.rewrite(variantUrl, "backup " + SsaiSwapEngine.activeBackupUrl(), backup);
                AdBreakLabel.show(variantUrl, SsaiSwapEngine.activeBackupQuality());
                decision = "ad -> backup " + SsaiSwapEngine.activeBackupQuality();
            } else {
                out = sequencer.rewrite(variantUrl, "primary", text);
                Log.i(TAG, out == null ? "ad break -> all segments stripped" : "ad break -> stripped ad segments");
                AdBreakLabel.show(variantUrl, null);
                decision = out == null ? "ad -> all stripped" : "ad -> stripped";
            }
        }
        if (VaftLog.isOn()) {
            VaftLog.log("media " + resolution + " " + decision + ": in " + summary(text) + " -> out "
                    + (out == null ? "held last" : summary(out)) + " (" + upstreamMs + " ms)");
        }
        if (out == null) {
            // Nothing new to serve (all ads, or a source still behind what was
            // played): re-serve the last playlist so the player waits on known content.
            out = sequencer.last(variantUrl);
        }
        return out != null ? out : SsaiAdBlock.stripAdSegments(text);
    }

    /** Ad markers that match nothing known: Twitch may have changed them. Logged once each. */
    private static void reportUnknownMarkers(String text) {
        for (String marker : SsaiAdBlock.unknownAdMarkers(text)) {
            if (reportedMarkers.size() < 64 && reportedMarkers.add(marker)) {
                Log.w(TAG, "unrecognised ad marker in a playlist: " + marker);
                VaftLog.log("unrecognised ad marker: " + marker);
            }
        }
    }

    /** "seq 1234 +15, 2 disc, 2 hints" (first number, segments...) for the log. */
    private static String summary(String playlist) {
        long first = -1;
        int segments = 0;
        int discontinuities = 0;
        int hints = 0;
        for (String line : playlist.split("\n")) {
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                first = MediaSequencer.parseLong(line.substring(line.indexOf(':') + 1));
            } else if (line.startsWith("#EXTINF")) {
                segments++;
            } else if (line.startsWith("#EXT-X-DISCONTINUITY") && !line.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE")) {
                discontinuities++;
            } else if (line.startsWith("#EXT-X-TWITCH-PREFETCH:")) {
                hints++;
            }
        }
        return "seq " + first + " +" + segments + (discontinuities > 0 ? ", " + discontinuities + " disc" : "")
                + (hints > 0 ? ", " + hints + " hints" : "");
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(128);
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                break;
            }
            if (c != '\r') {
                buf.write(c);
            }
            if (buf.size() > 16 * 1024) {
                throw new IOException("request line too long");
            }
        }
        if (c == -1 && buf.size() == 0) {
            return null;
        }
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void respond(Socket client, int code, String type, String body, boolean head)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : "Error") + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Connection: close\r\n\r\n";
        OutputStream out = client.getOutputStream();
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        if (!head) {
            out.write(bytes);
        }
        out.flush();
    }
}
