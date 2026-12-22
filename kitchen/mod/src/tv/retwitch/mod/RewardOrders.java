package tv.retwitch.mod;

import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** In-memory only. All transitions and cancellation are serialized on the UI thread. */
final class RewardOrders {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Executor IO = Executors.newFixedThreadPool(3);
    private static final ArrayList<Order> orders = new ArrayList<>();
    private static final long EARLY = 1800;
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
        int waitingForTimer;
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

    static void add(Order o) {
        if (o.account.isEmpty() || !o.account.equals(TwitchAuth.getUserId()) || o.item.cost <= 0
                || o.item.input && o.text.trim().isEmpty() || o.stream.isEmpty() || !SvagaRewards.enabled()) {
            notifyUser("Не удалось подтвердить параметры награды");
            return;
        }
        ArrayList<Order> same = list(o.account,o.channel,o.item.id);
        if ((!same.isEmpty() && !o.deferred) || same.size() >= 10
                || o.item.remaining >= 0 && same.size() >= o.item.remaining) {
            notifyUser("Проверьте очередь и оставшийся лимит");
            return;
        }
        if (!watching) {
            TwitchAuth.watchAccount(ACCOUNT);
            watching = true;
        }
        orders.add(o);
        if (same.isEmpty()) schedule(o);
        if (o.deferred) notifyUser("В очереди · " + o.item.title);
        SvagaRewards.changed(false);
    }

    static boolean cancel(Order o) {
        if (o.sending || !orders.contains(o)) return false;
        finish(o,"Отменено",false);
        return true;
    }

    static void cancelAll() {
        for (Order o : new ArrayList<>(orders)) if (!o.sending) {
            MAIN.removeCallbacks(o.check);
            MAIN.removeCallbacks(o.send);
            orders.remove(o);
        }
        SvagaRewards.changed(false);
    }

    private static void schedule(Order o) {
        MAIN.postDelayed(o.check,Math.max(0,o.due - now() - EARLY));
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
                long started = android.os.SystemClock.elapsedRealtime();
                RewardCatalog latest = RewardCatalog.fetch(o.channel,token);
                long received = android.os.SystemClock.elapsedRealtime();
                MAIN.post(() -> {
                    if (!valid(o)) return;
                    String problem = o.problem(latest);
                    if (problem != null || !token.equals(TwitchAuth.getAuthToken())) {
                        finish(o,problem != null ? problem : "Вход в Twitch изменился",true);
                        return;
                    }
                    long next = latest.items.get(o.item.id).until;
                    long now = now();
                    if (o.waitingForTimer > 0) {
                        if (next <= Math.max(o.due,now)) {
                            if (++o.waitingForTimer <= 3) MAIN.postDelayed(o.check,1000);
                            else finish(o,"Новый таймер не подтверждён. Повтора не будет",true);
                            return;
                        }
                        o.waitingForTimer = 0;
                    }
                    if (received-started > 8000 || android.os.SystemClock.elapsedRealtime()-received > 4000) {
                        finish(o,"Проверка устарела. Отправка остановлена",true);
                        return;
                    }
                    o.verifiedAt = received;
                    if (next > now && !o.deferred) {
                        finish(o,"Кулдаун уже начался. Заявка не отправлена",false);
                        return;
                    }
                    if (o.deferred) o.due = Math.max(o.due,next);
                    if (o.due > now + EARLY) schedule(o);
                    else MAIN.postDelayed(o.send, Math.max(0,o.due-now));
                });
            } catch (Exception e) {
                MAIN.post(() -> finish(o,"Не удалось проверить награду. Отправка остановлена",true));
            }
        });
    }

    private static void submit(Order o) {
        if (!valid(o)) return;
        // A sleeping phone can wake up long after the stream or balance changed.
        if (android.os.SystemClock.elapsedRealtime() - o.verifiedAt > 4000) {
            verify(o);
            return;
        }
        o.sending = true;
        String token = TwitchAuth.getAuthToken();
        IO.execute(() -> {
            try {
                if (token.isEmpty() || !o.account.equals(TwitchAuth.getUserId()) || !token.equals(TwitchAuth.getAuthToken())
                        || android.os.SystemClock.elapsedRealtime() - o.verifiedAt > 4000 || !SvagaRewards.enabled()) {
                    MAIN.post(() -> finish(o,"Условия отправки изменились",true));
                    return;
                }
                String code = RewardCatalog.redeem(o.item,o.channel,o.text,token);
                MAIN.post(() -> answer(o,code));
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
            // Do not guess a cooldown length or retry the old deadline.
            MAIN.postDelayed(o.check,800);
            o.waitingForTimer = 1;
            SvagaRewards.changed(true);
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
            next.due = Math.max(next.due,now()+EARLY+1000);
            schedule(next);
        }
        if (o.account.equals(TwitchAuth.getUserId())) {
            notifyUser(o.item.title + " · " + reason + (stopGroup && group.size()>1 ? ". Очередь награды остановлена" : ""));
        }
        SvagaRewards.changed(true);
    }

    private static void notifyUser(String message) {
        Toast.makeText(AppContext.get(),message,Toast.LENGTH_LONG).show();
    }
}
