package tv.retwitch.mod;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

import static tv.retwitch.mod.SvagaApi.*;

final class SvagaRating extends LinearLayout {
    private final String targetId;
    private String login;
    private TextView cardTitle;
    private final TextView status, swag, social;
    private final LinearLayout stats, votes;
    private final int fg, muted, accent;
    private final Button plus, minus, connect;
    private SvagaSession session;
    private long next;

    static void attach(View root, TextView title, String id, String login) {
        View message = root.findViewById(UiHider.id(root.getContext(), "viewer_card_chat_message"));
        if (message == null || !(message.getParent() instanceof LinearLayout) || id.isEmpty() && login.isEmpty()) return;
        LinearLayout parent = (LinearLayout) message.getParent();
        SvagaRating row = new SvagaRating(parent.getContext(), id, login, title.getCurrentTextColor());
        row.cardTitle = title;
        parent.addView(row, parent.indexOfChild(message) + 1, new LinearLayout.LayoutParams(-1, -2));
        LayoutParams margins = new LayoutParams(-1, -2);
        margins.setMargins(row.dp(16), 0, row.dp(16), row.dp(8));
        parent.addView(row.button("Скопировать стиль", 15,
                () -> SvagaHub.copy(row.getContext(), row.targetId, row.login)), 0, margins);
        row.post(row::load);
    }

    SvagaRating(Context context, String id, String target, int titleColor) {
        super(context);
        targetId = id;
        login = target.toLowerCase(Locale.ROOT);
        // Twitch can use a dark viewer sheet even when the Android activity theme is light.
        boolean dark = Color.luminance(titleColor) > 0.4f;
        fg = dark ? 0xFFEFEFF1 : 0xFF0E0E10;
        muted = dark ? 0xFFADADB8 : 0xFF53535F;
        accent = SystemPalette.enabled()
                ? SystemPalette.tone(context, dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_700)
                : dark ? 0xFFBF94FF : 0xFF772CE8;

        setOrientation(VERTICAL);
        setPadding(dp(16), dp(8), dp(16), dp(8));
        stats = new LinearLayout(context);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setBaselineAligned(false);
        addView(stats, -1, -2);
        swag = metric("ic_lightning_bolt", "Свага");
        View divider = new View(context);
        divider.setBackgroundColor(dark ? 0x26FFFFFF : 0x26000000);
        stats.addView(divider, dp(1), dp(32));
        social = metric("ic_trophy", "Соцрейтинг");

        votes = new LinearLayout(context);
        votes.setBaselineAligned(false);
        votes.setPadding(0, dp(8), 0, 0);
        addView(votes, -1, -2);
        minus = button("−", 25, () -> vote(-1));
        plus = button("+", 25, () -> vote(1));
        minus.setContentDescription("Понизить соцрейтинг");
        plus.setContentDescription("Повысить соцрейтинг");
        votes.addView(minus, new LayoutParams(0, -2, 1));
        votes.addView(new View(context), dp(12), 1);
        votes.addView(plus, new LayoutParams(0, -2, 1));

        connect = button("Войти в Свагу+", 15, () -> SvagaSession.connect(context, this::load));
        LayoutParams loginParams = new LayoutParams(-1, -2);
        loginParams.topMargin = dp(8);
        addView(connect, loginParams);
        status = text("", 14, muted);
        status.setPadding(0, dp(6), 0, dp(4));
        addView(status, -1, -2);
        busy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView metric(String icon, String name) {
        LinearLayout cell = new LinearLayout(getContext());
        cell.setOrientation(VERTICAL);
        cell.setGravity(Gravity.CENTER);
        LinearLayout header = new LinearLayout(getContext());
        header.setGravity(Gravity.CENTER);
        int res = UiHider.res(getContext(), icon, "drawable");
        if (res != 0) {
            ImageView glyph = new ImageView(getContext());
            glyph.setImageResource(res);
            glyph.setColorFilter(accent);
            glyph.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams params = new LayoutParams(dp(16), dp(16));
            params.rightMargin = dp(5);
            header.addView(glyph, params);
        }
        header.addView(text(name, 14, muted));
        cell.addView(header, -2, -2);
        TextView value = text("", 19, fg);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setPadding(0, dp(3), 0, 0);
        cell.addView(value, -1, -2);
        stats.addView(cell, new LayoutParams(0, -2, 1));
        return value;
    }

    private Button button(String text, int sp, Runnable click) {
        Button b = new Button(getContext(), null, 0);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(sp);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{muted, accent}));
        int tint = accent & 0x00FFFFFF;
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000 | tint),
                SettingsScreen.rounded(0x20000000 | tint, dp(14)), null));
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void busy() {
        removeCallbacks(countdown);
        status.setVisibility(VISIBLE);
        status.setText("Свага+ · Загрузка…");
        status.setOnClickListener(null);
        status.setClickable(false);
        stats.setVisibility(GONE);
        votes.setVisibility(GONE);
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
                String account = login;
                post(() -> {
                    if (cardTitle != null) ViewerCardDetails.resolvedLogin(cardTitle, targetId, account);
                });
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
            status.setText("Свага+ · Не удалось загрузить рейтинг. Повторить");
            status.setOnClickListener(v -> load());
        });
    }

    private void showScores(JSONObject data) {
        JSONObject user = data.optJSONObject("viewer");
        if (user != null && !targetId.isEmpty() && !str(user, "twitch_id").isEmpty()
                && !targetId.equals(str(user, "twitch_id"))) {
            if (resolvedById) {
                busy();
                status.setText("Свага+ · Профиль не совпадает");
            } else {
                login = "";
                load();
            }
            return;
        }
        if (!data.optBoolean("enabled", true) || data.isNull("swag_score") && data.isNull("score")) {
            busy();
            status.setText("Свага+ · Рейтинг недоступен");
            return;
        }
        swag.setText(SvagaUi.scoreText(data.optInt("swag_score", data.optInt("score")), false));
        social.setText(SvagaUi.scoreText(data.optInt("social_score"), true));
        stats.setVisibility(VISIBLE);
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
        boolean waiting = vote && seconds > 0;
        status.setVisibility(waiting ? VISIBLE : GONE);
        if (waiting) status.setText("Следующий голос через " + seconds + " с");
        connect.setVisibility(session == null ? VISIBLE : GONE);
        votes.setVisibility(vote ? VISIBLE : GONE);
        minus.setEnabled(vote && !waiting);
        plus.setEnabled(vote && !waiting);
        if (waiting) postDelayed(countdown, 1000);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(countdown);
        super.onDetachedFromWindow();
    }

    private void vote(int value) {
        if (session == null || !plus.isEnabled() || !minus.isEnabled()) return;
        plus.setEnabled(false);
        minus.setEnabled(false);
        SvagaHub.task(this, () -> {
            JSONObject body = new JSONObject().put("target_login", login).put("value", value);
            return session.call("POST", SOCIAL + "/votes", body);
        }, data -> {
            next = nextVote(data);
            if (!data.isNull("social_score") && (!data.isNull("swag_score") || !data.isNull("score"))) showScores(data);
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
