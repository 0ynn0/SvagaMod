package tv.retwitch.mod;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import tv.retwitch.mod.ProxyHealth.Issue;
import tv.retwitch.mod.ProxyHealth.Sample;
import tv.retwitch.mod.ProxyRequests.Reply;

import static tv.retwitch.mod.ProxyBackend.*;

/** Run like PlaylistSelfCheck. Python 3 generates the same SHAKE256 fixture as the origin. No sockets. */
public final class ProxySelfCheck {
    private static final String LIVE = "https://usher.ttvnw.net/api/channel/hls/alpha.m3u8?sig=example&allow_source=true";
    private static final String VOD = "https://usher.ttvnw.net/vod/123.m3u8?sig=example";
    private static final String OK = "{\"overload\":{\"inflight\":57,\"maxInflight\":64}}";
    private static byte[] file;

    private static String master(int height, double fps) {
        return "#EXTM3U\n#EXT-X-TWITCH-INFO:USER-COUNTRY=\"NL\"\n#EXT-X-STREAM-INF:RESOLUTION=1920x"
                + height + ",FRAME-RATE=" + fps + "\nhttps://media.invalid/variant\n";
    }

    private static final class Origin {
        final List<Request> seen = Collections.synchronizedList(new ArrayList<>());
        final Set<String> bad = ConcurrentHashMap.newKeySet();
        final Set<String> stalled = ConcurrentHashMap.newKeySet();
        boolean offline, direct, redirect, marker;
        int delay;
        CountDownLatch slowTransfer;
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch completed = new CountDownLatch(1);
        final AtomicInteger credentials = new AtomicInteger();

        ProxyRequests requests(boolean privateViewing) {
            return requests(AUTO, privateViewing);
        }

