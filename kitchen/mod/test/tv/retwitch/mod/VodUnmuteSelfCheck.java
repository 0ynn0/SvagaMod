package tv.retwitch.mod;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class VodUnmuteSelfCheck {
    private static final String DIR = "https://example.cloudfront.net/channel/720p60/";
    private static final String QUERY = "?a=2%2B1&other=3-muted.mp4";
    private static final String ORIGINAL = DIR + "752-unmuted.mp4" + QUERY;
    private static final String MUTED = DIR + "752-muted.mp4" + QUERY;
    private static final String ENDPOINT = "http://127.0.0.1:8000/local/audio.mp4";
    private static final String MEDIA = "#EXTM3U\n#EXT-X-MAP:URI=\"init-0.mp4\"\n#EXTINF:8.25,\n751.mp4\n"
            + "#EXTINF:10,\n752-muted.mp4" + QUERY + "\n#EXTINF:2.5,\n753-unmuted.mp4\n#EXT-X-ENDLIST\n";

    public static void main(String[] args) throws Exception {
        assert ORIGINAL.equals(VodUnmute.original(MUTED));
        assert ORIGINAL.equals(VodUnmute.original(ORIGINAL));
        for (String skip : Arrays.asList("intro-muted.mp4", "4.ts", "5-muted.ts", "init-1.mp4", "752.mp4" + QUERY,
                "1-muted.mp4/other.mp4", "2-muted.mp4x")) assert VodUnmute.original(DIR + skip) == null;
        assert VodUnmute.original("https://cdn.invalid/1-muted.mp4") == null;
        assert VodUnmute.original("https://a.cloudfront.net.invalid/1-muted.mp4") == null;
        assert VodUnmute.original(MUTED.replace("https:", "http:")) == null;
        assert !VodUnmute.serve(null, "https://localhost/1-unmuted.mp4", null, false, "1", "0");
        String source = DIR + "index-dvr.m3u8?x=1";
        OkHttpClient offline = new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new IOException("offline");
        }).build();
        String[] lines = VodUnmute.media(source, MEDIA, ENDPOINT, "55", offline).split("\n");
        assert lines[1].contains(DIR + "init-0.mp4") && lines[3].equals(DIR + "751.mp4");
        assert HttpUrl.get(lines[5]).queryParameter("u").equals(ORIGINAL);
        assert HttpUrl.get(lines[5]).queryParameter("t").equals("8250");
        assert HttpUrl.get(lines[7]).queryParameter("u").equals(DIR + "753-unmuted.mp4");
        VodTimeline timeline = VodTimeline.get("55");
        assert timeline.duration == 20750 && timeline.marked.size() == 2;
        assert !timeline.marked.get(8250L).restored;
        VodTimeline.received("56", "8250", ORIGINAL, true);
        assert !timeline.marked.get(8250L).restored;
        VodTimeline.received("55", "8250", ORIGINAL, true);
        VodUnmute.media(source, MEDIA, ENDPOINT, "55", offline);
        assert VodTimeline.get("55").marked.get(8250L).restored;
        String redOnly = VodUnmute.media(source, MEDIA, ENDPOINT, "55", null);
        assert !redOnly.contains(ENDPOINT) && redOnly.contains(MUTED) && redOnly.contains(DIR + "753-muted.mp4");
        VodTimeline.received("55", "8250", ORIGINAL, true);
        assert !VodTimeline.get("55").marked.get(8250L).restored;
        VodUnmute.media(source, MEDIA, ENDPOINT, "55", offline);
        VodTimeline.received("55", "8250", ORIGINAL, false);
        assert !VodTimeline.get("55").marked.get(8250L).restored;
        for (String tag : Arrays.asList("#EXT-X-KEY:METHOD=AES-128,URI=\"secret\"", "#EXT-X-BYTERANGE:1024@0")) {
            assert !VodUnmute.media(source, tag + "\n" + MEDIA, ENDPOINT, "77", null).contains(ENDPOINT);
        }

        List<String[]> batch = LiveRecord.segments(source, MEDIA);
        VodUnmute.preferOriginal(batch.subList(1, 2));
        assert batch.get(1)[0].equals(ORIGINAL) && batch.get(1)[1].equals("10");
        File parts = Files.createTempDirectory("vod-audio").toFile();
        for (int status : new int[]{200, 403, 404, 500, -1, -2}) {
            List<String> urls = new ArrayList<>();
            OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
                Request request = chain.request();
                String url = request.url().toString();
                urls.add(url);
                boolean original = url.equals(ORIGINAL);
                if (original && status == -1) throw new IOException("timed out");
                int code = original && status > 0 ? status : 200;
                String body = !original ? "muted" : status == -2 ? "<html>error</html>" : "1234moofsound";
                Response.Builder r = new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test");
                if (request.header("Range") != null && code == 200) {
                    assert request.header("Range").equals("bytes=1-3");
                    r.header("Content-Range", "bytes 1-3/" + body.length());
                    body = body.substring(1,4);
                    code = 206;
                }
                return r.code(code).header("Content-Length", "" + body.length()).body(ResponseBody.create(null, body)).build();
            }).build();
            ByteArrayOutputStream playback = new ByteArrayOutputStream();
            assert VodUnmute.stream(client, playback, ORIGINAL, null, false) == (status == 200);
            String expected = status == 200 ? "1234moofsound" : "muted";
            assert playback.toString().endsWith("\r\n\r\n" + expected);
            assert urls.equals(status == 200 ? Arrays.asList(ORIGINAL) : Arrays.asList(ORIGINAL, MUTED)) : urls;
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            VodDownload.appendSegments(client, Arrays.asList(batch.get(1)[0]), parts, file, new AtomicLong(),
                    () -> {}, (done, length) -> {});
            assert file.toString().equals(expected);
            if (status == 403 || status == 200) {
                playback.reset();
                VodUnmute.stream(client, playback, ORIGINAL, "bytes=1-3", false);
                assert playback.toString().contains("206 Partial Content");
                assert playback.toString().endsWith(expected.substring(1, 4));
                playback.reset();
                assert VodUnmute.stream(client, playback, ORIGINAL, null, true) == null;
                assert playback.toString().endsWith("\r\n\r\n");
            }
        }
        Files.delete(parts.toPath());
        System.out.println("VodUnmuteSelfCheck OK");
    }
}
