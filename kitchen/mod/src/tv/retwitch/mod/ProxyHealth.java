package tv.retwitch.mod;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Per-network history. Only measurements go here, never a URL, a credential or a playlist. */
final class ProxyHealth {
    static final int STATUS = 15_000, TRANSFER = 600_000, MASTER = 300_000, FAILURE = 30_000;
    static final int BYTES = 51_200;
    static final String SHA256 = "3371533d519c73e4e54aa8de9546db3e4cfa432f0caa9fccdd92ea25253a4262";
    private static final Pattern COUNTRY = Pattern.compile("USER-COUNTRY(?:\",VALUE=|=)\"([A-Z]{2})\"");
    private static final Pattern HEIGHT = Pattern.compile("RESOLUTION=\\d+x(\\d{1,5})");
    private static final Pattern FPS = Pattern.compile("FRAME-RATE=(\\d{1,3}(?:\\.\\d+)?)");

    enum Issue { LOAD, HTTP, TIMEOUT, TLS, RELAY, NETWORK, INVALID, SHORT, HASH, CHANNEL, DIRECT, CANCELLED }

    static final class Sample {
        final Issue issue;
        int code, bytes, height, ms;
        double fps;
        String country, load;
        boolean transfer;

        Sample(Issue issue) { this.issue = issue; }
        boolean ok() { return issue == null; }

        boolean beats(Sample other, int margin) {
            if (height != other.height) return height > other.height;
            if (fps != other.fps) return fps > other.fps;
            return ms + margin < other.ms;
        }
    }

    static Sample status(String text) throws Exception {
        JSONObject load = new JSONObject(text).getJSONObject("overload");
        int busy = load.getInt("inflight"), max = load.getInt("maxInflight");
        if (busy < 0 || max <= 0) return new Sample(Issue.INVALID);
        Sample result = new Sample(10L * busy >= 9L * max ? Issue.LOAD : null);
        result.load = busy + "/" + max;
        return result;
    }

