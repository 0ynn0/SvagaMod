package tv.retwitch.mod;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Optional original audio for marked Twitch fMP4 segments. Never guess a VOD, rendition or timestamp. */
public final class VodUnmute {
    private VodUnmute() {}

    private static final Pattern FILE = Pattern.compile("/[0-9]+-(un)?muted\\.mp4$");
    private static final Pattern URI_ATTR = Pattern.compile("[:,]URI=\"([^\"]+)\"");

    // Byte offsets and encryption metadata describe the exact listed object.
    static boolean supported(String playlist) {
        return !playlist.contains("#EXT-X-KEY:") && !playlist.contains("#EXT-X-BYTERANGE:");
    }

    /** Null unless this exact HTTPS path has a marked sibling. Do not edit query parameters. */
    static String original(String url) {
        if (url == null || !url.startsWith("https://") || !url.contains("muted.mp4")) return null;
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null || parsed.port() != 443 || !parsed.username().isEmpty() || !parsed.password().isEmpty()) return null;
        String host = parsed.host();
        if (!host.endsWith(".cloudfront.net") && !host.endsWith(".ttvnw.net") && !host.endsWith(".live-video.net")) return null;
        Matcher file = FILE.matcher(parsed.encodedPath());
        if (!file.find()) return null;
        if (file.group(1) != null) return url;
        int end = url.indexOf('?');
        if (end < 0) end = url.length();
        int fragment = url.indexOf('#');
        if (fragment >= 0) end = Math.min(end, fragment);
        int start = end - "muted.mp4".length();
        return url.startsWith("-muted.mp4", start - 1) ? url.substring(0, start) + "un" + url.substring(start) : null;
    }

    /** Only the requested batch, after applying the user's time range. */
    static void preferOriginal(java.util.List<String[]> batch) {
        for (String[] segment : batch) {
            String url = original(segment[0]);
            if (url != null) segment[0] = url;
        }
    }

    private static String resolve(URI base, String ref) {
        try {
            return base.resolve(ref).toString();
        } catch (IllegalArgumentException ignored) {
            return ref;
        }
    }

    /** Normal segments remain direct. Only playback of a marked part makes a loopback request. */
    public static String media(String source, String playlist, String endpoint, String id, OkHttpClient client) {
        HashMap<Long, String> urls = new HashMap<>();
        VodTimeline timeline = new VodTimeline();
        long millis = 0;
        URI base = URI.create(source);
        boolean eligible = supported(playlist);
        String[] lines = playlist.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF:")) {
                    int comma = line.indexOf(',');
                    try {
                        millis = Math.round(Double.parseDouble(line.substring(8, comma < 0 ? line.length() : comma)) * 1000);
                    } catch (NumberFormatException ignored) {
                        millis = 0;
                    }
                } else if (line.startsWith("#EXT-X-")) {
                    Matcher attr = URI_ATTR.matcher(line);
                    if (attr.find()) {
                        lines[i] = line.substring(0, attr.start(1)) + resolve(base, attr.group(1))
                                + line.substring(attr.end(1));
                    }
                }
                continue;
            }
            String url = resolve(base, line);
            String candidate = eligible ? original(url) : null;
            if (candidate == null) {
                lines[i] = url;
            } else if (client == null) {
                // Markers only. Leave playback direct, including the muted sibling for CDN playlists.
                lines[i] = candidate.equals(url) ? muted(HttpUrl.get(url)).toString() : url;
            } else {
                lines[i] = HttpUrl.get(endpoint).newBuilder()
                        .addQueryParameter("u", candidate).addQueryParameter("v", id)
                        .addQueryParameter("t", Long.toString(timeline.duration)).build().toString();
                if (millis > 0) urls.put(timeline.duration, candidate);
            }
            timeline.append(millis, candidate);
            millis = 0;
        }
        VodTimeline.publish(id, timeline, urls, client);
        return String.join("\n", lines);
    }

    private static boolean mp4(Response response) throws IOException {
        byte[] prefix = response.peekBody(8).bytes();
        if (prefix.length != 8) return false;
        String box = new String(prefix, 4, 4, StandardCharsets.US_ASCII);
        return box.equals("styp") || box.equals("moof") || box.equals("ftyp")
                || box.equals("sidx") || box.equals("emsg");
    }

    /** Probe the original only. A 200 HTML error or the normal muted fallback is not a match. */
    static boolean available(OkHttpClient http, String url) {
        try {
            Request request = new Request.Builder().url(url).header("Range", "bytes=0-7")
                    .header("Accept-Encoding", "identity").build();
            okhttp3.Call call = http.newCall(request);
            try (Response response = call.execute()) {
                if (response.code() == 206) {
                    String range = response.header("Content-Range");
                    return range != null && range.startsWith("bytes 0-7/") && mp4(response);
                }
                if (response.code() != 200) return false;
                // Some CDNs ignore Range. Stop reading as soon as the header is known.
                try {
                    return mp4(response);
                } finally {
                    call.cancel();
                }
            }
        } catch (IOException | RuntimeException unavailable) {
            return false; // playback still tries the original even after a failed check
        }
    }

    /** Check the status and the first bytes before committing any data to the player or a part file. */
    static Response open(OkHttpClient http, Request request) throws IOException {
        String url = request.url().toString();
        if (!url.equals(original(url))) return http.newCall(request).execute();
        Response response = null;
        try {
            response = http.newCall(request).execute();
            if (response.code() == 200 || (response.code() == 206 && request.header("Range") != null)) {
                if ("HEAD".equals(request.method()) || response.code() == 206) return response;
                if (mp4(response)) return response;
            }
        } catch (IOException unavailable) {
            // The original may not be stored on this edge. Retry the listed muted file.
        }
        if (response != null) response.close();
        return http.newCall(request.newBuilder().url(muted(request.url())).build()).execute();
    }

    private static HttpUrl muted(HttpUrl u) {
        String path = u.encodedPath();
        return u.newBuilder().encodedPath(path.substring(0, path.length() - "unmuted.mp4".length())
                + "muted.mp4").build();
    }

    // Do not impose the live playlist client's six-second total timeout on HD video.
    private static final class Playback {
        static final OkHttpClient HTTP = VodDownload.SEGMENTS.newBuilder().connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS).followRedirects(false).build();
    }

    /** Called only by the authenticated loopback route. Never accept arbitrary proxy targets. */
    public static boolean serve(OutputStream out, String url, String range, boolean head,
            String id, String time) throws IOException {
        if (url == null || !url.equals(original(url))) return false;
        Boolean restored = stream(Playback.HTTP, out, url, range, head);
        if (restored != null) VodTimeline.received(id, time, url, restored);
        return true;
    }

    static Boolean stream(OkHttpClient http, OutputStream out, String url, String range, boolean head) throws IOException {
        Request.Builder request = new Request.Builder().url(url).header("Accept-Encoding", "identity");
        if (head) request.head();
        if (range != null && range.matches("bytes=(?:[0-9]+-[0-9]*|-[0-9]+)")) request.header("Range", range);
        Request part = request.build();
        try (Response response = open(http, part)) {
            int code = response.code();
            boolean ok = code == 200 || code == 206;
            String headers = "HTTP/1.1 " + code + (code == 206 ? " Partial Content" : ok ? " OK" : " Error")
                    + "\r\nContent-Type: video/mp4\r\nAccept-Ranges: bytes\r\nCache-Control: no-store\r\nConnection: close\r\n";
            String length = response.header("Content-Length");
            if (ok && length != null) headers += "Content-Length: " + length + "\r\n";
            String contentRange = response.header("Content-Range");
            if (contentRange != null) headers += "Content-Range: " + contentRange + "\r\n";
            try {
                out.write((headers + "\r\n").getBytes(StandardCharsets.US_ASCII));
                if (ok && !head) {
                    try (InputStream in = response.body().byteStream()) {
                        VodDownload.pipe(in, out, null);
                    }
                }
                out.flush();
            } catch (IOException interrupted) {
                // A seek can close the socket. Never append a second HTTP response to a partial MP4.
                return null;
            }
            if (head || !ok) return null;
            boolean original = response.request().url().equals(part.url());
            // A probe of a few bytes is not a restored segment.
            if (original && code == 206 && (length == null || "0".equals(length)
                    || !("bytes 0-" + (response.body().contentLength() - 1) + "/" + length).equals(contentRange))) return null;
            return original;
        }
    }
}
