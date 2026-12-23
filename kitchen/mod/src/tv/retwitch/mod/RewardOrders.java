package tv.retwitch.mod;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** In-memory only. All transitions and cancellation are serialized on the UI thread. */
final class RewardOrders {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Executor IO = Executors.newFixedThreadPool(3);
    private static final ArrayList<Order> orders = new ArrayList<>();
    private static final long PREFLIGHT_MS = 1800;
    static final long LEAD_MS = 1000, INTERVAL_MS = 200;
    static long now() { return System.currentTimeMillis(); }
    private static boolean watching;
    private static final android.content.SharedPreferences.OnSharedPreferenceChangeListener ACCOUNT =
            (prefs,key) -> {
                if (key == null || "authToken_v2".equals(key) || "userIdInt".equals(key)) cancelAll();
            };

    static final class Order {
        final String account, channel, stream, text;
        final RewardCatalog.Item item;
        final boolean deferred;
        long due;
        boolean sending;
        boolean stopRetries;
        long retryAt, probeAt;
        long verifiedAt;
        final Runnable check = () -> verify(this);
        final Runnable send = () -> submit(this);

        Order(RewardCatalog catalog, RewardCatalog.Item item, String text, boolean deferred) {
            account = catalog.account;
            channel = catalog.channel;
            stream = catalog.stream;
            this.item = item;
            this.text = text;
            this.deferred = deferred;
            due = deferred ? item.until : 0;
        }

        String problem(RewardCatalog latest) {
            if (stream.isEmpty() || !stream.equals(latest.stream)) return "Трансляция закончилась или сменилась";
            if (account.isEmpty() || !account.equals(latest.account) || !channel.equals(latest.channel))
                return "Аккаунт или канал изменился";
            RewardCatalog.Item current = latest.items.get(item.id);
            if (!item.matches(current)) return "Условия награды изменились";
            if (current.sold || !current.enabled) return "Лимит исчерпан или награда отключена";
            if (current.limit > 0 && current.remaining < 0) return "Не удалось проверить лимит";
            if (latest.balance < 0) return "Не удалось проверить баланс";
            if (latest.balance < item.cost) return "Недостаточно баллов";
            if (current.until == 0 && !current.stock) return "Награда недоступна";
            return null;
        }
    }

    static ArrayList<Order> list(String user, String channel, String id) {
        ArrayList<Order> result = new ArrayList<>();
        for (Order o : orders) {
            if (o.account.equals(user) && (channel == null || o.channel.equals(channel))
                    && (id == null || o.item.id.equals(id))) result.add(o);
        }
        return result;
    }

    static boolean add(Order o) {
        if (o.account.isEmpty() || !o.account.equals(TwitchAuth.getUserId()) || o.item.cost <= 0
                || o.item.input && o.text.trim().isEmpty() || o.stream.isEmpty() || !SvagaRewards.enabled()) {
            notifyUser("Не удалось подтвердить параметры награды");
            return false;
        }
        ArrayList<Order> same = list(o.account,o.channel,o.item.id);
        if ((!same.isEmpty() && !o.deferred) || same.size() >= 10
                || o.item.remaining >= 0 && same.size() >= o.item.remaining) {
            notifyUser("Проверьте очередь и оставшийся лимит");
            return false;
        }
        if (!watching) {
            TwitchAuth.watchAccount(ACCOUNT);
            watching = true;
        }
        orders.add(o);
        if (same.isEmpty()) schedule(o);
        SvagaRewards.changed(false);
        return true;
    }

    static boolean cancel(Order o) {
        if (!orders.contains(o)) return false;
        // An in-flight redemption cannot be recalled. Revoke permission for all further attempts.
        if (o.sending) {
            o.stopRetries = true;
            SvagaRewards.changed(false);
            return true;
        }
        finish(o,null,false);
        return true;
    }

    static void cancelAll() {
        for (Order o : new ArrayList<>(orders)) {
            if (o.sending) { o.stopRetries = true; continue; }
            MAIN.removeCallbacks(o.check);
            MAIN.removeCallbacks(o.send);
            orders.remove(o);
        }
        SvagaRewards.changed(false);
    }

    private static void schedule(Order o) {
        MAIN.postDelayed(o.check,Math.max(0,o.due - now() - PREFLIGHT_MS));
    }

    private static boolean valid(Order o) {
        if (!orders.contains(o)) return false;
        if (!SvagaRewards.enabled() || !o.account.equals(TwitchAuth.getUserId())) {
            finish(o,"Аккаунт сменился или очередь выключена",true);
            return false;
        }
        return true;
    }

