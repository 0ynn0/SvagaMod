package tv.retwitch.mod;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

import static tv.retwitch.mod.SvagaApi.*;

final class SvagaRating extends LinearLayout {
    private final String targetId;
    private String login;
    private final TextView label;
    private final Button plus, minus, connect;
    private SvagaSession session;
    private long next;
    private String scores;

    static void attach(View root, String id, String login) {
        View message = root.findViewById(UiHider.id(root.getContext(), "viewer_card_chat_message"));
        if (message == null || !(message.getParent() instanceof LinearLayout) || id.isEmpty() && login.isEmpty()) return;
        LinearLayout parent = (LinearLayout) message.getParent();
        SvagaRating row = new SvagaRating(parent.getContext(), id, login);
        parent.addView(row, parent.indexOfChild(message) + 1, new LinearLayout.LayoutParams(-1, -2));
        row.post(row::load);
    }

    SvagaRating(Context context, String id, String target) {
        super(context);
        targetId = id;
        login = target.toLowerCase(Locale.ROOT);
        setGravity(Gravity.CENTER_VERTICAL);
        int p = Math.round(12 * getResources().getDisplayMetrics().density);
        setPadding(p, 0, p, 0);
        label = new TextView(context);
        label.setTextSize(14);
        addView(label, new LayoutParams(0, -2, 1));
        minus = button("−", () -> vote(-1));
        plus = button("+", () -> vote(1));
        minus.setContentDescription("Понизить соцрейтинг");
        plus.setContentDescription("Повысить соцрейтинг");
        connect = button("Войти", () -> SvagaSession.connect(context, this::load));
        busy();
    }

    private Button button(String text, Runnable click) {
        Button b = new Button(getContext());
        b.setText(text);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(Math.round(48 * getResources().getDisplayMetrics().density));
        b.setOnClickListener(v -> click.run());
        addView(b, new LayoutParams(-2, -2));
        return b;
    }

    private void busy() {
        removeCallbacks(countdown);
        label.setText("Свага+ · Загрузка…");
        label.setOnClickListener(null);
        plus.setVisibility(GONE);
        minus.setVisibility(GONE);
        connect.setVisibility(GONE);
    }

    private String path() { return SOCIAL + "/viewers/" + login + "/rating"; }

    void load() {
        busy();
        SvagaHub.task(this, () -> {
            session = SvagaSession.read();
            if (login.isEmpty()) {
                resolvedById = true;
                JSONObject user = VodDownload.gql("query($s:ID!){user(id:$s){id login}}", targetId).getJSONObject("user");
                if (!ViewerCardDetails.matches(targetId, "", user.optString("id"), user.optString("login")))
                    throw new IOException("Не удалось определить зрителя");
                login = user.getString("login").toLowerCase(Locale.ROOT);
            }
            if (session != null) {
                try { return session.get(path()); }
                catch (SvagaApi.Error e) {
                    if (e.status != 401 && e.status != 422) throw e;
                    session = null;
                }
            }
            return SvagaApi.get(path(), null);
        }, this::showScores, e -> {
            label.setText("Свага+ · Не удалось загрузить рейтинг. Повторить");
            label.setOnClickListener(v -> load());
        });
    }

    private void showScores(JSONObject data) {
        JSONObject user = data.optJSONObject("viewer");
        if (user != null && !targetId.isEmpty() && !str(user, "twitch_id").isEmpty()
                && !targetId.equals(str(user, "twitch_id"))) {
            if (resolvedById) {
                busy();
                label.setText("Свага+ · Профиль не совпадает");
            } else {
                login = "";
                load();
            }
            return;
        }
        if (!data.optBoolean("enabled", true) || !data.has("swag_score") && !data.has("score")) {
            busy();
            label.setText("Свага+ · Рейтинг недоступен");
            return;
        }
        scores = "Свага  " + data.optInt("swag_score", data.optInt("score"))
                + "   ·   Соцрейтинг  " + data.optInt("social_score");
        next = Math.max(next, nextVote(data));
        controls();
    }

    private boolean resolvedById;

    private final Runnable countdown = this::controls;

    private void controls() {
        removeCallbacks(countdown);
        boolean own = session != null && session.login.equalsIgnoreCase(login);
        boolean vote = !own && session != null;
        long seconds = (next - System.currentTimeMillis() + 999) / 1000;
        label.setText(scores + (vote && seconds > 0 ? "\nСледующий голос через " + seconds + " с" : ""));
        connect.setVisibility(session == null ? VISIBLE : GONE);
        minus.setVisibility(vote ? VISIBLE : GONE);
        plus.setVisibility(vote ? VISIBLE : GONE);
        minus.setEnabled(seconds <= 0);
        plus.setEnabled(seconds <= 0);
        if (vote && seconds > 0) postDelayed(countdown, 1000);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(countdown);
        super.onDetachedFromWindow();
    }

    private void vote(int value) {
        plus.setEnabled(false);
        minus.setEnabled(false);
        SvagaHub.task(this, () -> {
            JSONObject body = new JSONObject().put("target_login", login).put("value", value);
            return session.call("POST", SOCIAL + "/votes", body);
        }, data -> {
            next = nextVote(data);
            if (data.has("social_score") && (data.has("swag_score") || data.has("score"))) showScores(data);
            else load();
        }, e -> {
            if (e instanceof SvagaApi.Error) {
                SvagaApi.Error error = (SvagaApi.Error) e;
                next = error.next;
                if (error.status == 401) session = null;
            }
            controls();
            SvagaHub.error(getContext(), e);
        });
    }
}
