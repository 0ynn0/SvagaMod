package tv.retwitch.mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Playback only. Store times, never manifest URLs, account data or media. */
final class VodTimeline {
    private static final Map<String, VodTimeline> RECENT = new LinkedHashMap<String, VodTimeline>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, VodTimeline> e) {
            return size() > 6;
        }
    };

    static final class Part {
        final long start, end;
        volatile boolean restored;
        Part(long start, long end) {
            this.start = start;
            this.end = end;
        }
    }

    long duration;
    final TreeMap<Long, Part> marked = new TreeMap<>();

    void append(long millis, boolean muted) {
        if (millis <= 0) return;
        if (muted) marked.put(duration, new Part(duration, duration + millis));
        duration += millis;
    }

    static synchronized VodTimeline get(String id) {
        return RECENT.get(id);
    }

    static synchronized void publish(String id, VodTimeline next) {
        VodTimeline previous = RECENT.put(id, next);
        if (previous != null) {
            for (Part p : next.marked.values()) {
                Part old = previous.marked.get(p.start);
                p.restored = old != null && old.end == p.end && old.restored;
            }
        }
        VodSeekMarks.refresh();
    }

    static synchronized void received(String id, String time, boolean original) {
        VodTimeline current = get(id);
        if (current == null || time == null) return;
        try {
            Part p = current.marked.get(Long.parseLong(time));
            if (p != null && p.restored != original) {
                p.restored = original;
                VodSeekMarks.refresh();
            }
        } catch (NumberFormatException ignored) {
            // Invalid marker metadata must not interrupt playback.
        }
    }
}
