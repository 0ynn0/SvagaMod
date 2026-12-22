package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import tv.retwitch.mod.emotes.SvagaChat;

import static tv.retwitch.mod.SvagaApi.*;

final class SvagaHub extends SvagaUi {
    private final SvagaSession session;
    private SvagaEditor editor;

    static void open(Context c) {
        SettingsScreen.show(c, "Свага+ · Центр зрителя", screen -> {
            SvagaHub page = new SvagaHub(screen, null);
            page.fetch(SvagaSession::read, account -> new SvagaHub(screen, account).home());
        }, false, null);
    }

    private SvagaHub(SettingsScreen screen, SvagaSession account) {
        super(screen);
        session = account;
    }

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

    private <T> void fetch(Callable<T> work, Consumer<T> success) {
        s.keepDraft();
        TextView loading = s.text("Загрузка…", 15, s.fgDim);
        loading.setPadding(dp(16),dp(16),dp(16),dp(16));
        s.block(loading, 0);
        // Detaching this exact view cancels stale callbacks on back or retry.
        // The root page is built before Dialog.show(). Start only once attached.
        loading.post(() -> task(loading, work, value -> {
            ((ViewGroup) loading.getParent()).removeView(loading);
            success.accept(value);
        }, e -> {
            loading.setText(e instanceof SvagaApi.Error ? e.getMessage() : "Нет ответа от Сваги+");
            if (session != null && SvagaSession.read() == null) {
                primary("Войти через Twitch", () -> SvagaSession.connect(c, s::back));
            } else {
                primary("Повторить", () -> s.render(false));
            }
        }));
    }

    private void home() {
        if (session == null) {
            s.action("Канал Olesha", "Войдите, чтобы изменить ник, выбрать значок и голосовать за зрителей.", null);
            primary("Войти через Twitch", () -> SvagaSession.connect(c, () -> s.render(false)));
        } else {
            profile();
            s.section("Мой профиль");
            s.tile("ic_pencil", 0xFF9147FF).nav("Оформление ника", "Цвет, шрифт и эффекты",
                    page -> { if (!page.searching()) style(); });
            s.tile("ic_trophy", 0xFFE2A400).nav("Коллекционные значки", "Выбор значка для чата",
                    page -> { if (!page.searching()) collection(); });
            s.tile("ic_heart", 0xFFD6336C).nav("Подписки", "Статус и срок подписки",
                    page -> { if (!page.searching()) subscriptions(); });
        }
        s.section("Отображение в чате");
        s.toggle("Стили ников", "Цвета, градиенты и эффекты", ChatSettings.svagaNames(),
                false, on -> ChatSettings.setSvaga(c, true, on));
        s.toggle("Значки Сваги+", "Показывать рядом с никами", ChatSettings.svagaBadges(),
                false, on -> ChatSettings.setSvaga(c, false, on));
        if (session != null) {
            gap();
            s.danger("Выйти из Сваги+", null, () -> new AlertDialog.Builder(c)
                    .setMessage("Выйти из Сваги+ на этом устройстве?")
                    .setPositiveButton("Выйти", (d,w) -> { session.signOut(); s.render(false); })
                    .setNegativeButton("Отмена", null).show());
        }
    }

