package tv.retwitch.mod;

import android.app.Dialog;
import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

import static tv.retwitch.mod.SvagaApi.*;

final class SvagaSession {
    private static final String REDIRECT = SITE + "/viewer-connect";
    private static final String CLIENT = "n1hsangf078rhglie7k4vq93ccgedd";

    final String token, login;
    private final String owner;

    private SvagaSession(String token, String login, String owner) {
        this.token = token;
        this.login = login;
        this.owner = owner;
    }

    // Private to this installation. Never exported by the mod's preferences backup.
    private static File file() {
        return new File(AppContext.get().getNoBackupFilesDir(), "svaga-session.json");
    }

    static synchronized SvagaSession read() {
        try {
            if (!file().isFile()) return null;
            JSONObject saved = new JSONObject(new String(Files.readAllBytes(file().toPath()), StandardCharsets.UTF_8));
            String owner = saved.getString("owner");
            if (!owner.equals(TwitchAuth.getUserId())) return null;
            return new SvagaSession(saved.getString("token"), saved.getString("login"), owner);
        } catch (Exception e) { return null; }
    }

    void signOut() {
        synchronized (SvagaSession.class) {
            SvagaSession current = read();
            if (current != null && current.token.equals(token)) file().delete();
        }
    }

    JSONObject call(String verb, String path, JSONObject body) throws Exception {
        SvagaSession current = read();
        if (current == null || !token.equals(current.token)) throw new IOException("Аккаунт изменился");
        try {
            return request(verb, path, token, body, null);
        } catch (SvagaApi.Error e) {
            if (e.status == 401 || e.status == 422 && "GET".equals(verb)) signOut();
            throw e;
        }
    }

    JSONObject get(String path) throws Exception { return call("GET", path, null); }

    static void connect(Context c, Runnable done) {
        new Login(c, done, false).show();
    }

    private static String field(JSONObject obj, String name) {
        Object value = obj.opt(name);
        if (value instanceof String && !((String) value).trim().isEmpty()) return ((String) value).trim();
        JSONObject data = obj.optJSONObject("data");
        value = data == null ? null : data.opt(name);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static String username(JSONObject obj) {
        for (String key : new String[]{"twitch_username", "twitch_login"}) {
            String name = field(obj, key);
            if (name.matches("[a-zA-Z0-9_]{1,25}")) return name;
        }
        return "";
    }

    static String viewerToken(JSONObject response) {
        String token = field(response, "token");
        if (token.regionMatches(true, 0, "Bearer ", 0, 7)) token = token.substring(7).trim();
        if (token.isEmpty() || "null".equalsIgnoreCase(token) || "Bearer".equalsIgnoreCase(token)) return "";
        for (int i = 0; i < token.length(); i++) {
            if (token.charAt(i) <= 32 || token.charAt(i) >= 127) return "";
        }
        return token;
    }

    // Only fixed descriptions and numeric status codes may appear in sign-in errors.
    private static String failure(String step, Exception e) {
        String reason;
        if (e instanceof SvagaApi.Error) {
            int code = ((SvagaApi.Error)e).status;
            reason = code >= 200 && code < 300 ? "сервер отклонил запрос" : "HTTP " + code;
        } else if (e instanceof java.net.SocketTimeoutException) reason = "сервер не ответил вовремя";
        else if (e instanceof javax.net.ssl.SSLException) reason = "ошибка защищённого соединения";
        else if (e instanceof java.net.UnknownHostException) reason = "адрес сервера недоступен";
        else if (e instanceof org.json.JSONException) reason = "неверный формат ответа";
        else if (e instanceof IOException) reason = "ошибка соединения или ответа сервера";
        else reason = "не удалось обработать ответ";
        return step + " · " + reason;
    }

    private static final class Login extends WebViewClient {
        private final String state = UUID.randomUUID().toString();
        private final String owner = TwitchAuth.getUserId();
        private final Runnable done;
        private final Dialog dialog;
        private final LinearLayout content;
        private final WebView browser;
        private final TextView status;
        private final ProgressBar progress;
        private final Button retry;
        private final Button website;
        private final boolean webOnly;
        private enum Stage { BROWSING, EXCHANGING, VERIFYING, CLOSED }
        private Stage stage = Stage.BROWSING;
        private final Runnable timeout = () -> fail("Время ожидания истекло. Проверьте подключение и повторите вход.");

        Login(Context c, Runnable done, boolean webOnly) {
            this.webOnly = webOnly;
            this.done = done;
            dialog = new Dialog(c);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCanceledOnTouchOutside(false);
            content = new LinearLayout(c);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setFitsSystemWindows(true);
            status = new TextView(c);
            int pad = Math.round(12 * c.getResources().getDisplayMetrics().density);
            status.setPadding(pad, pad, pad, pad);
            status.setTextSize(16);
            content.addView(status, -1, -2);
            progress = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            progress.setIndeterminate(true);
            content.addView(progress, -1, -2);

            // AlertDialog measures a bare WebView at its intrinsic height (zero before loading).
            browser = new WebView(c);
            content.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1f));
            browser.getSettings().setJavaScriptEnabled(true);
            browser.getSettings().setDomStorageEnabled(true);
            browser.getSettings().setAllowFileAccess(false);
            browser.getSettings().setAllowContentAccess(false);
            browser.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_NO_CACHE);
            CookieManager.getInstance().setAcceptThirdPartyCookies(browser, true);
            browser.setWebChromeClient(new WebChromeClient());
            browser.setWebViewClient(this);

