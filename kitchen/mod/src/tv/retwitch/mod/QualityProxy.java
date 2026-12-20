package tv.retwitch.mod;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import tv.retwitch.mod.ads.VaftLog;

/** Network lifetime and the small amount of state that belongs to a single IVS master URL. */
public final class QualityProxy {
    private static final String TAG = "RTQuality";
    private static ProxyRoutes routes;
    private static Network network;
    private static boolean watching;

    private QualityProxy() {}

    private static final SharedPreferences.OnSharedPreferenceChangeListener ACCOUNT = (prefs, key) -> {
        try {
            if (key == null || "authToken_v2".equals(key)) reset();
        } catch (Throwable t) {
            Log.w(TAG, "account reset failed", t);
            CrashReporter.report(TAG, "account reset failed", t);
        }
    };

    static synchronized void reset() {
        if (routes != null) routes.close();
        routes = null;
    }

    private static synchronized void changed(Network active) {
        if (!java.util.Objects.equals(active, network)) {
            network = active;
            reset();
        }
    }

    static synchronized ProxyRoutes routes() {
        Context context = AppContext.get();
        if (context != null) {
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            if (cm != null) {
                try {
                    changed(cm.getActiveNetwork());
                    if (!watching) {
                        cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                            private void update() {
                                try {
                                    changed(cm.getActiveNetwork());
                                } catch (Throwable t) {
                                    Log.w(TAG, "network reset failed", t);
                                    CrashReporter.report(TAG, "network reset failed", t);
                                }
                            }
                            @Override public void onAvailable(Network n) { update(); }
                            @Override public void onLost(Network n) { update(); }
                        });
                        TwitchAuth.watchAccount(ACCOUNT);
                        watching = true;
                    }
                } catch (SecurityException unavailable) {
                    // Without network state permission don't carry health to a later request.
                    reset();
                }
            }
        }
        if (routes == null) {
            OkHttpClient client = new OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).build();
            routes = new ProxyRoutes(new ProxyRequests(client, ProxySettings.getSelected(), PrivateViewing.ENABLED,
                    TwitchAuth::getAuthToken));
        }
        return routes;
    }

    /** A live preview, a VOD and a full-screen player can all request masters simultaneously. */
    public static final class Session {
        private ProxyRoutes owner;
        private ProxyBackend actual;
        private ProxyBackend picked;
        private ProxyHealth.Issue reason;
        private long revision;

        synchronized ProxyBackend active() {
            return owner == null || owner.health.closed ? null : actual;
        }

        synchronized String notice() {
            if (actual == null || owner.health.closed) return "";
            if (reason == ProxyHealth.Issue.DIRECT) {
                return Strings.pick("Этот канал доступен напрямую через Twitch", "This channel uses Twitch directly");
            }
            String label = actual == ProxyBackend.DISABLED ? "Twitch" : actual.shortLabel();
            if (picked == actual || picked == ProxyBackend.AUTO && actual.isReYohoho()) {
                return Strings.pickf("Плейлист через %s", "Playlist via %s", label);
            }
            String failed = picked == ProxyBackend.AUTO ? "ReYohoho" : picked.shortLabel();
            return Strings.pickf("%s недоступен. Плейлист через %s", "%s unavailable. Playlist via %s", failed, label)
                    + (actual.countsDrops() ? "" : " · " + Strings.proxyNoDrops());
        }

        /** May block. Called from the local server, recorder or downloader, never from an injected UI hook. */
        public String master(String source, boolean vod, boolean pip) {
            try {
                ProxyBackend selected = ProxySettings.getSelected();
                if (!selected.isActive() || vod && !selected.supportsVod()) {
                    synchronized (this) {
                        revision++;
                        actual = null;
                        owner = null;
                    }
                    return null;
                }
                Uri uri = Uri.parse(source);
                if (!"https".equals(uri.getScheme()) || !"usher.ttvnw.net".equals(uri.getAuthority())) return null;
                String name = uri.getLastPathSegment();
                if (name == null || !name.endsWith(".m3u8")) return null;
                String slug = name.substring(0, name.length() - 5).toLowerCase(Locale.ROOT);
                if (!slug.matches(vod ? "[0-9]+" : "[a-z0-9_]{1,25}")) return null;
                ProxyRoutes state = routes();
                long ticket;
                ProxyBackend active;
                synchronized (this) {
                    ticket = ++revision;
                    active = owner == state ? actual : null;
                }
                ProxyRequests.Reply reply = state.load(selected, source, slug, vod, pip, active);
                boolean ok = reply != null && reply.sample.ok() && reply.body != null;
                ProxyBackend via = ok ? reply.backend : ProxyBackend.DISABLED;
                synchronized (this) {
                    if (state.health.closed || selected != ProxySettings.getSelected()) return null;
                    // Overlapping HEAD/GETs each need their own signed reply. Only the newest updates the picker.
                    if (ticket != revision) return ok ? reply.body : null;
                    owner = state;
                    actual = via;
                    picked = selected;
                    reason = reply == null ? ProxyHealth.Issue.TIMEOUT : reply.sample.issue;
                }
                String line = (vod ? "vod" : "live") + " master " + selected + " -> "
                        + (ok ? via.name() : "Twitch") + (ok ? " " + reply.sample.height + "p " + reply.sample.ms + " ms"
                        : " " + reason);
                Log.i(TAG, line);
                VaftLog.log(line);
                return ok ? reply.body : null;
            } catch (Throwable t) {
                // Transport exceptions can contain signed URLs. Never log the exception message.
                Throwable safe = new IllegalStateException(t.getClass().getName());
                safe.setStackTrace(t.getStackTrace());
                Log.w(TAG, "proxy selection failed", safe);
                CrashReporter.report(TAG, "proxy selection failed", safe);
                return null;
            }
        }

        public synchronized boolean failed() {
            return actual == ProxyBackend.DISABLED && reason != ProxyHealth.Issue.DIRECT && !owner.health.closed;
        }
    }
}
