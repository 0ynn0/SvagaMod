package tv.retwitch.mod;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Deterministic CDN responses, no Android runtime or external network required. */
public final class VodProbeSelfCheck {
    private static final String DIR = "https://cdn.cloudfront.net/another_channel/720p60/";
    private static final String ENDPOINT = "http://127.0.0.1:8000/local/audio.mp4";

    public static void main(String[] args) throws Exception {
        StringBuilder text = new StringBuilder("#EXTM3U\n#EXTINF:2,\n0.mp4\n");
        for (int i = 1; i <= 8; i++) text.append("#EXTINF:10,\n").append(i).append("-muted.mp4?x=3\n");
        String media = text.toString();
        CountDownLatch started = new CountDownLatch(3), release = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            assert url.endsWith("-unmuted.mp4?x=3");
            assert "bytes=0-7".equals(chain.request().header("Range"));
            assert !chain.call().isCanceled();
            requests.incrementAndGet();
            started.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new IOException("blocked");
            } catch (InterruptedException interrupted) {
                throw new IOException(interrupted);
            }
            if (url.contains("/6-")) throw new IOException("offline");
            int code = url.contains("/4-") ? 403 : url.contains("/5-") ? 404 : url.contains("/7-") ? 200 : 206;
            String bytes = url.contains("/3-") || url.contains("/360p/") ? "<html>!!" : "1234emsg";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(code).message("test").header("Content-Range", "bytes 0-7/2000")
                    .body(ResponseBody.create(null, bytes)).build();
        }).build();

        String source = DIR + "index-dvr.m3u8";
        VodUnmute.media(source, media, ENDPOINT, "51", client);
        assert started.await(3, TimeUnit.SECONDS);
        assert requests.get() == 3;
        assert !VodTimeline.get("51").marked.get(2000L).restored;
        // A playback fallback wins even if a successful probe arrives later.
        VodTimeline.received("51", "12000", DIR + "2-unmuted.mp4?x=3", false);
        VodUnmute.media(source, media, ENDPOINT, "51", client);
        release.countDown();
        awaitChecks("51");
        assert requests.get() == 8 : requests;
        VodTimeline timeline = VodTimeline.get("51");
        assert timeline.marked.size() == 8;
        for (VodTimeline.Part part : timeline.marked.values()) {
            assert part.restored == (part.start == 2000 || part.start == 62000 || part.start == 72000) : part.start;
        }
        VodUnmute.media(source, media, ENDPOINT, "51", client);
        awaitChecks("51");
        assert requests.get() == 8;
        VodUnmute.media(source.replace("720p60","360p"), media, ENDPOINT, "51", client);
        awaitChecks("51");
        assert requests.get() == 16;
        VodTimeline.received("51", "2000", DIR + "1-unmuted.mp4?x=3", true);
        assert !VodTimeline.get("51").marked.get(2000L).restored;
        VodTimeline.received("51", "2000", DIR.replace("720p60","360p") + "1-unmuted.mp4?x=3", true);
        assert VodTimeline.get("51").marked.get(2000L).restored;
        VodTimeline.stop();
        assert VodTimeline.get("51") == null;
        System.out.println("VodProbeSelfCheck OK");
    }

    private static void awaitChecks(String id) throws Exception {
        for (int i = 0; i < 300; i++) {
            synchronized (VodTimeline.class) {
                boolean done = true;
                for (VodTimeline.Part p : VodTimeline.get(id).marked.values()) done &= p.checked && !p.checking;
                if (done) return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("checks did not finish");
    }
}