        ProxyRequests requests(ProxyBackend selected, boolean privateViewing) {
            OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
                Request request = chain.request();
                seen.add(request);
                String path = request.url().encodedPath();
                String host = request.url().host().split("\\.")[0];
                int code = 200;
                String text;
                byte[] data = null;
                if (path.equals("/proxy/status")) text = OK;
                else if (path.equals("/russia-only-channels")) text = direct ? "{\"channels\":[\"AlPhA\"]}" : "{\"channels\":[]}";
                else if (path.equals("/proxy/transfer")) {
                    if (slowTransfer != null && host.equals("proxy4")) {
                        started.countDown();
                        try { slowTransfer.await(4, TimeUnit.SECONDS); }
                        catch (InterruptedException stopped) { throw new java.io.InterruptedIOException(); }
                        completed.countDown();
                    }
                    data = stalled.contains(host) ? Arrays.copyOf(file, 16366) : file;
                    text = "";
                } else {
                    if (delay > 0) try { Thread.sleep(delay); } catch (InterruptedException stopped) { throw new java.io.InterruptedIOException(); }
                    if (redirect) code = 302;
                    else if (offline && !path.contains("lofigirl")) code = 404;
                    boolean best = path.contains("alpha") ? host.equals("proxy7") : host.equals("proxy4");
                    text = bad.contains(host) ? "#EXTM3U\n#EXTINF:2\nsegment" : master(best ? 1080 : 720, 59.94);
                }
                Response.Builder response = new Response.Builder().code(code).message("mock").request(request)
                        .protocol(Protocol.HTTP_1_1).body(ResponseBody.create(null,
                                data == null ? text.getBytes(StandardCharsets.UTF_8) : data));
                if (marker) response.header("X-RTE-Relay", "eventlab-ddg");
                if (redirect) response.header("Location", "https://external.invalid/");
                return response.build();
            }).build();
            return new ProxyRequests(client, selected, privateViewing, () -> {
                credentials.incrementAndGet();
                return "fixture-secret";
            });
        }
    }

    public static void main(String[] args) throws Exception {
        Process generator = new ProcessBuilder("python3", "-c",
                "import hashlib,sys;sys.stdout.buffer.write(hashlib.shake_256(b'rte-quality/proxy/transfer/v1').digest(51200))").start();
        file = generator.getInputStream().readAllBytes();
        assert generator.waitFor() == 0;
        assert ProxyHealth.transfer(new ByteArrayInputStream(file), -1).ok();
        assert ProxyHealth.transfer(new ByteArrayInputStream(file, 0, 16366), 51200).bytes == 16366;
        assert ProxyHealth.transfer(new ByteArrayInputStream(file), 16366).issue == Issue.SHORT;
        assert ProxyHealth.transfer(new ByteArrayInputStream(new byte[51200]), -1).issue == Issue.HASH;
        assert ProxyHealth.transfer(new ByteArrayInputStream(new byte[51201]), -1).issue == Issue.SHORT;
        Sample stalled = ProxyHealth.transfer(new InputStream() {
            int remaining = 16366;
            @Override public int read() throws SocketTimeoutException {
                if (remaining-- <= 0) throw new SocketTimeoutException();
                return 1;
            }
        }, -1);
        assert stalled.issue == Issue.TIMEOUT && stalled.bytes == 16366;
        assert ProxyHealth.status(OK).ok();
        assert ProxyHealth.status(OK.replace("57", "58")).issue == Issue.LOAD;
        assert !ProxyHealth.master("#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=1x720\n").ok();
        assert !ProxyHealth.master(master(720, 30).replace("#EXTM3U", "#EXTM3U-error")).ok();
        assert !ProxyHealth.master(master(720, 30).replace("https://media.invalid/variant", "<html>error</html>")).ok();
        String relative = "#EXTM3U\r\n#EXT-X-MEDIA:TYPE=AUDIO,URI=\"audio/en.m3u8\"\r\n"
                + "#EXT-X-STREAM-INF:RESOLUTION=1280x720\r\n../live/index.m3u8?sig=a%2Bb\r\n";
        assert ProxyHealth.master(relative).ok();
        String resolved = ProxyRequests.absoluteVariants(okhttp3.HttpUrl.get("https://provider.invalid/a/b/master.m3u8"), relative);
        assert resolved.contains("URI=\"https://provider.invalid/a/b/audio/en.m3u8\"");
        assert resolved.contains("https://provider.invalid/a/live/index.m3u8?sig=a%2Bb");
        Sample result = ProxyHealth.master(master(1080, 30) + "#EXT-X-STREAM-INF:RESOLUTION=1920x1080,FRAME-RATE=59.94\nhi\n");
        assert result.height == 1080 && result.fps == 59.94 && result.country.equals("NL");
        assert ProxyHealth.master(master(720, 60).replace("COUNTRY=", "COUNTRY\",VALUE=")).country.equals("NL");
        assert result.beats(ProxyHealth.master(master(1080, 30)), 100);
        assert !result.beats(ProxyHealth.master(master(1440, 30)), 0);
        result.ms = 100;
        Sample faster = ProxyHealth.master(master(1080, 59.94));
        assert !faster.beats(result, 100);
        result.ms++;
        assert faster.beats(result, 100);
        registryAndAuth();
        history();
        playback();
        slowPrimary();
        System.out.println("ProxySelfCheck OK");
    }

    private static void registryAndAuth() throws Exception {
        assert saved(null) == DISABLED && saved("removed") == DISABLED;
        for (ProxyBackend backend : values()) assert saved(backend.name()) == backend;
        assert !TTV_LOL_PRO.supportsVod() && TTV_LOL_PRO.httpProxy() != null;
        assert "https://custom/alpha".equals(CUSTOM.masterUrl(LIVE, "alpha", false, "https://custom/{channel}"));
        assert !CUSTOM.canAuthorize(RTE_PROXY4.base() + LIVE, false);
        assert !RTE_PROXY4.canAuthorize("https://proxy4.rte.net.ru.invalid/" + LIVE, false);
        assert !RTE_PROXY4.canAuthorize(RTE_PROXY4.base() + "https://external.invalid/", false);
        assert LUMINOUS_EU.masterUrl(VOD, "123", true, null).contains("/vod/123?");
        assert PERFPROD_AS.masterUrl(LIVE, "alpha", false, null).contains(".m3u8%3F");
        Origin origin = new Origin();
        ProxyRoutes disabled = new ProxyRoutes(origin.requests(DISABLED, false));
        assert disabled.load(DISABLED, LIVE, "alpha", false, false, null) == null && origin.seen.isEmpty();
        assert disabled.check(RTE_PROXY4, "alpha", true).ok() && origin.credentials.get() == 0;
        ProxyRequests requests = origin.requests(false);
        assert requests.status(RTE_PROXY4, 1500).ok() && requests.transfer(RTE_PROXY4).ok();
        assert requests.probe(RTE_PROXY4, null).ok();
        assert requests.master(RTE_PROXY16, LIVE, "alpha", false, true, 2000).sample.issue == Issue.RELAY;
        origin.marker = true;
        assert requests.master(RTE_PROXY16, LIVE, "alpha", false, true, 2000).sample.ok();
        assert requests.master(LUMINOUS_EU, LIVE, "alpha", false, true, 2000).sample.ok();
        assert origin.requests(true).master(RTE_PROXY4, VOD, "123", true, true, 2000).sample.ok();
        assert origin.credentials.get() == 0;
        for (Request seen : origin.seen) assert seen.header("X-Auth-Token") == null;
        assert requests.probe(RTE_PROXY19, "alpha").ok();
        Request check = origin.seen.get(origin.seen.size() - 1);
        assert check.url().port() == 9443 && "fixture-secret".equals(check.header("X-Auth-Token"));
        origin.redirect = true;
        int n = origin.seen.size();
        assert requests.master(RTE_PROXY4, LIVE, "alpha", false, true, 1000).sample.code == 302;
        assert origin.seen.size() == n + 1;
        for (Request request : origin.seen) assert !request.url().toString().contains("fixture-secret");
    }

    private static void history() throws Exception {
        AtomicLong clock = new AtomicLong();
        ProxyHealth health = new ProxyHealth(clock::get);
        assert health.order(AUTO, RTE_PROXY16, null).toString().equals("[RTE_PROXY4, RTE_PROXY7, RTE_PROXY5, RTE_BACKUP_RO, RTE_PROXY6, RTE_PROXY9, RTE_PROXY13, RTE_PROXY8, RTE_PROXY10, RTE_PROXY14, RTE_PROXY18, RTE_PROXY15, RTE_PROXY11, RTE_PROXY20, RTE_PROXY19, RTE_PROXY17, RTE_PROXY16]");
        assert health.order(AUTO, RTE_PROXY9, null).get(0) == RTE_PROXY9;
        health.put("s:RTE_PROXY9", new Sample(Issue.HTTP), ProxyHealth.STATUS);
        assert health.order(AUTO, RTE_PROXY9, null).get(0) != RTE_PROXY9;
        clock.set(30_000);
        assert health.order(AUTO, RTE_PROXY9, null).get(0) == RTE_PROXY9;
        for (int ttl : new int[]{ProxyHealth.STATUS, ProxyHealth.TRANSFER, ProxyHealth.MASTER}) {
            health.put("test", new Sample(null), ttl);
            clock.addAndGet(ttl - 1);
            assert health.get("test") != null;
            clock.incrementAndGet();
            assert health.get("test") == null;
        }
        String key = ProxyHealth.key(RTE_PROXY4, "alpha");
        long oldRequest = health.begin(key);
        long newRequest = health.begin(key);
        health.finish(key, newRequest, ProxyHealth.master(master(1080, 60)), ProxyHealth.MASTER);
        health.finish(key, oldRequest, new Sample(Issue.HTTP), ProxyHealth.MASTER);
        assert health.get(key).height == 1080;
        assert health.get(ProxyHealth.key(RTE_PROXY4, "alpha/pip")) == null;
        health.put(ProxyHealth.key(RTE_PROXY9, "alpha"), ProxyHealth.master(master(2160, 30)), ProxyHealth.MASTER);
        health.put(ProxyHealth.key(RTE_PROXY13, "alpha"), ProxyHealth.master(master(1440, 60)), ProxyHealth.MASTER);
        assert health.order(AUTO, null, "alpha").subList(0, 3).equals(Arrays.asList(RTE_PROXY9, RTE_PROXY13, RTE_PROXY4));
        health.put("s:RTE_PROXY9", new Sample(Issue.LOAD), ProxyHealth.STATUS);
        assert health.order(AUTO, null, "alpha").get(0) == RTE_PROXY13;
        health.put(ProxyHealth.key(RTE_PROXY4, null), new Sample(Issue.CHANNEL), ProxyHealth.MASTER);
        assert health.order(AUTO, RTE_PROXY4, null).get(0) == RTE_PROXY4;
        CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(1);
        FutureTask<Sample> old = new FutureTask<>(() -> health.measure("old", 100, false, () -> {
            start.countDown();
            done.await();
            return new Sample(null);
        }));
        new Thread(old).start();
        assert start.await(1, TimeUnit.SECONDS);
        health.close();
        done.countDown();
        assert !old.get().ok() && health.get("old") == null;
    }

    /** A warm ranking cannot guarantee that the current network still passes a full transfer. */
    private static void slowPrimary() throws Exception {
        Origin origin = new Origin();
        origin.slowTransfer = new CountDownLatch(1);
        ProxyRoutes routes = new ProxyRoutes(origin.requests(false));
        routes.health.put(ProxyHealth.key(RTE_PROXY4, "alpha"), ProxyHealth.master(master(1080, 60)), ProxyHealth.MASTER);
        routes.health.put(ProxyHealth.key(RTE_PROXY7, "alpha"), ProxyHealth.master(master(720, 30)), ProxyHealth.MASTER);
        FutureTask<Reply> loading = new FutureTask<>(() -> routes.load(AUTO, LIVE, "alpha", false, false, RTE_PROXY4));
        new Thread(loading).start();
        try {
            assert origin.started.await(1, TimeUnit.SECONDS);
            assert loading.get(2, TimeUnit.SECONDS).backend == RTE_PROXY7;
        } finally {
            origin.slowTransfer.countDown();
        }
        assert origin.completed.await(1, TimeUnit.SECONDS);
        // Joining the shared transfer must not start another playback request for the losing route.
        assert routes.health.measure("t:" + RTE_PROXY4, ProxyHealth.TRANSFER, false,
                () -> { throw new AssertionError("duplicate transfer"); }).ok();
        assert origin.credentials.get() == 1;
    }

    private static void playback() throws Exception {
        Origin origin = new Origin();
        ProxyRoutes routes = new ProxyRoutes(origin.requests(false));
        origin.delay = 80;
        ProxyRoutes shared = routes;
        List<FutureTask<Sample>> tasks = new ArrayList<>();
        for (String channel : Arrays.asList("alpha", "bravo", "alpha")) {
            FutureTask<Sample> task = new FutureTask<>(() -> shared.check(RTE_PROXY4, channel, false));
            tasks.add(task);
            new Thread(task).start();
        }
        for (FutureTask<Sample> task : tasks) assert task.get().ok();
        assert origin.seen.size() == 5 : origin.seen.size(); // direct list, status, transfer, two channels
        routes.check(RTE_PROXY4, "alpha", false);
        assert origin.seen.size() == 5;
        routes.check(RTE_PROXY4, "alpha", true);
        assert origin.seen.size() == 8;
        origin.delay = 0;
        Reply winner = routes.load(AUTO, LIVE, "alpha", false, false, null);
        assert winner.backend == RTE_PROXY7 && winner.body.contains("1080");
        assert routes.check(RTE_PROXY7, "bravo", false).height == 720;
        assert routes.health.order(AUTO, null, "bravo").get(0) == RTE_PROXY4;
        assert routes.health.order(AUTO, null, "alpha").get(0) == RTE_PROXY7;
        assert routes.health.order(RTE_PROXY4, RTE_PROXY7, "alpha").get(0) == RTE_PROXY4;
        origin.bad.add("proxy7");
        Reply backup = routes.load(RTE_PROXY7, LIVE, "alpha", false, false, null);
        assert backup.sample.ok() && backup.backend != RTE_PROXY7;
        assert routes.load(RTE_PROXY4, VOD, "123", true, false, null).sample.ok();
        origin.offline = true;
        assert routes.check(RTE_PROXY4, "alpha", true).issue == Issue.CHANNEL;
        Reply none = routes.load(AUTO, LIVE, "alpha", false, false, null);
        assert none == null || none.body == null;
        origin = new Origin();
        origin.stalled.add("proxy4");
        routes = new ProxyRoutes(origin.requests(false));
        assert routes.load(RTE_PROXY4, LIVE, "alpha", false, false, null).backend == RTE_PROXY7;
        for (Request request : origin.seen) assert !request.url().toString().startsWith(RTE_PROXY4.base() + "https:");
        origin = new Origin();
        for (ProxyBackend backend : values()) if (backend.isReYohoho()) {
            origin.bad.add(backend.base().split("[.]")[0].substring("https://".length()));
        }
        Reply external = new ProxyRoutes(origin.requests(false)).load(AUTO, LIVE, "alpha", false, false, null);
        assert external.sample.ok() && external.backend == LUMINOUS_EU;
        origin = new Origin();
        origin.direct = true;
        assert new ProxyRoutes(origin.requests(false)).load(AUTO, LIVE, "alpha", false, false, null).sample.issue == Issue.DIRECT;
        assert origin.seen.size() == 1;
    }
}
