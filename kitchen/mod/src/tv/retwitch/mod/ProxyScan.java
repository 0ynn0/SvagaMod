package tv.retwitch.mod;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tv.retwitch.mod.ProxyHealth.Issue;
import tv.retwitch.mod.ProxyHealth.Sample;
import tv.retwitch.mod.SettingsHook.ProxyRow;
import tv.retwitch.mod.ads.VaftServer;

/** One picker. An explicit refresh bypasses all three measurement TTLs. */
final class ProxyScan {
    private final AlertDialog dialog;
    private final TextView heading;
    private final Button refresh;
    private final BaseAdapter adapter;
    private final List<ProxyRow> rows;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    private volatile int generation;
    private int done;

    ProxyScan(AlertDialog dialog, TextView heading, BaseAdapter adapter, List<ProxyRow> rows) {
        this.dialog = dialog;
        this.heading = heading;
        this.adapter = adapter;
        this.rows = rows;
        refresh = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        refresh.setOnClickListener(v -> start(true));
        dialog.setOnDismissListener(d -> {
            generation++;
            workers.shutdown();
        });
    }

    private static String login() {
        if (!PlayerHook.theatreOpen() || ChannelTracker.getCurrentVodId() != null) return null;
        String login = LiveRecord.playerLogin();
        return login != null ? login : ChannelTracker.theatreLogin();
    }

    private static QualityProxy.Session session() {
        try {
            Object player = PlayerHook.currentPlayer();
            if (player != null && PlayerHook.theatreOpen()) {
                Object path = player.getClass().getMethod("getPath").invoke(player);
                if (path instanceof String) return VaftServer.session((String) path);
            }
        } catch (Throwable ignored) {
            // The player may already be closing.
        }
        return null;
    }

    void start(boolean force) {
        try {
            int run = ++generation;
            String channel = login();
            QualityProxy.Session session = session();
            ProxyRoutes routes = QualityProxy.routes();
            String notice = session == null ? "" : session.notice();
            String title = channel == null ? Strings.pick("Тест · lofigirl", "Test · lofigirl") : "#" + channel;
            android.text.SpannableStringBuilder caption = new android.text.SpannableStringBuilder(title);
            if (!notice.isEmpty()) {
                caption.append('\n').append(notice, new android.text.style.RelativeSizeSpan(0.78f),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            heading.setText(caption);
            List<ProxyRow> checks = new ArrayList<>();
            ProxyBackend selected = ProxySettings.getSelected();
            ProxyBackend active = session == null ? null : session.active();
            List<ProxyBackend> order = routes.health.order(selected, active, channel);
            ProxyBackend primary = active != null && active.isReYohoho() ? active : order.get(0);
            ProxyBackend spare = order.get(0) == primary ? order.get(1) : order.get(0);
            for (ProxyRow row : rows) {
                row.statusSuffix = "";
                ProxyBackend backend = row.backend;
                if (backend == null || !backend.isActive() || backend == ProxyBackend.AUTO
                        || backend.needsCustomUrl() && ProxySettings.getCustomUrl().trim().isEmpty()) continue;
                if (!force && (!selected.isActive() ||
                        backend != selected && backend != primary && backend != spare && backend != active)) continue;
                checks.add(row);
                row.statusSuffix = Strings.proxyChecking();
            }
            done = 0;
            adapter.notifyDataSetChanged();
            refresh.setEnabled(!force);
            refresh.setText(Strings.pick("Обновить все", "Refresh all"));
            for (ProxyRow row : checks) workers.execute(() -> {
                if (generation != run) return;
                try {
                    Sample sample = routes.check(row.backend, channel, force);
                    main.post(() -> {
                        if (run != generation || !dialog.isShowing()) return;
                        try {
                            if (routes.health.closed || !Objects.equals(channel, login()) || session != session()) {
                                start(false);
                                return;
                            }
                            row.statusSuffix = "\n" + describe(sample, channel != null);
                            done++;
                            if (force) {
                                refresh.setEnabled(done == checks.size());
                                refresh.setText(done == checks.size() ? Strings.pick("Обновить все", "Refresh all")
                                        : Strings.pickf("Проверено %d из %d", "Checked %d of %d", done, checks.size()));
                            }
                            adapter.notifyDataSetChanged();
                        } catch (Throwable t) {
                            failed(t);
                        }
                    });
                } catch (Throwable t) {
                    main.post(() -> { if (run == generation) failed(t); });
                }
            });
        } catch (Throwable t) {
            failed(t);
        }
    }

    private void failed(Throwable t) {
        Log.w("RTQuality", "proxy check failed", t);
        CrashReporter.report("RTQuality", "proxy check failed", t);
        generation++;
        refresh.setEnabled(true);
        Toast.makeText(dialog.getContext(), Strings.pick("Не удалось проверить серверы", "Server check failed"),
                Toast.LENGTH_SHORT).show();
    }

    static String describe(Sample sample, boolean live) {
        if (sample.ok()) {
            String quality = live && sample.height > 0
                    ? sample.height + "p" + (sample.fps >= 50 ? Math.round(sample.fps) : "") + " · " : "";
            return Strings.pickf("✓ %s%s%d мс", "✓ %s%s%d ms",
                    sample.country == null ? "" : sample.country + " · ", quality, sample.ms);
        }
        switch (sample.issue) {
            case DIRECT: return Strings.pick("Канал идёт напрямую", "Direct channel");
            case LOAD: return Strings.pickf("Перегрузка · %s", "Overloaded · %s", sample.load);
            case TLS: return Strings.pick("Ошибка TLS", "TLS error");
            case RELAY: return Strings.pick("Нет подтверждения DDG", "Missing DDG marker");
            case HASH: return Strings.pick("Неверная сумма SHA-256", "SHA-256 mismatch");
            case CHANNEL: return Strings.pickf("Стрим недоступен · HTTP %d", "Stream unavailable · HTTP %d", sample.code);
            case HTTP: return "HTTP " + sample.code;
            case INVALID: return Strings.pick("Некорректный ответ", "Invalid response");
            default:
                String cause = sample.issue == Issue.TIMEOUT ? Strings.pick("Таймаут", "Request timed out")
                        : Strings.pick("Обрыв соединения", "Connection failed");
                return sample.transfer ? Strings.pickf("%s · %d из 51 200 байт", "%s · %d of 51,200 bytes", cause, sample.bytes) : cause;
        }
    }
}
