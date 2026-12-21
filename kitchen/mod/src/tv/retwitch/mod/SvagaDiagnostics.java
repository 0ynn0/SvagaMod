package tv.retwitch.mod;

import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Display identity for diagnostic files and reports. The upstream build supplies BuildInfo. */
public final class SvagaDiagnostics {
    public static final String NAME = "SvagaMod";
    public static final String VERSION = NAME + " " + BuildInfo.VERSION_NAME;

    private SvagaDiagnostics() {}

    public static String logName(String kind) {
        String stamp = new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date());
        return NAME + "-" + kind + "-" + stamp + ".txt";
    }

    public static String logHeader() {
        return "log started: " + VERSION + ", Android " + Build.VERSION.RELEASE
                + " (SDK " + Build.VERSION.SDK_INT + "), " + Build.MANUFACTURER + " " + Build.MODEL;
    }
}