    /** Read to EOF, including when a server advertises no Content-Length. The call deadline covers every read. */
    static Sample transfer(InputStream stream, long length) throws Exception {
        int count = 0;
        Issue issue = Issue.SHORT;
        if (length == -1 || length == BYTES) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            try {
                while (count <= BYTES) {
                    int n = stream.read(buf, 0, Math.min(buf.length, BYTES + 1 - count));
                    if (n < 0) break;
                    count += n;
                    digest.update(buf, 0, n);
                }
                if (count == BYTES) {
                    StringBuilder hex = new StringBuilder(64);
                    for (byte b : digest.digest()) hex.append(Integer.toHexString(256 + (b & 255)), 1, 3);
                    issue = SHA256.contentEquals(hex) ? null : Issue.HASH;
                }
            } catch (java.io.InterruptedIOException timeout) {
                issue = Issue.TIMEOUT;
            } catch (IOException truncated) {
                issue = Issue.SHORT;
            }
        }
        Sample result = new Sample(issue);
        result.bytes = count;
        result.transfer = true;
        return result;
    }

    static Sample master(String text) {
        if (!text.startsWith("#EXTM3U\n") && !text.startsWith("#EXTM3U\r\n")) return new Sample(Issue.INVALID);
        Sample result = new Sample(null);
        Matcher country = COUNTRY.matcher(text);
        if (country.find()) result.country = country.group(1);
        boolean pending = false, variant = false;
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                if (pending) return new Sample(Issue.INVALID);
                pending = true;
                Matcher height = HEIGHT.matcher(line);
                if (!height.find()) continue; // audio only
                int h = Integer.parseInt(height.group(1));
                Matcher rate = FPS.matcher(line);
                double fps = rate.find() ? Double.parseDouble(rate.group(1)) : 0;
                if (h > result.height || (h == result.height && fps > result.fps)) {
                    result.height = h;
                    result.fps = fps;
                }
            } else if (pending && !line.isEmpty() && !line.startsWith("#")) {
                try {
                    java.net.URI ref = java.net.URI.create(line);
                    if (ref.isAbsolute() && (!"https".equals(ref.getScheme()) || ref.getHost() == null)) {
                        return new Sample(Issue.INVALID);
                    }
                } catch (IllegalArgumentException invalid) {
                    return new Sample(Issue.INVALID);
                }
                variant = true;
                pending = false;
            }
        }
        return variant && !pending ? result : new Sample(Issue.INVALID);
    }

    private static final class Entry {
        final Sample sample;
        final long expires;
        Entry(Sample sample, long expires) { this.sample = sample; this.expires = expires; }
    }

    private final Map<String, Entry> history = new LinkedHashMap<>();
    private final Map<String, FutureTask<Sample>> running = new HashMap<>();
    // Concurrent IVS requests must receive their own bodies. Only the newest may update the ranking.
    private final Map<String, Long> latest = new HashMap<>();
    private long revision;
    private final LongSupplier clock;
    volatile boolean closed;

    ProxyHealth(LongSupplier clock) { this.clock = clock; }

    synchronized void close() {
        closed = true;
        history.clear();
        latest.clear();
        for (FutureTask<Sample> task : running.values()) task.cancel(true);
        running.clear();
    }

    synchronized Sample get(String key) {
        Entry entry = history.get(key);
        if (entry == null) return null;
        if (clock.getAsLong() < entry.expires) return entry.sample;
        history.remove(key);
        return null;
    }

    synchronized void put(String key, Sample sample, int ttl) {
        if (closed || sample.issue == Issue.CANCELLED) return;
        history.remove(key);
        if (history.size() >= 256) history.remove(history.keySet().iterator().next());
        history.put(key, new Entry(sample, clock.getAsLong() + (sample.ok() ? ttl : FAILURE)));
    }

    synchronized long begin(String key) {
        long ticket = ++revision;
        latest.put(key, ticket);
        return ticket;
    }

    synchronized void finish(String key, long ticket, Sample value, int ttl) {
        if (latest.remove(key, ticket) && value != null) put(key, value, ttl);
    }

    /** The owner runs on its calling worker. A cancelled waiter leaves the owner's other users alone. */
    Sample measure(String key, int ttl, boolean force, Callable<Sample> probe) {
        FutureTask<Sample> task;
        boolean owner;
        synchronized (this) {
            if (closed) return new Sample(Issue.CANCELLED);
            task = running.get(key);
            if (force && task == null) history.remove(key);
            Sample hit = get(key);
            if (hit != null && !force) return hit;
            owner = task == null;
            if (owner) {
                long ticket = begin(key);
                task = new FutureTask<>(() -> {
                    Sample result = null;
                    try {
                        result = probe.call();
                        return result;
                    } finally {
                        finish(key, ticket, result, ttl);
                    }
                });
                running.put(key, task);
            }
        }
        try {
            if (owner) task.run();
            return task.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new Sample(Issue.CANCELLED);
        } catch (Exception failed) {
            return new Sample(closed ? Issue.CANCELLED : Issue.NETWORK);
        } finally {
            if (owner) synchronized (this) { running.remove(key); }
        }
    }

    static String key(ProxyBackend backend, String channel) {
        return "m:" + backend + ":" + (channel == null ? "@control" : channel);
    }

    /** Rank every reserve as well as the winner. Recheck status and transfer before using a warm sample. */
    synchronized List<ProxyBackend> order(ProxyBackend selected, ProxyBackend last, String channel) {
        List<ProxyBackend> ready = new ArrayList<>(), unknown = new ArrayList<>(), failed = new ArrayList<>();
        Map<ProxyBackend, Sample> scores = new EnumMap<>(ProxyBackend.class);
        for (ProxyBackend backend : ProxyBackend.values()) {
            if (!backend.isReYohoho() || backend == ProxyBackend.RTE_PROXY16) continue;
            Sample status = get("s:" + backend), transfer = get("t:" + backend);
            // A control channel can be offline while VOD and other channels work.
            Sample sample = channel == null ? null : get(key(backend, channel));
            if (status != null && !status.ok() || transfer != null && !transfer.ok()
                    || sample != null && !sample.ok()) {
                failed.add(backend);
            } else if (sample == null) {
                unknown.add(backend);
            } else {
                ready.add(backend);
                scores.put(backend, sample);
            }
        }
        ready.sort((a, b) -> {
            Sample x = scores.get(a), y = scores.get(b);
            return x.beats(y, 0) ? -1 : y.beats(x, 0) ? 1 : 0;
        });
        // Apply the 100 ms margin only to the current route, never inside the sort comparator.
        if (scores.containsKey(last) && !scores.get(ready.get(0)).beats(scores.get(last), 100)) {
            ready.remove(last);
            ready.add(0, last);
        }
        if (unknown.remove(last)) unknown.add(0, last);
        ready.addAll(unknown);
        ready.addAll(failed);
        ready.add(ProxyBackend.RTE_PROXY16);
        if (selected.isReYohoho() && ready.remove(selected)) ready.add(0, selected);
        return ready;
    }
}