    private void profile() {
        LinearLayout row = row();
        row.setPadding(dp(16),dp(16),dp(16),dp(16));
        String login = session.login;
        TextView avatar = s.text(login.isEmpty() ? "?" : login.substring(0,1).toUpperCase(Locale.ROOT), 21, 0xFFE5D8FF);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(SettingsScreen.rounded(0xFF50338B,dp(23)));
        row.addView(avatar, dp(46),dp(46));
        LinearLayout name = box(true);
        name.setPadding(dp(14),0,0,0);
        TextView nick = s.text(login, 21, s.accentText);
        nick.setTypeface(Typeface.DEFAULT_BOLD);
        name.addView(nick);
        name.addView(s.text("Канал Olesha", 13, s.fgDim));
        fill(row, name);
        s.addToCard(row);
        task(nick, this::channel, item -> {
            if (item == null) return;
            JSONObject style = item.optJSONObject("current_color");
            if (style == null) return;
            JSONObject embedded = style.optJSONObject("font_preset");
            SvagaChat.preview(nick, login, style, embedded);
            String fontId = str(style, "font_preset_id");
            if (fontId.isEmpty() || !str(embedded, "font_family").isEmpty()) return;
            task(nick, () -> get("/api/viewer/font-presets", null).getJSONArray("font_presets"), fonts -> {
                for (int i=0; i<fonts.length(); i++) {
                    JSONObject face = fonts.optJSONObject(i);
                    if (fontId.equals(str(face,"id"))) {
                        SvagaChat.preview(nick, login, style, face);
                        break;
                    }
                }
            }, ignored -> {});

        }, ignored -> {});
        LinearLayout stats = box(false);
        stats.setMinimumHeight(dp(54));
        s.addToCard(stats);
        scores(stats);
    }

    private void score(LinearLayout stats, String icon, String label, int value, boolean social) {
        LinearLayout cell = box(false);
        cell.setGravity(Gravity.CENTER);
        cell.addView(s.glyph(icon, s.accentText, 17), dp(17), dp(17));
        TextView text = s.text(label, 13, s.fgDim);
        text.setPadding(dp(4), 0, dp(6), 0);
        cell.addView(text);
        TextView number = s.text(scoreText(value, social),16,s.fg);
        number.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        cell.addView(number);
        stats.addView(cell, new LinearLayout.LayoutParams(0,-2, social ? 1.25f : 1f));
    }

    private void scores(LinearLayout stats) {
        stats.removeAllViews();
        stats.setGravity(Gravity.CENTER);
        stats.setOnClickListener(null);
        stats.addView(s.text("Загрузка рейтинга…", 13, s.fgDim));
        task(stats, () -> session.get(SOCIAL + "/viewers/" + session.login.toLowerCase(Locale.ROOT) + "/rating"), data -> {
            stats.removeAllViews();
            if (!data.optBoolean("enabled",true) || !data.has("swag_score") && !data.has("score")) {
                stats.addView(s.text("Рейтинг недоступен", 14, s.fgDim));
                return;
            }
            score(stats,"ic_lightning_bolt","Свага",data.optInt("swag_score",data.optInt("score")),false);
            View line = new View(c);
            line.setBackgroundColor(s.line);
            stats.addView(line,1,dp(22));
            score(stats,"ic_trophy","Соцрейтинг",data.optInt("social_score"),true);
        }, e -> {
            stats.removeAllViews();
            if (SvagaSession.read() == null) { s.render(false); return; }
            stats.addView(value("Обновить рейтинг"));
            link(stats, () -> scores(stats));
        });
    }

    private void subscriptions() {
        s.keepDraft();
        fetch(() -> session.get("/api/viewer/subscriptions").getJSONArray("subscriptions"), subs -> {
            if (subs.length() == 0) s.hint("Пока нет подписок");
            for (int i = 0; i < subs.length(); i++) {
                JSONObject o = subs.optJSONObject(i);
                if (o == null) continue;
                s.action(str(o, "channel_name") + " · " + (o.optBoolean("is_banned") ? "заблокирована"
                        : o.optBoolean("is_active") ? "активна" : "истекла"),
                        "Месяцев подряд  " + o.optInt("subscription_streak")
                        + "   ·   Всего  " + o.optInt("total_subscription_months"), null);
            }
        });
    }

    private void collection() {
        s.keepDraft();
        fetch(() -> session.get("/api/viewer/collectible-badges"), data -> {
            String selected = str(data, "selected_badge_id");
            JSONArray badges = data.optJSONArray("badges");
            if (badges == null || badges.length() == 0) s.hint("В коллекции пока нет значков");
            for (int i = 0; badges != null && i < badges.length(); i++) {
                JSONObject badge = badges.optJSONObject(i);
                String id = str(badge, "id");
                if (id.isEmpty()) continue;
                LinearLayout row = row();
                ImageView image = new ImageView(c);
                row.addView(image, dp(36),dp(36));
                LinearLayout labels = box(true);
                labels.setPadding(dp(14),0,0,0);
                labels.addView(s.text(str(badge,"name"),15.5f,s.fg));
                String description = str(badge,"description");
                if (!description.isEmpty()) labels.addView(s.text(description,13,s.fgDim));
                fill(row, labels);
                if (selected.equals(id)) row.addView(value("Выбран"));
                else link(row, () -> select(id));
                s.addToCard(row);
                image.post(() -> icon(image, str(badge, "image_url"), 0));
            }
            if (!selected.isEmpty()) {
                gap();
                s.danger("Снять значок", null, () -> select(null));
            }
        });
    }

