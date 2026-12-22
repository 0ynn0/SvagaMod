package tv.retwitch.mod;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/** VOD seekbar state. Only the active check queue needs the actual media URLs. */
final class VodTimeline {
    private static final Map<String, VodTimeline> RECENT = new LinkedHashMap<String, VodTimeline>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, VodTimeline> e) {
            return size() > 6;
        }
    };

    static final class Part {
        final long start, end;
        final int source;
        volatile boolean restored;
        boolean checking, checked;

        Part(long start, long end, String url) {
            this.start = start;
            this.end = end;
            source = url.hashCode();
        }
    }

    private static final int PARALLEL = 3;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(PARALLEL, task -> {
        Thread thread = new Thread(task, "RTVodAudio");
        thread.setDaemon(true);
        return thread;
    });
    private static final ArrayDeque<Check> pending = new ArrayDeque<>();
    private static int workers;

    private static final class Check {
        final Part part;
        final String url;
        final OkHttpClient client;

        Check(Part part, String url, OkHttpClient client) {
            this.part = part;
            this.url = url;
            this.client = client;
        }
    }

    private boolean unmute;
    long duration;
    final TreeMap<Long, Part> marked = new TreeMap<>();

    void append(long millis, String candidate) {
        if (millis <= 0) return;
        if (candidate != null) marked.put(duration, new Part(duration, duration + millis, candidate));
        duration += millis;
    }

    static synchronized VodTimeline get(String id) {
        return RECENT.get(id);
    }

    static synchronized void stop() {
        pending.clear();
        RECENT.clear();
    }

    /** Reuse work on playlist refresh, but never transfer a result to a different rendition. */
    static synchronized void publish(String id, VodTimeline next, Map<Long, String> urls, OkHttpClient client) {
        next.unmute = client != null;
        VodTimeline previous = RECENT.put(id, next);
        if (!next.unmute || previous != null && !previous.unmute) previous = null;
        pending.clear();
        OkHttpClient http = null;
        for (Map.Entry<Long, Part> item : next.marked.entrySet()) {
            Part p = item.getValue();
            Part old = previous == null ? null : previous.marked.get(p.start);
            if (old != null && old.end == p.end && old.source == p.source) {
                item.setValue(old);
                p = old;
            }
            if (client == null || p.checked || p.checking) continue;
            if (http == null) http = client.newBuilder().callTimeout(5, TimeUnit.SECONDS)
                    .followRedirects(false).retryOnConnectionFailure(false).build();
            pending.add(new Check(p, urls.get(p.start), http));
        }
        for (int i = 0; i < pending.size() && workers < PARALLEL; i++) {
            workers++;
            POOL.execute(VodTimeline::runChecks);
        }
        VodSeekMarks.refresh();
    }

    private static void runChecks() {
        while (true) {
            Check check;
            synchronized (VodTimeline.class) {
                check = pending.poll();
                if (check == null) {
                    workers--;
                    return;
                }
                if (check.part.checked) continue;
                check.part.checking = true;
            }
            boolean available = VodUnmute.available(check.client, check.url);
            synchronized (VodTimeline.class) {
                check.part.checking = false;
                // Playback may already have returned the actual file or fallen back to muted.
                if (!check.part.checked) update(check.part, available);
            }
        }
    }

    private static void update(Part p, boolean original) {
        p.checked = true;
        if (p.restored != original) {
            p.restored = original;
            VodSeekMarks.refresh();
        }
    }

    static synchronized void received(String id, String time, String url, boolean original) {
        VodTimeline current = get(id);
        if (current == null || !current.unmute || time == null) return;
        try {
            Part p = current.marked.get(Long.parseLong(time));
            if (p != null && p.source == url.hashCode()) update(p, original);
        } catch (NumberFormatException ignored) {
            // Invalid marker metadata must not interrupt playback.
        }
    }
}
