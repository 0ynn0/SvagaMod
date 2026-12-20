package tv.retwitch.mod;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javax.net.ssl.SSLException;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import tv.retwitch.mod.ProxyHealth.Issue;
import tv.retwitch.mod.ProxyHealth.Sample;
import tv.retwitch.mod.ads.SsaiSwapEngine;

/** Transport for the picker and the player. Keep account headers off the IVS URL and the local server. */
final class ProxyRequests {
    static final String CONTROL = "lofigirl";
    private final OkHttpClient client;
    private final boolean anonymous;
    private final Supplier<String> auth;
    private volatile boolean cancelled;

    ProxyRequests(OkHttpClient client, ProxyBackend selected, boolean privateViewing, Supplier<String> auth) {
        this.client = client.newBuilder().cache(null).retryOnConnectionFailure(false)
                .cookieJar(okhttp3.CookieJar.NO_COOKIES).followRedirects(false).followSslRedirects(false).build();
        this.anonymous = privateViewing || !selected.isActive();
        this.auth = auth;
    }

    void cancel() {
        cancelled = true;
        client.dispatcher().cancelAll();
        client.connectionPool().evictAll();
    }

    /** Only returned to the caller of this single request. Cache the sample, never the body. */
    static final class Reply {
        final ProxyBackend backend;
        final Sample sample;
        final String body;

        Reply(ProxyBackend backend, Sample sample, String body) {
            this.backend = backend;
            this.sample = sample;
            this.body = body;
        }
    }

    private enum Kind { STATUS, TRANSFER, EXCEPTIONS, MASTER }

    Sample status(ProxyBackend backend, int timeout) {
        return request(backend, Kind.STATUS, backend.base() + "proxy/status", false, timeout).sample;
    }

    Sample transfer(ProxyBackend backend) {
        return request(backend, Kind.TRANSFER, backend.base() + "proxy/transfer", false, 3500).sample;
    }

    Set<String> direct(ProxyBackend backend) {
        Reply result = request(backend, Kind.EXCEPTIONS, backend.base() + "russia-only-channels", false, 1100);
        if (!result.sample.ok()) return null;
        try {
            JSONArray names = new JSONObject(result.body).getJSONArray("channels");
            Set<String> channels = new HashSet<>();
            for (int i = 0; i < names.length(); i++) channels.add(names.getString(i).trim().toLowerCase(Locale.ROOT));
            return channels;
        } catch (Exception invalid) {
            return null;
        }
    }

    Reply master(ProxyBackend backend, String source, String slug, boolean vod, boolean account, int timeout) {
        String url = backend.masterUrl(source, slug, vod, backend.needsCustomUrl() ? ProxySettings.getCustomUrl() : null);
        return request(backend, Kind.MASTER, url, account, timeout);
    }

    Sample probe(ProxyBackend backend, String channel) {
        String slug = channel != null ? channel : CONTROL;
        String source = "https://usher.ttvnw.net/api/channel/hls/" + slug
                + ".m3u8?allow_source=true&allow_audio_only=true&fast_bread=true&playlist_include_framerate=true";
        if (backend == ProxyBackend.TTV_LOL_PRO) {
            Uri signed = SsaiSwapEngine.withAnonymousToken(Uri.parse(source));
            if (signed == null) return new Sample(Issue.NETWORK);
            source = signed.toString();
        }
        return master(backend, source, slug, false, channel != null, 8000).sample;
    }

    /** The player sees localhost and the recorder sees usher. Resolve against the provider's final URL first. */
    static String absoluteVariants(HttpUrl base, String master) {
        String[] lines = master.split("\n", -1);
        boolean changed = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("https://")) continue;
            int start = 0, end = line.length();
            if (line.startsWith("#")) {
                if (!line.startsWith("#EXT-X-MEDIA:") && !line.startsWith("#EXT-X-I-FRAME-STREAM-INF:")
                        && !line.startsWith("#EXT-X-RENDITION-REPORT:")) continue;
                int uri = line.indexOf("URI=\"");
                if (uri < 0) continue;
                start = uri + 5;
                end = line.indexOf('"', start);
                if (end <= start) throw new IllegalArgumentException("Invalid rendition");
                if (line.startsWith("https://", start)) continue;
            }
            HttpUrl absolute = base.resolve(line.substring(start, end));
            if (absolute == null || !absolute.isHttps()) throw new IllegalArgumentException("Invalid variant");
            lines[i] = line.substring(0, start) + absolute + line.substring(end);
            changed = true;
        }
        return changed ? String.join("\n", lines) : master;
    }

    private Reply request(ProxyBackend backend, Kind kind, String url, boolean account, int timeout) {
        Sample sample;
        String body = null;
        long start = System.nanoTime();
        try {
            if (cancelled || url == null || Thread.currentThread().isInterrupted()) {
                return new Reply(backend, new Sample(Issue.CANCELLED), null);
            }
            Request.Builder request = new Request.Builder().url(url).header("Cache-Control", "no-store");
            if (kind == Kind.TRANSFER) request.header("Accept-Encoding", "identity");
            if (kind == Kind.MASTER && account && backend.canAuthorize(url, anonymous)) {
                String token = auth.get();
                if (token != null && !token.isEmpty()) request.header("X-Auth-Token", token);
            }
            OkHttpClient transport = client;
            if (!backend.isReYohoho()) {
                // Older playlist providers and custom templates can redirect. They never get an account header.
                OkHttpClient.Builder builder = client.newBuilder().followRedirects(true);
                if (backend.httpProxy() != null) builder.proxy(backend.httpProxy());
                transport = builder.build();
            }
            Call call = transport.newCall(request.build());
            call.timeout().timeout(timeout, TimeUnit.MILLISECONDS);
            if (cancelled) return new Reply(backend, new Sample(Issue.CANCELLED), null);
            try (Response response = call.execute()) {
                ResponseBody content = response.body();
                if (response.code() != 200 || content == null) {
                    sample = new Sample(Issue.HTTP);
                } else if (!backend.validRelay(response.header("X-RTE-Relay"))) {
                    sample = new Sample(Issue.RELAY);
                } else if (kind == Kind.TRANSFER) {
                    sample = ProxyHealth.transfer(content.byteStream(), content.contentLength());
                } else if (content.source().request(512 * 1024 + 1)) {
                    sample = new Sample(Issue.INVALID);
                } else {
                    body = content.string();
                    sample = kind == Kind.MASTER ? ProxyHealth.master(body)
                            : kind == Kind.STATUS ? ProxyHealth.status(body) : new Sample(null);
                    if (kind == Kind.MASTER && sample.ok()) body = absoluteVariants(response.request().url(), body);
                }
                sample.code = response.code();
            }
        } catch (SSLException tls) {
            sample = new Sample(Issue.TLS);
        } catch (InterruptedIOException timeoutError) {
            sample = new Sample(Issue.TIMEOUT);
        } catch (IOException network) {
            sample = new Sample(Issue.NETWORK);
        } catch (Exception invalid) {
            // HTTP and parsing exceptions may include the signed URL or body.
            sample = new Sample(Issue.INVALID);
        }
        sample.ms = (int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        if (kind == Kind.TRANSFER) sample.transfer = true;
        return new Reply(backend, sample, sample.ok() ? body : null);
    }
}
