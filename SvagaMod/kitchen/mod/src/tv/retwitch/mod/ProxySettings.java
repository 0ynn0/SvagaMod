package tv.retwitch.mod;

import android.content.Context;
import android.content.SharedPreferences;

/** The explicit choice only. A transient failure or measured winner must never change it. */
public final class ProxySettings {

    private static final String PREFS_NAME = "retwitch_proxy_settings";
    private static final String KEY_BACKEND = "backend";
    private static final String KEY_CUSTOM_URL = "custom_url";

    private ProxySettings() {
    }

    public static ProxyBackend getSelected() {
        Context context = AppContext.get();
        if (context == null) {
            return ProxyBackend.DISABLED;
        }
        return ProxyBackend.saved(prefs(context).getString(KEY_BACKEND, null));
    }

    public static void setSelected(Context context, ProxyBackend backend) {
        boolean wasEnabled = getSelected().isActive();
        prefs(context).edit().putString(KEY_BACKEND, backend.name()).apply();
        // Cancel pending account requests on disable. Guest checks cannot rank a signed session.
        if (backend.isActive() != wasEnabled) QualityProxy.reset();
    }

    public static String getCustomUrl() {
        Context context = AppContext.get();
        if (context == null) {
            return "";
        }
        return prefs(context).getString(KEY_CUSTOM_URL, "");
    }

    public static void setCustomUrl(Context context, String url) {
        prefs(context).edit().putString(KEY_CUSTOM_URL, url).apply();
        QualityProxy.reset();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
