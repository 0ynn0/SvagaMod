package tv.retwitch.mod;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Svaga+ credentials belong only to the API origin, never to the Twitch or media clients. */
public final class SvagaApi {
    public static final String ROOM = "53815140";
    public static final String SITE = "https://svagaplus.com";
    public static final String SOCIAL = "/api/v3/social/channels/olesha";
    public static final ExecutorService IO = Executors.newFixedThreadPool(3);

    public static String str(JSONObject obj, String key) {
        return obj == null || obj.isNull(key) ? "" : obj.optString(key, "").trim();
    }

    public static String media(String path) {
        if (path == null || path.isEmpty()) return null;
        try {
            URL url = new URL(new URL(SITE), path);
            String host = url.getHost();
            if ("https".equals(url.getProtocol()) && url.getUserInfo() == null && url.getPort() == -1
                    && (host.equals("svagaplus.com") || host.equals("svagaplus.qzz.io")
                    || host.equals("cdn.7tv.app") || host.equals("fonts.gstatic.com"))) return url.toString();
        } catch (IOException ignored) {}
        return null;
    }

    public static byte[] read(InputStream input, int limit) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1;) {
                if (out.size() + n > limit) throw new IOException("Слишком большой ответ");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    public static long nextVote(JSONObject data) {
        String raw = str(data, "next_vote_at");
        try {
            double value = Double.parseDouble(raw);
            return (long) (value < 1e12 ? value * 1000 : value);
        } catch (NumberFormatException ignored) {
            try { return Instant.parse(raw).toEpochMilli(); }
            catch (Exception e) { return 0; }
        }
    }

    static final class Error extends IOException {
        final int status;
        final long next;
        Error(int code, JSONObject body) {
            super(message(code, body));
            status = code;
            next = Math.max(nextVote(body), nextVote(body.optJSONObject("detail")));
        }

        private static String message(int code, JSONObject body) {
            if (code == 401) return "Войдите в Свагу+ повторно";
            JSONObject detail = body.optJSONObject("detail");
            if (detail == null && !str(body, "detail").isEmpty()) return str(body, "detail");
            for (String key : new String[]{"message", "msg", "error"}) {
                String s = str(detail, key);
                if (s.isEmpty()) s = str(body, key);
                if (!s.isEmpty()) return s;
            }
            return "Свага+ · HTTP " + code;
        }
    }

    public static JSONObject get(String path, String token) throws Exception {
        return request("GET", path, token, null, null);
    }

    /** Pass a one-element ETag holder only for the public snapshot. A 304 yields null. */
    public static JSONObject request(String verb, String path, String token, JSONObject body, String[] etag)
            throws Exception {
        if (!path.startsWith("/api/")) throw new IllegalArgumentException();
        HttpURLConnection c = (HttpURLConnection) new URL(SITE + path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout("/api/auth/twitch/viewer".equals(path) ? 18000 : 10000);
            c.setRequestMethod(verb);
            c.setRequestProperty("Accept", "application/json");
            if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
            if (etag != null && etag[0] != null) c.setRequestProperty("If-None-Match", etag[0]);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream out = c.getOutputStream()) { out.write(bytes); }
            }
            int code = c.getResponseCode();
            if (code == 304 && etag != null) return null;
            boolean ok = code >= 200 && code < 300;
            InputStream in = ok ? c.getInputStream() : c.getErrorStream();
            String raw = in == null ? "" : new String(read(in, 8 << 20), StandardCharsets.UTF_8).trim();
            JSONObject result = raw.startsWith("{") ? new JSONObject(raw) : new JSONObject();
            if (!ok || !result.optBoolean("success", true)) throw new Error(code, result);
            if (!raw.startsWith("{") && code != 204) throw new IOException("Неверный ответ Сваги+");
            if (etag != null) etag[0] = c.getHeaderField("ETag");
            return payload(path, result);
        } finally {
            c.disconnect();
        }
    }

    static JSONObject payload(String path, JSONObject result) {
        // Auth can put credentials alongside data. Preserve both levels for the login parser.
        if (path.startsWith("/api/auth/twitch/") || "/api/viewer/me".equals(path)) return result;
        JSONObject data = result.optJSONObject("data");
        return data == null ? result : data;
    }
}