            website = new Button(c);
            website.setText("Открыть сайт Сваги+");
            website.setAllCaps(false);
            website.setVisibility(View.GONE);
            website.setOnClickListener(v -> {
                dialog.dismiss();
                new Login(c, done, true).show();
            });
            content.addView(website, -1, -2);
            LinearLayout actions = new LinearLayout(c);
            content.addView(actions, -1, -2);
            retry = new Button(c);
            retry.setText("Повторить");
            retry.setOnClickListener(v -> {
                dialog.dismiss();
                new Login(c, done, webOnly).show();
            });
            actions.addView(retry, new LinearLayout.LayoutParams(0, -2, 1f));
            Button cancel = new Button(c);
            cancel.setText(webOnly ? "Закрыть" : "Отмена");
            cancel.setOnClickListener(v -> dialog.dismiss());
            actions.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1f));
            dialog.setContentView(content, new android.view.ViewGroup.LayoutParams(-1, -1));
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.setOnDismissListener(d -> {
                stage = Stage.CLOSED;
                content.removeCallbacks(timeout);
                browser.stopLoading();
                content.removeView(browser);
                browser.destroy();
            });
        }

        void show() {
            dialog.show();
            dialog.getWindow().setLayout(-1, -1);
            loading("Подключаемся к Сваге+…");
            content.post(() -> {
                if (!dialog.isShowing()) return;
                if (webOnly) {
                    // The site owns this OAuth flow and its cookies. Never read or export web storage.
                    browser.loadUrl(REDIRECT);
                    return;
                }
                SvagaHub.task(content, this::authorize, url -> {
                    if (stage != Stage.BROWSING) return;
                    loading("Загружаем Twitch…");
                    browser.loadUrl(url);
                }, e -> fail(failure("Ссылка входа", e)));
            });
        }

        private String authorize() throws Exception {
            String path = "/api/auth/twitch/authorize-url?redirect_uri=" + Uri.encode(REDIRECT) + "&state=" + state;
            Uri url = Uri.parse(field(SvagaApi.get(path, null), "url"));
            if (!"https".equals(url.getScheme()) || !"id.twitch.tv".equals(url.getEncodedAuthority())
                    || !"/oauth2/authorize".equals(url.getPath()) || !CLIENT.equals(url.getQueryParameter("client_id"))
                    || !REDIRECT.equals(url.getQueryParameter("redirect_uri"))
                    || !"code".equals(url.getQueryParameter("response_type"))
                    || !state.equals(url.getQueryParameter("state"))) throw new IOException("Некорректная ссылка входа");
            return url.toString();
        }

        private void loading(String text) {
            status.setText(text);
            progress.setVisibility(View.VISIBLE);
            content.removeCallbacks(timeout);
            content.postDelayed(timeout, 30000);
        }

        private void fail(String text) {
            if (stage == Stage.CLOSED) return;
            stage = Stage.CLOSED;
            content.removeCallbacks(timeout);
            progress.setVisibility(View.INVISIBLE);
            status.setText(text);
            retry.setEnabled(true);
            if (!webOnly) website.setVisibility(View.VISIBLE);
            browser.setVisibility(View.INVISIBLE);
        }

        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
            return req.isForMainFrame() && route(req.getUrl());
        }

        @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
            if (route(Uri.parse(url))) v.stopLoading();
            else loading(webOnly ? "Открываем сайт…" : "Загружаем Twitch…");
        }

        @Override public void onPageFinished(WebView v, String url) {
            if (route(Uri.parse(url))) return;
            content.removeCallbacks(timeout);
            progress.setVisibility(View.INVISIBLE);
            status.setText(webOnly ? "Сайт Сваги+ · Отдельный вход для сайта" : "Свага+ · Вход через Twitch");
        }

        @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError error) {
            if (req.isForMainFrame() && stage == Stage.BROWSING) fail("Страница не загрузилась. Проверьте подключение.");
        }

        @Override public void onReceivedHttpError(WebView v, WebResourceRequest req, WebResourceResponse response) {
            if (req.isForMainFrame() && stage == Stage.BROWSING) fail("Страница входа · HTTP " + response.getStatusCode());
        }

        private boolean route(Uri uri) {
            if (stage != Stage.BROWSING || !dialog.isShowing()) return true;
            String host = uri.getHost();
            if ("https".equals(uri.getScheme()) && host != null
                    && (host.equals(uri.getEncodedAuthority()) || (host + ":443").equals(uri.getEncodedAuthority()))) {
                if ("id.twitch.tv".equals(host) || "www.twitch.tv".equals(host) || "passport.twitch.tv".equals(host)
                        || "twitch.tv".equals(host) || "m.twitch.tv".equals(host)) return false;
                if (webOnly && "svagaplus.com".equals(host)) return false;
                String path = uri.getEncodedPath();
                if ("svagaplus.com".equals(host) && ("/viewer-connect".equals(path) || "/viewer-connect/".equals(path))) {
                    finishLogin(uri);
                    return true;
                }
            }
            fail("Не удалось подтвердить адрес страницы входа.");
            return true;
        }

        private void finishLogin(Uri uri) {
            stage = Stage.EXCHANGING;
            browser.stopLoading();
            String code = uri.getQueryParameter("code");
            if (!state.equals(uri.getQueryParameter("state")) || code == null || code.trim().isEmpty()
                    || uri.getQueryParameter("error") != null) {
                fail("Вход отменён или не подтверждён");
                return;
            }
            browser.setVisibility(View.INVISIBLE);
            retry.setEnabled(false);
            loading("Обмениваем код Twitch на сессию Сваги+…");
            SvagaHub.task(content, () -> {
                JSONObject body = new JSONObject().put("twitch_code", code).put("redirect_uri", REDIRECT);
                return request("POST", "/api/auth/twitch/viewer", null, body, null);
            }, response -> {
                if (stage != Stage.EXCHANGING || !dialog.isShowing()) return;
                String token = viewerToken(response);
                if (token.isEmpty()) {
                    fail("Обмен кода Twitch · Свага+ не вернула сессию");
                    return;
                }
                stage = Stage.VERIFYING;
                verify(token, username(response), true);
            }, e -> fail(failure("Обмен кода Twitch", e)));
        }

        private void verify(String token, String exchangeLogin, boolean first) {
            if (stage != Stage.VERIFYING || !dialog.isShowing()) return;
            loading(first ? "Проверяем профиль…" : "Повторно запрашиваем профиль…");
            SvagaHub.task(content, () -> SvagaApi.get("/api/viewer/me", token), profile -> {
                if (stage != Stage.VERIFYING || !dialog.isShowing()) return;
                String login = username(profile);
                if (login.isEmpty() && profile.optBoolean("success", false)) login = exchangeLogin;
                if (login.isEmpty()) {
                    fail("Профиль Сваги+ · в ответе нет логина Twitch");
                    return;
                }
                save(new SvagaSession(token, login, owner));
            }, e -> {
                if (stage != Stage.VERIFYING) return;
                boolean transientError = e instanceof java.net.SocketTimeoutException
                        || e instanceof java.net.SocketException || e instanceof java.net.UnknownHostException;
                if (e instanceof SvagaApi.Error) {
                    int status = ((SvagaApi.Error)e).status;
                    transientError = status == 502 || status == 503 || status == 504;
                }
                // Retry only the idempotent profile read. The Twitch code is single-use.
                if (first && transientError) content.postDelayed(() -> verify(token, exchangeLogin, false), 800);
                else fail(failure("Профиль Сваги+", e));
            });
        }

        private void save(SvagaSession session) {
            try {
                if (!owner.equals(TwitchAuth.getUserId())) throw new IOException("Аккаунт изменился");
                JSONObject saved = new JSONObject().put("owner", session.owner)
                        .put("login", session.login).put("token", session.token);
                synchronized (SvagaSession.class) {
                    Files.write(file().toPath(), saved.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                fail("Не удалось сохранить вход. Проверьте аккаунт и повторите попытку.");
                return;
            }
            dialog.dismiss();
            done.run();
        }
    }
}
