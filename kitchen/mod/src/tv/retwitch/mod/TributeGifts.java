package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Switch;
import android.widget.Toast;
import android.util.Base64;

import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Tribute opt-in belongs to the signed-in Twitch account, never the channel or message sender. */
final class TributeGifts {
    // Base64(SHA-256(lowercase Twitch login in UTF-8)). Keep personal logins out of public sources.
    // This is a local feature flag, not server-side access control.
    private static final List<String> LOGINS = Arrays.asList(
            "PLYTyKE+JKLmKfpgshgjFdU0MH9KHRNnn/fWcOK4KRY=");
    private static String digest(String login) throws NoSuchAlgorithmException {
        return Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(login.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }

    private static WeakReference<SettingsScreen> screen = new WeakReference<>(null);
    private static SharedPreferences observed;
    private static final SharedPreferences.OnSharedPreferenceChangeListener CHANGE = (prefs, key) -> {
        if (key == null || "name".equals(key) || "userIdInt".equals(key) || "authToken_v2".equals(key)) {
            resume(AppContext.get());
            refresh();
        }
    };

    private TributeGifts() {}

    static void refresh() {
        SettingsScreen s = screen.get();
        if (s != null) s.refreshIfVisible();
    }

    static void resume(Context c) {
        if (c == null) return;
        SharedPreferences p = user(c);
        if (observed != p) {
            if (observed != null) observed.unregisterOnSharedPreferenceChangeListener(CHANGE);
            observed = p;
            TributeSession.cleanup(c);
            String draft = settings(c).getString("draft", null);
            if (draft != null) {
                settings(c).edit().remove("draft").apply();
                TributeSession.forget(c, draft);
            }
            p.registerOnSharedPreferenceChangeListener(CHANGE);
        }
        String owner = account(c);
        String bound = settings(c).getString("owner", null);
        if (bound != null && !bound.equals(owner)) {
            disconnect(c);
            return;
        }
        TributeSession.checkOwner(owner);
        if (owner != null && enabled(c, owner)) TributeSession.restore(c, owner);
    }

    static void toast(Context c, String ru, String en) {
        Toast.makeText(c.getApplicationContext(), Strings.pick(ru, en), Toast.LENGTH_LONG).show();
    }

    static void settingsRow(SettingsScreen s) {
        Context c = s.context;
        String owner = account(c);
        if (owner == null) return;
        screen = new WeakReference<>(s);
        boolean linked = profile(c, owner) != null;
        s.action(Strings.pick("Telegram для Tribute", "Telegram for Tribute"),
                linked ? Strings.pick("Подключён · Управление входом", "Connected · Manage login")
                       : Strings.pick("Войти для активации подарочных подписок", "Sign in to claim gift subscriptions"),
                () -> {
                    if (!owner.equals(account(c))) return;
                    boolean connected = profile(c, owner) != null;
                    AlertDialog.Builder b = new AlertDialog.Builder(c).setTitle("Telegram · Tribute")
                            .setMessage(Strings.pick(
                                    "Войдите на web.telegram.org и откройте Tribute. Вход сохранится в отдельном профиле WebView на этом устройстве. Автоактивация включается отдельно в меню ⋮ у поля чата. При включении подарки из текущего чата будут приниматься на этот Telegram.",
                                    "Sign in at web.telegram.org and open Tribute. This device keeps a separate WebView profile. Enable auto-claim separately in the ⋮ menu next to chat input. Gifts from the active chat will go to this Telegram account."))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(connected ? Strings.pick("Открыть", "Open") : Strings.pick("Войти", "Sign in"),
                                    (d, w) -> TributeSession.open(c, owner));
                    if (connected) b.setNeutralButton(Strings.pick("Отключить", "Disconnect"), (d, w) -> {
                        if (owner.equals(account(c))) disconnect(c);
                    });
                    b.show();
                });
    }

    static void disconnect(Context c) {
        String old = settings(c).getString("profile", null);
        settings(c).edit().clear().apply();
        TributeSession.close();
        TributeSession.forget(c, old);
        refresh();
    }

    static String profile(Context c, String owner) {
        SharedPreferences p = settings(c);
        return owner != null && owner.equals(account(c)) && owner.equals(p.getString("owner", null))
                ? p.getString("profile", null) : null;
    }

    static void bind(Context c, String owner, String profile) {
        if (owner.equals(account(c))) {
            settings(c).edit().remove("draft").putString("owner", owner).putString("profile", profile).apply();
        }
    }

    static void setEnabled(Context c, String owner, boolean on) {
        if (!owner.equals(account(c))) return;
        if (on && profile(c, owner) == null) {
            toast(c, "Сначала войдите в SvagaMod → Чат → Telegram для Tribute",
                    "First sign in under SvagaMod → Chat → Telegram for Tribute");
            return;
        }
        settings(c).edit().putBoolean(owner, on).apply();
        if (on) TributeSession.restore(c, owner);
        else TributeSession.close();
    }

    private static SharedPreferences user(Context c) {
        return c.getSharedPreferences("twitch_user_prefs", Context.MODE_PRIVATE);
    }

    private static SharedPreferences settings(Context c) {
        return c.getSharedPreferences("svaga_tribute", Context.MODE_PRIVATE);
    }

    // TwitchAuth.getUsername() also accepts display names, which cannot grant access here.
    static String account(Context c) {
        if (c == null) return null;
        try {
            SharedPreferences p = user(c);
            String login = p.getString("name", "").toLowerCase(Locale.ROOT);
            if (!LOGINS.contains(digest(login)) || p.getString("authToken_v2", "").isEmpty()) return null;
            int id = p.getInt("userIdInt", 0);
            return id > 0 ? login + "." + id : null;
        } catch (ClassCastException | NullPointerException | NoSuchAlgorithmException malformed) {
            return null;
        }
    }

    static boolean enabled(Context c, String owner) {
        return profile(c, owner) != null && settings(c).getBoolean(owner, false);
    }

    static View row(Context c) {
        String owner = account(c);
        return owner == null ? null : new GiftSwitch(c, owner);
    }

    private static final class GiftSwitch extends Switch implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final String owner;

        GiftSwitch(Context c, String owner) {
            super(c);
            this.owner = owner;
            float density = getResources().getDisplayMetrics().density;
            int padding = Math.round(24 * density);
            setPaddingRelative(padding, 0, padding, 0);
            setMinHeight(Math.round(52 * density));
            setText(Strings.pick("Автоактивация подарков Tribute", "Auto-claim Tribute gifts"));
            setTextSize(16);
            setSwitchPadding(Math.round(12 * density));
            setShowText(false);
            setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{0xFF9147FF, 0xFF72727D}));
            setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
            setSaveEnabled(false);
            refresh();
            setOnClickListener(v -> {
                TributeGifts.setEnabled(c, owner, isChecked());
                refresh();
            });
        }

        private void refresh() {
            boolean allowed = owner.equals(account(getContext()));
            setVisibility(allowed ? VISIBLE : GONE);
            setChecked(allowed && enabled(getContext(), owner));
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            user(getContext()).registerOnSharedPreferenceChangeListener(this);
            settings(getContext()).registerOnSharedPreferenceChangeListener(this);
            refresh();
        }

        @Override protected void onDetachedFromWindow() {
            user(getContext()).unregisterOnSharedPreferenceChangeListener(this);
            settings(getContext()).unregisterOnSharedPreferenceChangeListener(this);
            super.onDetachedFromWindow();
        }

        @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            refresh();
        }
    }
}