    private static void icon(ImageView icon, String url, int attempt) {
        if (!icon.isAttachedToWindow() || media(url) == null) return;
        Drawable image = SvagaChat.badge(url);
        if (image != null) icon.setImageDrawable(image);
        else if (attempt < 20) icon.postDelayed(() -> icon(icon, url, attempt + 1), 400);
    }

    private void select(String id) {
        save("Выбор значка", () -> session.call("PUT", "/api/viewer/collectible-badge-selection",
                new JSONObject().put("badge_id", id == null ? JSONObject.NULL : id)), () -> s.render(true));
    }

    void save(String title, Callable<JSONObject> work, Runnable done) {
        AlertDialog progress = new AlertDialog.Builder(c).setMessage(title + "…").setCancelable(false).show();
        task(progress.getWindow().getDecorView(), () -> {
            JSONObject result = work.call();
            SvagaChat.update(true);
            return result;
        }, result -> {
            progress.dismiss();
            done.run();
            Toast.makeText(c, "Сохранено", Toast.LENGTH_SHORT).show();
        }, e -> {
            progress.dismiss();
            error(c, e);
            if (SvagaSession.read() == null) s.back();
        });
    }

    private JSONObject channel() throws Exception {
        JSONArray channels = session.get("/api/viewer/channels").getJSONArray("channels");
        for (int i = 0; i < channels.length(); i++) {
            JSONObject channel = channels.optJSONObject(i);
            if ("olesha".equalsIgnoreCase(str(channel, "channel_name"))) return channel;
        }
        return null;
    }

    static void copy(Context c, String id, String login) {
        SvagaSession account = SvagaSession.read();
        if (account == null) {
            SvagaSession.connect(c, () -> {
                if (SvagaSession.read() != null) copy(c, id, login);
            });
            return;
        }
        // Keep the imported draft while the editor rebuilds its controls.
        SvagaHub[] pages = new SvagaHub[1];
        SettingsScreen.show(c, "Свага+ · Скопировать стиль", screen -> {
            if (pages[0] == null) pages[0] = new SvagaHub(screen, account);
            pages[0].style(id, login);
        }, false, null);
    }

    private static JSONObject sourceStyle(String id, String login) throws Exception {
        if (!id.isEmpty()) {
            JSONObject user = VodDownload.gql("query($s:ID!){user(id:$s){id login}}", id).getJSONObject("user");
            if (!id.equals(user.getString("id"))) throw new java.io.IOException();
            login = user.getString("login");
        }
        String key = login.toLowerCase(Locale.ROOT);
        if (!key.matches("[a-z0-9_]{1,25}")) return null;
        return get("/api/v3/channels/olesha/snapshot", null).getJSONObject("viewers").optJSONObject(key);
    }

    private void style() { style(null, null); }

    private void style(String id, String login) {
        s.keepDraft();
        if (editor != null) { editor.show(s::back); return; }
        fetch(() -> {
            JSONObject item = channel();
            if (item == null) return null;
            SvagaEditor draft = new SvagaEditor(this, session, item,
                    get("/api/viewer/presets", null).getJSONArray("presets"),
                    get("/api/viewer/font-presets", null).getJSONArray("font_presets"));
            if (id != null) draft.copyFrom(sourceStyle(id, login));
            return draft;
        }, editor -> {
            if (editor == null) s.hint("Оформление ника для Olesha недоступно этому аккаунту.");
            else { this.editor = editor; editor.show(s::back); }
        });
    }
}
