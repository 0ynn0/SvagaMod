package tv.retwitch.mod;

import android.app.Dialog;
import android.content.Context;
import android.content.MutableContextWrapper;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Main-thread owner of one isolated Telegram Web A client. No access to Telegram's DOM or credentials. */
final class TributeSession {
    private static TributeSession current;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final String owner, profile;
    private final Context app;
    private final MutableContextWrapper context;
    private WebView web;
    private Dialog dialog;
    private TextView hint;
    private Button done;
    private JavaScriptReplyProxy frame;
    private TributeClaims claims;
    private final Runnable timeout = () -> fail("Откройте Telegram для Tribute в настройках чата SvagaMod",
            "Open Telegram for Tribute in SvagaMod chat settings");
    private final Runnable idle = () -> { if (current == this) close(); };

    private TributeSession(Context c, String owner, String profile) {
        this.owner = owner;
        this.profile = profile;
        app = c.getApplicationContext();
        context = new MutableContextWrapper(app);
    }

    static void checkOwner(String owner) {
        if (current != null && !current.owner.equals(owner)) close();
    }

    static void open(Context c, String owner) {
        if (!owner.equals(TributeGifts.account(c))) return;
        close();
        String id = TributeGifts.profile(c, owner);
        if (id == null) {
            id = "tribute-" + UUID.randomUUID();
            // The process may die between signing in and tapping Connect.
            c.getSharedPreferences("svaga_tribute", 0).edit().putString("owner", owner)
                    .putString("draft", id).apply();
        }
        start(c, owner, id, true);
    }

    static void restore(Context c, String owner) {
        String id = TributeGifts.profile(c, owner);
        if (id == null || !TributeGifts.enabled(c, owner)) return;
        if (current != null && current.owner.equals(owner) && current.profile.equals(id)) {
            current.activate();
            return;
        }
        close();
        start(c, owner, id, false);
    }

