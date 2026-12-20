package tv.retwitch.mod.emotes;

import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import tv.retwitch.mod.ChannelTracker;
import tv.retwitch.mod.CrashReporter;
import tv.retwitch.mod.ads.VaftLog;

/** One session per open VAFT file. No chat text, emote codes, request URLs or exception messages. */
public final class EmoteLog {
    private static volatile EmoteLog active;
    private static final String TAG = "RTEmotes";

    enum Event {
        binds, scans, matches, blocked, reused, waiting, inserted, drawn, refreshes, rewritten,
        memory, queued, pending, disk, ready, animated, retries, fetchFailed, decodeFailed,
        late, pickerBuilds, pickerSections, pickerUrls, errors, rebinds,
        drawn7tv, drawnBttv, drawnFfz
    }

    private static final Event[] EVENTS = Event.values();
    private final int[] counts = new int[EVENTS.length];
    private ScheduledFuture<?> timer;
    private String channel;
    private int details, outstanding, longestMs;
    private boolean dirty, closed;

    private EmoteLog(String channel) {
        this.channel = channel;
    }

    /** Called under VaftLog's lifecycle lock. The timer shares its IO thread. */
    public static void start(ScheduledExecutorService io) {
        try {
            EmoteLog log = new EmoteLog(ChannelTracker.getCurrentChannelId());
            log.timer = io.scheduleWithFixedDelay(() -> {
                try {
                    if (active == log) log.flush();
                } catch (Throwable t) {
                    Log.w(TAG, "emote log flush failed", t);
                    CrashReporter.report(TAG, "emote log flush failed", t);
                }
            }, 5, 5, TimeUnit.SECONDS);
            active = log;
            VaftLog.log("emotes diagnostics v2 channel=" + log.channel
                    + " enabled bttv=" + EmoteSettings.isBttvEnabled() + " ffz=" + EmoteSettings.isFfzEnabled()
                    + " 7tv=" + EmoteSettings.isSevenTvEnabled() + " proxy=" + EmoteSettings.isProxyEnabled());
        } catch (Throwable t) {
            Log.w(TAG, "emote log start failed", t);
            CrashReporter.report(TAG, "emote log start failed", t);
        }
    }

    public static void stop() {
        EmoteLog log = active;
        active = null;
        if (log != null) {
            try {
                log.timer.cancel(false);
                synchronized (log) {
                    log.flush();
                    log.closed = true;
                }
            } catch (Throwable t) {
                Log.w(TAG, "emote log stop failed", t);
                CrashReporter.report(TAG, "emote log stop failed", t);
            }
        }
    }

    /** Flush before changing the label, even if the previous chat was open for less than five seconds. */
    public static void channel(String id, boolean changed) {
        EmoteLog log = active;
        if (log != null) {
            if (changed) log.switchTo(id);
            else log.increment(Event.rebinds);
        }
    }

    synchronized void switchTo(String id) {
        if (closed) return;
        flush();
        channel = id;
    }

    static void count(Event event) {
        EmoteLog log = active;
        if (log != null) log.increment(event);
    }

    static void firstDraw(EmoteSource source) {
        EmoteLog log = active;
        if (log == null || source == EmoteSource.TWITCH) return;
        synchronized (log) {
            log.increment(Event.drawn);
            log.increment(source == EmoteSource.BTTV ? Event.drawnBttv
                    : source == EmoteSource.FFZ ? Event.drawnFfz : Event.drawn7tv);
        }
    }

    synchronized void increment(Event event) {
        counts[event.ordinal()]++;
        dirty = true;
    }

    synchronized void flush() {
        if (closed || !dirty && outstanding == 0) return;
        StringBuilder line = new StringBuilder("emotes stats channel=").append(channel)
                .append(" outstanding=").append(outstanding);
        for (Event event : EVENTS) {
            int value = counts[event.ordinal()];
            if (value != 0) line.append(' ').append(event.name()).append('=').append(value);
        }
        if (longestMs > 0) line.append(" maxImageMs=").append(longestMs);
        if (details > 3) line.append(" suppressed=").append(details - 3);
        Arrays.fill(counts, 0);
        longestMs = 0;
        details = 0;
        dirty = false;
        VaftLog.log(line.toString());
    }

    /** Stage names must be fixed labels. Never include a message body or URL. */
    public static void error(String stage, Throwable error) {
        EmoteLog log = active;
        if (log != null) log.failure(Event.errors, stage, error);
    }

    synchronized void failure(Event event, String stage, Throwable error) {
        if (closed) return;
        increment(event);
        if (++details > 3) return;
        VaftLog.log("emotes error channel=" + channel + " " + stage + " cause="
                + (error == null ? "missing" : error.getClass().getSimpleName())
                + (error instanceof EmoteHttp.HttpError ? " http=" + ((EmoteHttp.HttpError) error).code : ""));
    }

    /** Only third-party emotes. This cache is also used for previews, badges and nick paints. */
    static Image queued(EmoteSource source) {
        EmoteLog log = active;
        return log == null || source == null || source == EmoteSource.TWITCH ? null : log.begin(source);
    }

    synchronized Image begin(EmoteSource source) {
        increment(Event.queued);
        outstanding++;
        return new Image(this, channel, source);
    }

    static final class Image {
        final EmoteLog log;
        final String origin;
        final EmoteSource source;
        final long queuedAt = System.nanoTime();
        long started, firstRequest;
        int bytes = -1;
        String format = "unknown";
        String route = "unresolved";
        boolean disk;

        Image(EmoteLog log, String origin, EmoteSource source) {
            this.log = log;
            this.origin = origin;
            this.source = source;
        }

        void request(String url, String wrapped) {
            started = System.nanoTime();
            if (firstRequest == 0) firstRequest = started;
            route = EmoteProxy.route(url, wrapped);
            disk = false;
        }

        void received(byte[] data) {
            bytes = data.length;
            // A proxy can return an HTML error page with HTTP 200. Never log the body.
            if (bytes >= 12 && data[0] == 'R' && data[8] == 'W' && data[9] == 'E'
                    && data[10] == 'B' && data[11] == 'P') format = "webp";
            else if (bytes >= 3 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F') format = "gif";
            else if (bytes >= 4 && data[0] == (byte) 137 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') format = "png";
            else if (bytes > 0 && data[0] == '<') format = "markup";
        }

        void failed(Throwable error, boolean retry) {
            if (active != log) return;
            long now = System.nanoTime();
            long start = started == 0 ? now : started;
            String stage = bytes < 0 ? "fetch" : "decode";
            log.failure(retry ? Event.retries : bytes < 0 ? Event.fetchFailed : Event.decodeFailed,
                    "stage=" + stage + " origin=" + origin + " provider=" + source + " via=" + route
                            + " disk=" + disk + " bytes=" + bytes + " format=" + format + " retry=" + retry
                            + " queueMs=" + (firstRequest - queuedAt) / 1000000 + " elapsedMs=" + (now - start) / 1000000,
                    error);
        }

        void finish(boolean ready, boolean animated) {
            if (active == log) log.complete(this, ready, animated);
        }
    }

    synchronized void complete(Image image, boolean ready, boolean animated) {
        outstanding--;
        longestMs = Math.max(longestMs, (int) ((System.nanoTime() - image.queuedAt) / 1000000));
        if (!java.util.Objects.equals(channel, image.origin)) {
            increment(Event.late);
            return;
        }
        if (image.disk) increment(Event.disk);
        if (ready) increment(Event.ready);
        if (animated) increment(Event.animated);
    }
}