    private static void verify(Order o) {
        if (!valid(o)) return;
        String token = TwitchAuth.getAuthToken();
        IO.execute(() -> {
            try {
                long started = SystemClock.elapsedRealtime();
                RewardCatalog latest = RewardCatalog.fetch(o.channel,token);
                long received = SystemClock.elapsedRealtime();
                MAIN.post(() -> {
                    if (!valid(o)) return;
                    String problem = o.problem(latest);
                    if (problem != null || !token.equals(TwitchAuth.getAuthToken())) {
                        finish(o,problem != null ? problem : "Вход в Twitch изменился",true);
                        return;
                    }
                    long next = latest.items.get(o.item.id).until;
                    long now = now();
                    if (received-started > 8000 || SystemClock.elapsedRealtime()-received > 4000) {
                        finish(o,"Проверка устарела. Отправка остановлена",true);
                        return;
                    }
                    o.verifiedAt = received;
                    if (next > now && !o.deferred) {
                        finish(o,"Кулдаун уже начался. Заявка не отправлена",false);
                        return;
                    }
                    if (o.deferred && next > o.due && next > now) {
                        o.due = next;
                        o.probeAt = 0;
                        SvagaRewards.changed(true);
                    } else if (o.retryAt != 0 && now >= o.due) {
                        // Poll the catalogue at most once a second during a long tail of refusals.
                        o.probeAt = received + 1000;
                    }
                    if (o.due > now + PREFLIGHT_MS) schedule(o);
                    else planAttempt(o);
                });
            } catch (Exception e) {
                MAIN.post(() -> finish(o,"Не удалось проверить награду. Отправка остановлена",true));
            }
        });
    }

    private static void planAttempt(Order o) {
        long delay = Math.max(o.due - LEAD_MS - now(), o.retryAt - SystemClock.elapsedRealtime());
        MAIN.postDelayed(o.send, Math.max(0,delay));
    }

    private static void submit(Order o) {
        if (o.sending || !valid(o)) return;
        // The visible sheet can learn about a new cooldown from Twitch before our next poll.
        RewardCatalog snapshot = SvagaRewards.current();
        if (o.deferred && snapshot != null && snapshot.channel.equals(o.channel) && snapshot.stream.equals(o.stream)) {
            RewardCatalog.Item item = snapshot.items.get(o.item.id);
            long end = item == null ? 0 : SvagaRewards.until(item);
            if (end > o.due && end > now()) {
                o.due = end;
                o.probeAt = 0;
                SvagaRewards.changed(false);
            }
        }
        if (o.deferred && now() < o.due - LEAD_MS) {
            schedule(o);
            return;
        }
        // A sleeping phone can wake up long after the stream or balance changed.
        if (SystemClock.elapsedRealtime() - o.verifiedAt > 4000) {
            verify(o);
            return;
        }
        o.sending = true;
        String token = TwitchAuth.getAuthToken();
        IO.execute(() -> {
            try {
                if (token.isEmpty() || !o.account.equals(TwitchAuth.getUserId()) || !token.equals(TwitchAuth.getAuthToken())
                        || SystemClock.elapsedRealtime() - o.verifiedAt > 4000 || !SvagaRewards.enabled()) {
                    MAIN.post(() -> finish(o,"Условия отправки изменились",true));
                    return;
                }
                long started = SystemClock.elapsedRealtime();
                String code = RewardCatalog.redeem(o.item,o.channel,o.text,token);
                MAIN.post(() -> {
                    o.retryAt = started + INTERVAL_MS;
                    answer(o,code);
                });
            } catch (Exception e) {
                MAIN.post(() -> answer(o,"UNKNOWN"));
            }
        });
    }

    static void answer(Order o, String code) {
        if ("OK".equals(code)) {
            finish(o,"Отправлено",false);
        } else if ("GLOBAL_COOLDOWN".equals(code) && o.deferred && valid(o)) {
            o.sending = false;
            // Only a definitive rejection can authorize another spend. Never overlap mutations.
            if (o.stopRetries) finish(o,null,false);
            else if (now() >= o.due && SystemClock.elapsedRealtime() >= o.probeAt) verify(o);
            else planAttempt(o);
        } else {
            String reason;
            switch (code) {
                case "NOT_ENOUGH_POINTS": reason = "Недостаточно баллов"; break;
                case "MAX_PER_STREAM": case "MAX_PER_USER_PER_STREAM": reason = "Лимит исчерпан"; break;
                case "GLOBAL_COOLDOWN": reason = "Начался кулдаун"; break;
                case "DISABLED": case "FORBIDDEN": reason = "Награда недоступна"; break;
                default: reason = "Результат не подтверждён. Проверьте баланс, повтора не будет";
            }
            finish(o,reason,true);
        }
    }

    private static void finish(Order o, String reason, boolean stopGroup) {
        if (!orders.contains(o)) return;
        ArrayList<Order> group = list(o.account,o.channel,o.item.id);
        boolean head = group.get(0) == o;
        for (Order other : group) if (stopGroup || o == other) {
            MAIN.removeCallbacks(other.check);
            MAIN.removeCallbacks(other.send);
            orders.remove(other);
        }
        if (!stopGroup && head && group.size() > 1) {
            Order next = group.get(1);
            next.due = Math.max(next.due,o.due);
            next.retryAt = o.retryAt;
            schedule(next);
        }
        if (reason!=null && o.account.equals(TwitchAuth.getUserId())) {
            notifyUser(o.item.title + " · " + reason + (stopGroup && group.size()>1 ? ". Очередь награды остановлена" : ""));
        }
        SvagaRewards.changed(true);
    }

    private static void notifyUser(String message) {
        Toast.makeText(AppContext.get(),message,Toast.LENGTH_LONG).show();
    }
}
