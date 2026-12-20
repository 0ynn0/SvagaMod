package tv.retwitch.mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import tv.retwitch.mod.ProxyHealth.Issue;
import tv.retwitch.mod.ProxyHealth.Sample;
import tv.retwitch.mod.ProxyRequests.Reply;

/** One instance per default network/account. All methods doing I/O run on workers. */
final class ProxyRoutes {
    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(7, task -> {
        Thread thread = new Thread(task, "RTQuality");
        thread.setDaemon(true);
        return thread;
    });
    private final ProxyRequests requests;
    final ProxyHealth health = new ProxyHealth(ProxyRoutes::now);
    private volatile Set<String> direct = Collections.emptySet();
    private volatile ProxyBackend last;
    private final AtomicLong selection = new AtomicLong();

    ProxyRoutes(ProxyRequests requests) { this.requests = requests; }

    private static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }

    void close() {
        health.close();
        requests.cancel();
    }

    private boolean direct(String login, List<ProxyBackend> order) {
        if (login == null) return false;
        health.measure("direct", ProxyHealth.MASTER, false, () -> {
            for (int i = 0; i < 2 && !health.closed; i++) {
                Set<String> channels = requests.direct(order.get(i));
                if (channels != null) {
                    direct = channels;
                    return new Sample(null);
                }
            }
            return new Sample(Issue.NETWORK); // keep the previous list during a short outage
        });
        return direct.contains(login);
    }

    private Sample status(ProxyBackend backend, boolean force, int timeout) {
        return health.measure("s:" + backend, ProxyHealth.STATUS, force, () -> requests.status(backend, timeout));
    }

    private Sample transfer(ProxyBackend backend, boolean force) {
        return health.measure("t:" + backend, ProxyHealth.TRANSFER, force, () -> requests.transfer(backend));
    }

    private Sample probe(ProxyBackend backend, String channel, boolean force) {
        return health.measure(ProxyHealth.key(backend, channel), ProxyHealth.MASTER, force,
                () -> requests.probe(backend, channel));
    }

    Sample check(ProxyBackend backend, String channel, boolean force) {
        if (direct(channel, health.order(ProxyBackend.AUTO, last, channel))) return new Sample(Issue.DIRECT);
        if (backend.isReYohoho()) {
            Sample result = status(backend, force, 3000);
            if (!result.ok()) return result;
            result = transfer(backend, force);
            if (!result.ok()) return result;
        }
        Sample result = probe(backend, channel, force);
        if (channel != null && !ProxyRequests.CONTROL.equals(channel) && result.code >= 400 && result.code < 500
                && probe(backend, null, force).ok()) {
            Sample unavailable = new Sample(Issue.CHANNEL);
            unavailable.code = result.code;
            return unavailable;
        }
        return result;
    }

    /** Fetch the actual signed master each time, never substitute a cached probe or another player's body. */
    Reply load(ProxyBackend selected, String source, String slug, boolean vod, boolean pip, ProxyBackend current)
            throws Exception {
        if (health.closed || !selected.isActive() || vod && !selected.supportsVod()) return null;
        long ticket = selection.incrementAndGet();
        long deadline = now() + 6200;
        String channel = vod ? null : pip ? slug + "/pip" : slug;
        List<ProxyBackend> order = health.order(selected, current != null ? current : last, channel);
        if (!vod && direct(slug, order)) return new Reply(ProxyBackend.DISABLED, new Sample(Issue.DIRECT), null);

        if (health.closed) return null;
        if (selected.isPublicAdProxy() || selected.needsCustomUrl()) {
            Reply manual = requests.master(selected, source, slug, vod, true, 4000);
            if (manual.sample.ok() || vod || selected.needsCustomUrl() || selected.httpProxy() != null) return manual;
        }
        boolean auto = selected == ProxyBackend.AUTO;
        int measured = 0;
        if (auto && channel != null) for (ProxyBackend backend : order) {
            Sample sample = health.get(ProxyHealth.key(backend, channel));
            if (sample != null && sample.ok()) measured++;
        }
        AtomicBoolean finished = new AtomicBoolean();
        Reply result;
        try {
            result = own(order, source, slug, vod, channel, selected.isReYohoho(),
                    auto && channel != null && measured < 2, deadline, finished);
        } finally {
            // Let shared status/transfer checks finish, but don't start another signed request afterwards.
            finished.set(true);
        }
        if (result != null && result.sample.ok()) {
            if (auto && !pip && ticket == selection.get() && !health.closed
                    && result.backend != ProxyBackend.RTE_PROXY16) last = result.backend;
            return result;
        }
        if (!vod && !health.closed) {
            Reply spare = external(selected, source, slug);
            if (spare != null) return spare;
        }
        return result;
    }

    /** Only anonymous playlist providers, never opt into an HTTP proxy or an arbitrary custom URL. */
    private Reply external(ProxyBackend selected, String source, String slug) throws Exception {
        CompletionService<Reply> external = new ExecutorCompletionService<>(WORKERS);
        int pending = 0;
        long end = now() + 1800;
        for (ProxyBackend backend : ProxyBackend.values()) {
            if (health.closed) return null;
            if (!backend.isPublicAdProxy() || backend == selected || backend.httpProxy() != null) continue;
            external.submit(() -> requests.master(backend, source, slug, false, false, 1500));
            pending++;
            Future<Reply> ready = external.poll(100, TimeUnit.MILLISECONDS);
            if (ready != null) {
                pending--;
                Reply reply = ready.get();
                if (reply.sample.ok()) return reply;
            }
        }
        while (pending-- > 0 && !health.closed) {
            Future<Reply> ready = external.poll(Math.max(0, end - now()), TimeUnit.MILLISECONDS);
            if (ready == null) break;
            Reply reply = ready.get();
            if (reply.sample.ok()) return reply;
        }
        return null;
    }

    private Reply verified(ProxyBackend backend, String source, String slug, boolean vod, String channel,
                           long deadline, AtomicBoolean finished) {
        if (finished.get() || now() >= deadline) return new Reply(backend, new Sample(Issue.CANCELLED), null);
        Sample verified = transfer(backend, false);
        if (!verified.ok()) return new Reply(backend, verified, null);
        long left = deadline - now();
        if (finished.get() || health.closed || left <= 0) return new Reply(backend, new Sample(Issue.CANCELLED), null);
        String key = ProxyHealth.key(backend, channel);
        long ticket = channel == null ? 0 : health.begin(key);
        Reply reply = null;
        try {
            reply = requests.master(backend, source, slug, vod, true, (int) Math.min(3500, left));
            return reply;
        } finally {
            if (channel != null) health.finish(key, ticket, reply != null ? reply.sample : null, ProxyHealth.MASTER);
        }
    }

    /**
     * Stagger only cheap status requests. Download at most two files/masters concurrently, one on
     * warm or manual starts. A slow primary must not keep the player waiting for every server.
     */
    private Reply own(List<ProxyBackend> order, String source, String slug, boolean vod, String channel,
                      boolean manual, boolean compare, long deadline, AtomicBoolean finished) throws Exception {
        CompletionService<Reply> queue = new ExecutorCompletionService<>(WORKERS);
        List<Future<Reply>> statuses = new ArrayList<>();
        List<ProxyBackend> ready = new ArrayList<>();
        ProxyBackend preferred = order.get(0);
        long start = now(), next = start, decide = deadline;
        int index = 0, loading = 0, attempts = 0;
        boolean primaryPending = true, primaryStarted = false;
        Reply winner = null, failure = null;
        while (!health.closed && now() < decide) {
            // Reserve a slot for a slow preferred status. Manual waits for its own master to fail.
            boolean hold = primaryPending && (manual || now() < start + 350);
            boolean slowAuto = primaryPending && !hold;
            int limit = compare || slowAuto || failure != null ? 2 : 1;
            if (winner != null && !compare) break;
            if (winner != null && attempts >= 2) {
                if (loading == 0 && !hold) break;
                limit = 0;
            }
            while (!ready.isEmpty() && loading < limit && attempts < 5) {
                ProxyBackend backend = ready.get(0);
                if (backend != preferred && hold && (manual || !compare || !primaryStarted && attempts > 0)) break;
                if (backend == ProxyBackend.RTE_PROXY16 && backend != preferred
                        && (loading != 0 || !statuses.isEmpty() || winner != null)) break;
                ready.remove(0);
                if (backend == preferred) primaryStarted = true;
                loading++;
                attempts++;
                queue.submit(() -> verified(backend, source, slug, vod, channel, deadline, finished));
                if (winner != null) break;
            }
            boolean more = index < order.size() && attempts < 5 && loading + ready.size() < limit
                    && (winner == null || compare && attempts < 2);
            if (more && statuses.size() < 5 && now() >= next) {
                ProxyBackend backend = order.get(index++);
                int timeout = backend == preferred ? 3000 : 1500;
                statuses.add(queue.submit(() -> new Reply(backend, finished.get() || now() >= deadline
                        ? new Sample(Issue.CANCELLED) : status(backend, false, timeout), null)));
                next = now() + 100;
                continue;
            }
            if (!more && loading == 0 && statuses.isEmpty()) break;
            long until = more && statuses.size() < 5 ? Math.min(next, decide) : decide;
            if (hold && !manual) until = Math.min(until, start + 350);
            Future<Reply> done = queue.poll(Math.max(1, until - now()), TimeUnit.MILLISECONDS);
            if (done == null) continue;
            Reply reply = done.get();
            boolean status = statuses.remove(done);
            if (!status) loading--;
            if (reply.backend == preferred && (!status || !reply.sample.ok())) primaryPending = false;
            if (!reply.sample.ok()) {
                if (failure == null || reply.backend == preferred) failure = reply;
                continue;
            }
            if (status) {
                ready.add(reply.backend);
                ready.sort(java.util.Comparator.comparingInt(order::indexOf));
                continue;
            }
            if (winner == null || (reply.backend == preferred
                    ? !winner.sample.beats(reply.sample, 100) : reply.sample.beats(winner.sample, 100))) winner = reply;
            // Leave a short window for the other channel measurement. Late probes may only warm their own key.
            decide = Math.min(deadline, Math.max(start + 350, now() + 180));
        }
        return winner != null ? winner : failure;
    }
}