    private static void start(Context c, String owner, String profile, boolean interactive) {
        TributeSession session = new TributeSession(c, owner, profile);
        current = session;
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
                    || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
                    || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                throw new UnsupportedOperationException();
            }
            cleanup(c);
            if (interactive) session.context.setBaseContext(c);
            session.init();
            if (interactive) session.show(c);
            else MAIN.postDelayed(session.timeout, 45000);
            session.web.loadUrl(TributeMiniApp.OPEN);
        } catch (RuntimeException | LinkageError unavailable) {
            session.fail("Для изолированного входа обновите Android System WebView",
                    "Update Android System WebView to use isolated login");
        }
    }

    private boolean valid() { return current == this && owner.equals(TributeGifts.account(app)); }

    private void init() {
        web = new WebView(context);
        WebViewCompat.setProfile(web, profile);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                Uri url = request.getUrl();
                return !valid() || !"https".equals(url.getScheme())
                        || (request.isForMainFrame() && !"web.telegram.org".equals(url.getEncodedAuthority()));
            }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                fail("Telegram закрыт. Подключитесь снова", "Telegram closed. Please reconnect");
                return true;
            }
        });
        WebViewCompat.addWebMessageListener(web, "SvagaTribute", TributeMiniApp.ORIGINS,
                (v, msg, origin, main, proxy) -> {
                    if (main || !valid() || !TributeMiniApp.ORIGINS.contains(origin.toString())
                            || msg.getType() != WebMessageCompat.TYPE_STRING) return;
                    message(proxy, msg.getData());
                });
        WebViewCompat.addDocumentStartJavaScript(web, TributeMiniApp.SCRIPT, TributeMiniApp.ORIGINS);
    }

    private void show(Context c) {
        dialog = new Dialog(c, android.R.style.Theme_DeviceDefault_NoActionBar);
        Window window = dialog.getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.VERTICAL);
        hint = new TextView(c);
        int p = Math.round(16 * c.getResources().getDisplayMetrics().density);
        hint.setPadding(p, p, p, p);
        hint.setText(Strings.pick("Войдите на web.telegram.org и запустите Tribute. Если оно не открылось, нажмите «Открыть Tribute».",
                "Sign in at web.telegram.org and launch Tribute. Tap Open Tribute if needed."));
        layout.addView(hint, -1, -2);
        layout.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(c);
        Button retry = new Button(c);
        retry.setText(Strings.pick("Открыть Tribute", "Open Tribute"));
        retry.setOnClickListener(v -> {
            if (!valid()) return;
            frame = null;
            done.setEnabled(false);
            if (TributeMiniApp.OPEN.equals(web.getUrl())) web.reload();
            else web.loadUrl(TributeMiniApp.OPEN);
        });
        done = new Button(c);
        done.setEnabled(false);
        done.setText(Strings.pick("Подключить", "Connect"));
        done.setOnClickListener(v -> {
            if (frame == null || !valid()) return;
            TributeGifts.bind(app, owner, profile);
            dismiss();
            TributeGifts.refresh();
            if (TributeGifts.enabled(app, owner)) activate();
            else MAIN.postDelayed(idle, 90000);
        });
        bar.addView(retry, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(done, new LinearLayout.LayoutParams(0, -2, 1));
        layout.addView(bar, -1, -2);
        dialog.setContentView(layout);
        dialog.setOnDismissListener(d -> {
            if (current == this && dialog == d) {
                if (valid()) TributeGifts.setEnabled(app, owner, false);
                else close();
            }
        });
        dialog.show();
    }

    private void message(JavaScriptReplyProxy proxy, String data) {
        if ("ready".equals(data) && frame == null) {
            MAIN.removeCallbacks(timeout);
            frame = proxy;
            if (dialog != null) {
                hint.setText(Strings.pick("Tribute открыт. Проверьте аккаунт и нажмите «Подключить».",
                        "Tribute is open. Check your account and tap Connect."));
                done.setEnabled(true);
            } else activate();
        } else if ((frame == proxy && "closed".equals(data)) || (frame == null && "unsupported".equals(data))) {
            frame = null;
            if (dialog == null) timeout.run();
            else {
                done.setEnabled(false);
                hint.setText(Strings.pick("Не удалось подключиться. Откройте Tribute ещё раз.",
                        "Could not connect. Open Tribute again."));
            }
        } else if (frame == proxy && claims != null) claims.reply(data);
    }

    private void activate() {
        if (!valid() || dialog != null || frame == null || claims != null || !TributeGifts.enabled(app, owner)) return;
        MAIN.removeCallbacks(idle);
        claims = new TributeClaims(owner, frame::postMessage, this::result);
        claims.start();
    }

    private void result(String status) {
        if (!valid()) return;
        switch (status) {
            case "ok": TributeGifts.toast(app, "Подарочная подписка Tribute активирована", "Tribute gift claimed"); break;
            case "taken": TributeGifts.toast(app, "Подарок Tribute уже забрали", "Tribute gift already claimed"); break;
            case "invalid": TributeGifts.toast(app, "Подарок Tribute недоступен", "Tribute gift unavailable"); break;
            case "login": fail("Войдите в Telegram для Tribute повторно", "Sign in to Telegram for Tribute again"); break;
            case "limit": fail("Лимит Tribute. Автоактивация отключена", "Tribute rate limit. Auto-claim disabled"); break;
            default: fail("Проверьте подарок в Tribute. Автоактивация отключена",
                    "Check the gift in Tribute. Auto-claim disabled");
        }
    }

    private void fail(String ru, String en) {
        if (current != this) return;
        if (valid()) {
            TributeGifts.toast(app, ru, en);
            TributeGifts.setEnabled(app, owner, false);
        } else close();
    }

    static void close() {
        TributeClaims.stop();
        TributeSession s = current;
        current = null;
        if (s == null) return;
        MAIN.removeCallbacks(s.timeout);
        MAIN.removeCallbacks(s.idle);
        s.dismiss();
        if (s.web != null) s.web.destroy();
        s.app.getSharedPreferences("svaga_tribute", 0).edit().remove("draft").apply();
        if (!s.profile.equals(TributeGifts.profile(s.app, s.owner))) forget(s.app, s.profile);
    }

    private void dismiss() {
        if (dialog == null) return;
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        dialog.setOnDismissListener(null);
        dialog.dismiss();
        dialog = null;
        hint = null;
        done = null;
        context.setBaseContext(app);
    }

    // Some WebView versions cannot delete a profile loaded in this process.
    // Drop its binding immediately and retry deletion next launch, never reuse it.
    static void forget(Context c, String id) {
        if (id == null || !id.startsWith("tribute-")) return;
        SharedPreferences p = c.getSharedPreferences("svaga_tribute_cleanup", 0);
        Set<String> ids = new HashSet<>(p.getStringSet("pending", new HashSet<>()));
        ids.add(id);
        p.edit().putStringSet("pending", ids).apply();
        cleanup(c);
    }

    static void cleanup(Context c) {
        SharedPreferences p = c.getSharedPreferences("svaga_tribute_cleanup", 0);
        if (!p.contains("pending")) return;
        Set<String> ids = new HashSet<>(p.getStringSet("pending", new HashSet<>()));
        for (String id : new HashSet<>(ids)) {
            if (!id.startsWith("tribute-")) continue;
            try {
                ProfileStore store = ProfileStore.getInstance();
                if (!store.getAllProfileNames().contains(id) || store.deleteProfile(id)) ids.remove(id);
            } catch (RuntimeException | LinkageError inUse) { /* retry on next launch */ }
        }
        if (ids.isEmpty()) p.edit().remove("pending").apply();
        else p.edit().putStringSet("pending", ids).apply();
    }
}
