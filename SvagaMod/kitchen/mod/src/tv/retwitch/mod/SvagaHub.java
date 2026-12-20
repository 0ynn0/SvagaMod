package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import tv.retwitch.mod.emotes.SvagaChat;

import static tv.retwitch.mod.SvagaApi.*;

final class SvagaHub {
    final Context c;
    final LinearLayout list;
    final AlertDialog dialog;
    private SvagaSession session;
    private boolean subpage;

    static void open(Context c) { new SvagaHub(c).home(); }

    private SvagaHub(Context context) {
        c = context;
        ScrollView scroll = new ScrollView(c);
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(18), dp(10), dp(18), dp(8));
        scroll.addView(list);
        dialog = new AlertDialog.Builder(c).setTitle("Свага+ · Центр зрителя")
                .setView(scroll).setNegativeButton("Закрыть", null).show();
        dialog.setOnKeyListener((d, key, e) -> {
            if (key != android.view.KeyEvent.KEYCODE_BACK || !subpage) return false;
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) home();
            return true;
        });
    }

    int dp(int px) { return Math.round(px * c.getResources().getDisplayMetrics().density); }

    static <T> void task(View owner, Callable<T> work, Consumer<T> success, Consumer<Exception> fail) {
        Handler main = new Handler(Looper.getMainLooper());
        IO.execute(() -> {
            try {
                T result = work.call();
                main.post(() -> { if (owner.isAttachedToWindow()) success.accept(result); });
            } catch (Exception e) {
                main.post(() -> { if (owner.isAttachedToWindow()) fail.accept(e); });
            }
        });
    }

    static void error(Context c, Exception e) {
        String text = e instanceof SvagaApi.Error ? e.getMessage() : "Свага+ · Не удалось выполнить запрос";
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }

    TextView label(String name) {
        TextView text = new TextView(c);
        text.setText(name);
        text.setTextSize(15);
        text.setPadding(dp(6), dp(6), dp(6), dp(4));
        list.addView(text);
        return text;
    }

    Button action(String name, Runnable callback) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(name);
        b.setOnClickListener(v -> callback.run());
        list.addView(b);
        return b;
    }

    private void reset(String title) {
        list.removeAllViews();
        subpage = true;
        dialog.setTitle(title);
        ((ScrollView) list.getParent()).scrollTo(0, 0);
        action("‹  Центр зрителя", this::home);
    }

    <T> void fetch(Callable<T> work, Consumer<T> success) {
        TextView loading = label("Загрузка…");
        task(loading, work, value -> {
            list.removeView(loading);
            success.accept(value);
        }, e -> {
            loading.setText(e instanceof SvagaApi.Error ? e.getMessage() : "Нет ответа от Сваги+");
            if (e instanceof SvagaApi.Error && ((SvagaApi.Error) e).status == 401) {
                action("Войти", () -> SvagaSession.connect(c, this::home));
            } else {
                Button retry = action("Повторить", () -> {});
                retry.setOnClickListener(v -> {
                    list.removeView(loading);
                    list.removeView(retry);
                    fetch(work, success);
                });
            }
        });
    }

    private void home() {
        list.removeAllViews();
        subpage = false;
        dialog.setTitle("Свага+ · Центр зрителя");
        fetch(SvagaSession::read, account -> {
            session = account;
            if (account == null) {
                label("Канал Olesha\nОформление чата доступно без входа. Для голосования и изменения своего ника подключите Свагу+.");
                action("Войти через Twitch", () -> SvagaSession.connect(c, this::home));
                return;
            }
            TextView title = label(account.login + "  ·  Olesha");
            title.setTextSize(20);
            SvagaRating rating = new SvagaRating(c, "", account.login);
            list.addView(rating);
            rating.load();
            action("Оформление ника", this::style);
            action("Коллекционные значки", this::collection);
            action("Подписки", this::subscriptions);
            action("Выйти из Сваги+", () -> { account.signOut(); home(); });
        });
    }

    private void subscriptions() {
        reset("Подписки");
        SvagaSession account = session;
        fetch(() -> account.get("/api/viewer/subscriptions").getJSONArray("subscriptions"), subs -> {
            if (subs.length() == 0) label("Пока нет подписок");
            for (int i = 0; i < subs.length(); i++) {
                JSONObject o = subs.optJSONObject(i);
                if (o == null) continue;
                label(str(o, "channel_name") + " · " + (o.optBoolean("is_banned") ? "заблокирована"
                        : o.optBoolean("is_active") ? "активна" : "истекла")
                        + "\nМесяцев подряд  " + o.optInt("subscription_streak")
                        + "   ·   Всего  " + o.optInt("total_subscription_months"));
            }
        });
    }

    private void collection() {
        reset("Коллекционные значки");
        SvagaSession account = session;
        fetch(() -> account.get("/api/viewer/collectible-badges"), data -> {
            String selected = str(data, "selected_badge_id");
            JSONArray badges = data.optJSONArray("badges");
            if (badges == null || badges.length() == 0) label("В коллекции пока нет значков");
            if (!selected.isEmpty()) action("Снять значок", () -> select(null));
            for (int i = 0; badges != null && i < badges.length(); i++) {
                JSONObject badge = badges.optJSONObject(i);
                String id = str(badge, "id");
                if (id.isEmpty()) continue;
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                ImageView icon = new ImageView(c);
                row.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));
                list.addView(row);
                icon.post(() -> icon(icon, str(badge, "image_url"), 0));
                Button pick = new Button(c);
                pick.setAllCaps(false);
                pick.setText((selected.equals(id) ? "✓  " : "") + str(badge, "name"));
                pick.setEnabled(!selected.equals(id));
                pick.setOnClickListener(v -> select(id));
                row.addView(pick, new LinearLayout.LayoutParams(0, -2, 1));
                if (!str(badge, "description").isEmpty()) label(str(badge, "description"));
            }
        });
    }

    private static void icon(ImageView icon, String url, int attempt) {
        if (!icon.isAttachedToWindow()) return;
        Drawable image = SvagaChat.badge(url);
        if (image != null) icon.setImageDrawable(image);
        else if (attempt < 20) icon.postDelayed(() -> icon(icon, url, attempt + 1), 400);
    }

    private void select(String id) {
        save("Выбор значка", () -> session.call("PUT", "/api/viewer/collectible-badge-selection",
                new JSONObject().put("badge_id", id == null ? JSONObject.NULL : id)), this::collection);
    }

    void save(String title, Callable<JSONObject> work, Runnable done) {
        AlertDialog progress = new AlertDialog.Builder(c).setMessage(title + "…").setCancelable(false).show();
        task(progress.getWindow().getDecorView(), () -> {
            JSONObject result = work.call();
            SvagaChat.update(true);
            return result;
        }, result -> {
            progress.dismiss();
            if (dialog.isShowing()) done.run();
            Toast.makeText(c, "Сохранено", Toast.LENGTH_SHORT).show();
        }, e -> {
            progress.dismiss();
            error(c, e);
            if (e instanceof SvagaApi.Error && ((SvagaApi.Error) e).status == 401) home();
        });
    }

    private void style() {
        reset("Оформление ника");
        SvagaSession account = session;
        fetch(() -> {
            JSONArray channels = account.get("/api/viewer/channels").getJSONArray("channels");
            for (int i = 0; i < channels.length(); i++) {
                JSONObject channel = channels.optJSONObject(i);
                if ("olesha".equalsIgnoreCase(str(channel, "channel_name"))) {
                    return new SvagaEditor(this, account, channel,
                            get("/api/viewer/presets", null).getJSONArray("presets"),
                            get("/api/viewer/font-presets", null).getJSONArray("font_presets"));
                }
            }
            return null;
        }, editor -> {
            if (editor == null) label("Оформление ника для Olesha недоступно этому аккаунту.");
            else editor.show(this::home);
        });
    }
}
