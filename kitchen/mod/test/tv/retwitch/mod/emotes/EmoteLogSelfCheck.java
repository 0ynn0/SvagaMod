package tv.retwitch.mod.emotes;

import java.io.IOException;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import tv.retwitch.mod.ads.VaftLog;

/** JVM, -ea. Exercise the real asynchronous log writer with an in-memory file and no Android/network calls. */
public final class EmoteLogSelfCheck {
    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static void main(String[] args) throws Exception {
        StringWriter file = new StringWriter();
        ScheduledExecutorService io = (ScheduledExecutorService) field(VaftLog.class, "IO").get(null);
        assert EmoteLog.queued(EmoteSource.SEVENTV) == null;
        field(VaftLog.class, "writer").set(null, file);
        EmoteLog.start(io);
        try {
            EmoteLog.channel("111", true);
            EmoteLog.channel("111", false);
            EmoteLog.count(EmoteLog.Event.binds);
            EmoteLog.firstDraw(EmoteSource.BTTV);
            assert EmoteLog.queued(EmoteSource.TWITCH) == null;
            assert EmoteLog.queued(null) == null;
            String secret = "https://cdn.7tv.app/emote/SECRET/2x.webp?token=SECRET";
            EmoteLog.Image old = EmoteLog.queued(EmoteSource.FFZ);
            old.request(secret, secret);
            EmoteLog.channel("222", true);
            old.finish(true, true);

            EmoteLog.Image image = EmoteLog.queued(EmoteSource.SEVENTV);
            image.request(secret, "https://ext.rte.net.ru:8443/" + secret);
            image.failed(new EmoteHttp.HttpError(502, secret), true);
            image.request(secret, "https://starege.rte.net.ru/" + secret);
            image.disk = true;
            image.received("RIFF1234WEBP".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            image.failed(new IOException(secret), false);
            image.finish(false, false);
            EmoteLog.Image missing = EmoteLog.queued(EmoteSource.BTTV);
            missing.request(secret, secret);
            missing.failed(new EmoteHttp.HttpError(404, secret), false);
            missing.finish(false, false);
            for (int i = 0; i < 50; i++) EmoteLog.error("chat.bind", new IOException(secret));
            EmoteLog.channel("333", true);
            EmoteLog.Image ok = EmoteLog.queued(EmoteSource.SEVENTV);
            ok.finish(true, true);
            EmoteLog.firstDraw(EmoteSource.SEVENTV);
            EmoteLog.Image pending = EmoteLog.queued(EmoteSource.BTTV);
            VaftLog.setEnabled(null, false);
            pending.failed(new IOException(secret), false);
            pending.finish(false, false);
            EmoteLog.error("after-stop", new IOException());
            assert EmoteLog.queued(EmoteSource.SEVENTV) == null;
            io.submit(() -> {}).get(3, TimeUnit.SECONDS);

            String log = file.toString();
            assert log.contains("emotes diagnostics v2") && !log.contains("SECRET") && !log.contains("https://") : log;
            assert !log.contains("after-stop") && log.contains("log stopped") : log;
            assert log.contains("via=ext.rte.net.ru:8443") && log.contains("http=502") && log.contains("retry=true") : log;
            assert log.contains("via=starege.rte.net.ru disk=true bytes=12 format=webp") : log;
            assert log.contains("stage=decode") && log.contains("via=direct") && log.contains("http=404") : log;
            assert log.split("emotes error", -1).length == 4 : log;
            String[] intervals = log.split("emotes stats channel=");
            assert intervals.length == 4 : log;
            assert intervals[1].startsWith("111 outstanding=1") && intervals[1].contains("rebinds=1")
                    && intervals[1].contains("drawnBttv=1") : log;
            assert intervals[2].startsWith("222 outstanding=0") && intervals[2].contains("late=1")
                    && intervals[2].contains("retries=1 fetchFailed=1 decodeFailed=1")
                    && intervals[2].contains("errors=50") && intervals[2].contains("suppressed=50")
                    && !intervals[2].contains("ready=") : log;
            assert intervals[3].startsWith("333 outstanding=1") && intervals[3].contains("ready=1 animated=1")
                    && intervals[3].contains("drawn7tv=1") && !intervals[3].contains("errors=") : log;
            System.out.println("EmoteLogSelfCheck OK");
        } finally {
            EmoteLog.stop();
            io.shutdownNow();
        }
    }
}
