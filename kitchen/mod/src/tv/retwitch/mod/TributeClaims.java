package tv.retwitch.mod;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Consumer;

/** All queue mutations are on the main thread. A sent gift is never retried on timeout. */
final class TributeClaims {
    private static volatile TributeClaims active;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final String owner;
    private final Consumer<String> send;
    private final Consumer<String> result;
    private final ArrayDeque<String[]> pending = new ArrayDeque<>();
    private final LinkedHashSet<String> seen = new LinkedHashSet<>();
    private final Runnable timeout = () -> complete("unknown");
    private final Runnable next = this::drain;
    private long earliest;
    private String current;

    TributeClaims(String owner, Consumer<String> send, Consumer<String> result) {
        this.owner = owner;
        this.send = send;
        this.result = result;
    }

    void start() {
        stop();
        active = this;
    }

    static void stop() {
        TributeClaims previous = active;
        active = null;
        if (previous != null) {
            MAIN.removeCallbacks(previous.timeout);
            MAIN.removeCallbacks(previous.next);
            previous.pending.clear();
            previous.current = null;
        }
    }

    static boolean wanted() { return active != null; }

    private static boolean live(String room) {
        return room != null && room.equals(ChannelTracker.getCurrentChannelId()) && ChannelTracker.getCurrentVodId() == null;
    }

    static void onMessage(Map<?, ?> tags, String message) {
        TributeClaims session = active;
        if (session == null || tags == null || !(tags.get("room-id") instanceof String)) return;
        String room = (String) tags.get("room-id");
        if (!live(room)) return;
        for (String id : TributeGiftLinks.extract(message)) {
            MAIN.post(() -> session.offer(room, id));
        }
    }

    private boolean valid() {
        return active == this && TributeGifts.enabled(AppContext.get(), owner);
    }

    private void offer(String room, String id) {
        if (!valid() || !live(room) || pending.size() >= 8 || !seen.add(id)) return;
        if (seen.size() > 10000) seen.remove(seen.iterator().next());
        pending.add(new String[]{room, id});
        drain();
    }

    private void drain() {
        if (current != null || pending.isEmpty() || !valid()) return;
        MAIN.removeCallbacks(next);
        if (SystemClock.uptimeMillis() < earliest) {
            MAIN.postAtTime(next, earliest);
            return;
        }
        while (!pending.isEmpty()) {
            String[] gift = pending.remove();
            if (!live(gift[0])) continue;
            current = gift[1];
            earliest = SystemClock.uptimeMillis() + 500;
            MAIN.postDelayed(timeout, 15000);
            try { send.accept(current); }
            catch (RuntimeException failed) { complete("unknown"); }
            return;
        }
    }

    void reply(String data) {
        if (valid() && current != null && data != null && data.startsWith(current + ":")) {
            complete(data.substring(current.length() + 1));
        }
    }

    private void complete(String status) {
        MAIN.removeCallbacks(timeout);
        current = null;
        if (!valid()) return;
        if ("login".equals(status) || "limit".equals(status) || "unknown".equals(status)) stop();
        result.accept(status);
        drain();
    }
}
