package tv.retwitch.mod;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Html;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * GitHub Releases provides the fork APK size and SHA-256. Android verifies the signing key.
 * The system installer always asks: an app can't update itself silently.
 */
final class ModUpdate {

    private static final String TAG = "RTUpdate";
    private static final String PREFS = "svagamod_github_update";
    private static final String KEY_LATER = "later_until";
    private static final String KEY_NOTIFIED = "notified_version";
    /** The background check's interval (issue #22): a setting, so outside the backup-excluded state file above. */
    private static final String SETTINGS = "retwitch_update_settings";
    private static final String KEY_INTERVAL = "interval_minutes";
    static final int[] INTERVAL_MINUTES = {30, 60, 180, 360, 720, 1440};
    private static final int DEFAULT_MINUTES = 720;
    /**
     * Before 30 minutes came in (issue #24) the choice was saved as an index into these hours: read when the minutes
     * aren't there yet, so a saved "every hour" doesn't slide to the option now in its place.
     */
    private static final String KEY_INTERVAL_OLD = "interval_index";
    private static final int[] OLD_INTERVAL_HOURS = {1, 3, 6, 12, 24};
    private static final String CHANNEL = "retwitch_update";
    private static final int NOTIFICATION_ID = 0x7e7001;
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final int TIMEOUT_MS = 15000;
    private static final String TRANSFER = "download_request";
    private static final String FAILED = "download_failed";
    private static final String SKIPPED = "download_skipped";
    private static WeakReference<SettingsScreen> screen = new WeakReference<>(null);
    private static boolean checking;

    static final class Release {
        String version;
        String apk;
        String sha256;
        long size;
        String notes;
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean checked;
    private static WeakReference<Activity> startupHost = new WeakReference<>(null);
    private static Release startupOffer;
    /** Only an explicit Install tap may continue after the system permission dialog. */
    private static String permissionFor;
    private static WeakReference<Activity> permissionHost = new WeakReference<>(null);

    private ModUpdate() {
    }

    static void install(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            public void onActivityCreated(Activity a, Bundle b) { }
            public void onActivityStarted(Activity a) { }
            public void onActivityResumed(Activity a) { resumed(a); }
            public void onActivityPaused(Activity a) {
                if (startupHost.get() == a) startupHost.clear();
            }
            public void onActivityStopped(Activity a) { }
            public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            public void onActivityDestroyed(Activity a) { }
        });
    }

    /** First resume, not Application.onCreate: that one runs in Twitch's background processes too. */
    private static void resumed(Activity activity) {
        try {
            String name = activity.getClass().getName();
            if (LoggedOut.LANDING.equals(name) || LoggedOut.LOGIN.equals(name)) {
                startupHost = new WeakReference<>(activity);
            }
            if (!checked) {
                checked = true;
                SharedPreferences state = prefs(activity);
                String version = state.getString("version", "");
                if (!version.isEmpty() && !SvagaReleases.newer(version, BuildInfo.VERSION_NAME)) {
                    discard(activity);
                    state.edit().clear().apply();
                } else if (pending(activity) && !UpdateDownloadJob.scheduled(activity)) {
                    // Android may discard a scheduled job on a force stop.
                    queue(activity, stored(activity), state.getBoolean("unmetered", false));
                }
                schedule(activity);
                if (Toggles.on(Toggles.UPDATE_CHECK) || backgroundChecks()) {
                    checkNow(activity, activity instanceof UpdateActivity ? UpdateCheckSource.BACKGROUND : UpdateCheckSource.STARTUP);
                }
            }
            showStartupOffer();
            if (permissionFor != null && permissionHost.get() == activity) {
                String hash = permissionFor;
                permissionFor = null;
                Release r = stored(activity);
                if (r != null && hash.equals(r.sha256) && ready(activity, r) && activity.getPackageManager().canRequestPackageInstalls()) {
                    openInstaller(activity, file(activity, r, false));
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "resume failed", t);
            CrashReporter.report(TAG, "resume failed", t);
        }
    }

    /**
     * The background check (UPDATE_NOTIFY) at the chosen interval, inexact and without waking the phone. The alarm lives
     * until a reboot or a force stop; every launch sets it again, and the receiver cancels it once the toggle is off.
     */
    static void schedule(Context context) {
        try {
            Context app = context.getApplicationContext();
            AlarmManager alarms = app.getSystemService(AlarmManager.class);
            PendingIntent check = PendingIntent.getBroadcast(app, 0, new Intent(app, UpdateCheckReceiver.class),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            if (backgroundChecks()) {
                long every = INTERVAL_MINUTES[intervalIndex(app)] * 60_000L;
                alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + every, every, check);
            } else {
                alarms.cancel(check);
            }
        } catch (Throwable t) {
            Log.w(TAG, "schedule failed", t);
        }
    }

    /** Position of the saved interval in {@link #INTERVAL_MINUTES}. */
    static int intervalIndex(Context context) {
        SharedPreferences settings = context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
        int minutes = settings.getInt(KEY_INTERVAL, -1);
        if (minutes < 0) {
            int old = settings.getInt(KEY_INTERVAL_OLD, -1);
            minutes = old >= 0 && old < OLD_INTERVAL_HOURS.length ? OLD_INTERVAL_HOURS[old] * 60 : DEFAULT_MINUTES;
        }
        int fallback = 0;
        for (int i = 0; i < INTERVAL_MINUTES.length; i++) {
            if (INTERVAL_MINUTES[i] == minutes) {
                return i;
            }
            if (INTERVAL_MINUTES[i] == DEFAULT_MINUTES) {
                fallback = i;
            }
        }
        return fallback;
    }

    /** From the setting: saved, and the alarm set again at once. */
    static void setIntervalIndex(Context context, int index) {
        context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_INTERVAL, INTERVAL_MINUTES[index]).remove(KEY_INTERVAL_OLD).apply();
        schedule(context);
    }

    /** Keep the receiver alive until the manifest result has been recorded and its job scheduled. */
    static void backgroundCheck(Context app, Runnable finished) {
        new Thread(() -> {
            try {
                Release r = readRelease();
                MAIN.post(() -> {
                    try {
                        if (backgroundChecks()) found(app, r, UpdateCheckSource.BACKGROUND);
                    } finally {
                        finished.run();
                    }
                });
            } catch (Exception e) {
                Log.w(TAG, "background check failed", e);
                CrashReporter.report(TAG, "background check failed", e);
                finished.run();
            }
        }, "RTUpdateNotify").start();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean backgroundChecks() {
        return Toggles.on(Toggles.UPDATE_NOTIFY) || Toggles.on(Toggles.UPDATE_AUTO_DOWNLOAD);
    }

    private static void checkNow(Context context, UpdateCheckSource check) {
        if (checking) return;
        checking = true;
        refresh();
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                Release r = readRelease();
                MAIN.post(() -> {
                    checking = false;
                    found(app, r, check);
                });
            } catch (Exception e) {
                Log.w(TAG, "check failed", e);
                CrashReporter.report(TAG, "check failed", e);
                MAIN.post(() -> {
                    checking = false;
                    if (check == UpdateCheckSource.MANUAL) Toast.makeText(app, Strings.updateCheckFailed(), Toast.LENGTH_SHORT).show();
                    // A release already listed in Settings can still be offered when GitHub is unreachable.
                    if (check.offersDialog(Toggles.on(Toggles.UPDATE_CHECK), Toggles.on(Toggles.UPDATE_AUTO_DOWNLOAD))) {
                        Release cached = stored(app);
                        if (cached != null) {
                            found(app, cached, check);
                            return;
                        }
                    }
                    refresh();
                });
            }
        }, "RTUpdateCheck").start();
    }

    private static Release readRelease() throws IOException, JSONException {
        return SvagaReleases.parse(read(connect(SvagaReleases.LATEST, 0)));
    }

    private static String read(HttpURLConnection connection) throws IOException {
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection connect(String address, long from) throws IOException {
        URL url = new URL(address);
        boolean api = address.equals(SvagaReleases.LATEST);
        for (int hop = 0; hop <= 3; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent", "SvagaMod/" + BuildInfo.VERSION_NAME);
            if (api) connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (from > 0) connection.setRequestProperty("Range", "bytes=" + from + "-");
            try {
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_OK || from > 0 && code == HttpURLConnection.HTTP_PARTIAL)
                    return connection;
                String location = connection.getHeaderField("Location");
                if (api || location == null || !(code == 301 || code == 302 || code == 303 || code == 307 || code == 308))
                    throw new IOException("GitHub HTTP " + code);
                url = new URL(url, location);
                if (!SvagaReleases.assetRedirect(url)) throw new IOException("Unexpected GitHub asset redirect");
            } catch (IOException e) {
                connection.disconnect();
                throw e;
            }
            connection.disconnect();
        }
        throw new IOException("Too many redirects");
    }

    private static Release stored(Context c) {
        SharedPreferences p = prefs(c);
        String version = p.getString("version", "");
        if (!SvagaReleases.newer(version, BuildInfo.VERSION_NAME)) return null;
        Release r = new Release();
        r.version = version;
        r.sha256 = p.getString("hash", "");
        r.size = p.getLong("size", 0);
        r.apk = p.getString("apk", "");
        if (!SvagaReleases.apkName(version).equals(r.apk) || !r.sha256.matches("[0-9a-f]{64}") || r.size <= 0) return null;
        r.notes = p.getString("notes", "");
        return r;
    }

    static File file(Context c, Release r, boolean partial) {
        return new File(new File(c.getCacheDir(), "retwitch-updates"), r.sha256 + (partial ? ".part" : ".apk"));
    }

    static boolean ready(Context c, Release r) {
        return file(c, r, false).length() == r.size && r.size > 0;
    }

    static boolean pending(Context c) {
        return prefs(c).contains(TRANSFER);
    }

    static Release requested(Context c, String request) {
        return request != null && request.equals(prefs(c).getString(TRANSFER, null)) ? stored(c) : null;
    }

    private static void discard(Context c) {
        UpdateDownloadJob.cancel(c);
        String hash = prefs(c).getString("hash", "");
        if (!hash.isEmpty()) {
            Release old = new Release();
            old.sha256 = hash;
            file(c, old, true).delete();
            file(c, old, false).delete();
        }
        c.getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);
        permissionFor = null;
    }

    private static void found(Context c, Release r, UpdateCheckSource check) {
        try {
            acceptRelease(c, r, check);
        } catch (Throwable t) {
            Log.w(TAG, "update check result failed", t);
            CrashReporter.report(TAG, "update check result failed", t);
            if (check == UpdateCheckSource.MANUAL) Toast.makeText(c, Strings.updateCheckFailed(), Toast.LENGTH_SHORT).show();
        } finally {
            refresh();
        }
    }

    private static void acceptRelease(Context c, Release r, UpdateCheckSource check) {
        if (!SvagaReleases.newer(r.version, BuildInfo.VERSION_NAME)) {
            if (check == UpdateCheckSource.MANUAL) Toast.makeText(c, Strings.updateLatest(), Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences p = prefs(c);
        Release old = stored(c);
        if (old != null && SvagaReleases.newer(old.version, r.version)) return;
        if (old == null || !r.sha256.equals(old.sha256)) {
            discard(c);
            p.edit().remove(TRANSFER).remove(FAILED).remove(SKIPPED).remove(KEY_NOTIFIED)
                    .putString("version", r.version).putString("hash", r.sha256).putLong("size", r.size)
                    .putString("apk", r.apk).putString("notes", r.notes).apply();
        }
        boolean autoDownload = Toggles.on(Toggles.UPDATE_AUTO_DOWNLOAD);
        if (check.offersDialog(Toggles.on(Toggles.UPDATE_CHECK), autoDownload)) {
            startupOffer = r;
            showStartupOffer();
        } else if (autoDownload) {
            if (!ready(c, r) && !pending(c) && !p.getBoolean(SKIPPED, false) && !p.getBoolean(FAILED, false)) queue(c, r, true);
        } else if (check.notifiesAvailable(Toggles.on(Toggles.UPDATE_NOTIFY))
                && !ready(c, r) && !pending(c) && !p.getBoolean(SKIPPED, false)) {
            notify(c, r, false);
        }
    }

    /** The startup check can finish on the splash screen or while Twitch is in the background. */
    private static void showStartupOffer() {
        Release r = startupOffer;
        Activity host = startupHost.get();
        if (r == null || host == null || host.isFinishing() || host.isDestroyed() || host.isInPictureInPictureMode()) return;
        startupOffer = null;
        SharedPreferences state = prefs(host);
        if (!UpdateCheckSource.STARTUP.offersDialog(Toggles.on(Toggles.UPDATE_CHECK), Toggles.on(Toggles.UPDATE_AUTO_DOWNLOAD)) || pending(host)
                || System.currentTimeMillis() < state.getLong(KEY_LATER, 0) || !r.sha256.equals(state.getString("hash", ""))) return;
        new AlertDialog.Builder(host)
                .setTitle(Strings.updateTitle(r.version))
                .setMessage(Html.fromHtml(r.notes, Html.FROM_HTML_MODE_LEGACY))
                .setPositiveButton(Strings.updateNow(), (d, which) -> host.startActivity(new Intent(host, UpdateActivity.class)))
                .setNegativeButton(Strings.later(), (d, which) -> state.edit()
                        .putLong(KEY_LATER, System.currentTimeMillis() + 24 * 60 * 60 * 1000L).apply())
                .show();
    }

    private static void notify(Context c, Release r, boolean ready) {
        String key = r.sha256 + (ready ? ":ready" : ":available");
        if (key.equals(prefs(c).getString(KEY_NOTIFIED, null))) return;
        try {
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, title(), NotificationManager.IMPORTANCE_DEFAULT));
            if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) return;
            Intent open = new Intent(c, UpdateActivity.class);
            if (ready) open.setAction(UpdateActivity.INSTALL_READY).setData(Uri.fromParts("retwitch-update", r.sha256, null));
            PendingIntent tap = PendingIntent.getActivity(c, NOTIFICATION_ID, open,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            manager.notify(NOTIFICATION_ID, new Notification.Builder(c, CHANNEL)
                    .setSmallIcon(AppContext.notificationIcon(c, android.R.drawable.stat_sys_download_done))
                    .setContentTitle(Strings.updateTitle(r.version)).setContentText(ready ? Strings.pick("Нажмите, чтобы установить", "Tap to install")
                            : Strings.pick("Доступна новая версия", "A new version is available"))
                    .setContentIntent(tap).setAutoCancel(true).build());
            prefs(c).edit().putString(KEY_NOTIFIED, key).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "notification failed", e);
            CrashReporter.report(TAG, "notification failed", e);
        }
    }

    private static void queue(Context c, Release r, boolean unmetered) {
        if (r == null || ready(c, r)) return;
        String id = java.util.UUID.randomUUID().toString();
        SharedPreferences p = prefs(c);
        p.edit().putString(TRANSFER, id).remove("retries").putBoolean("unmetered", unmetered).remove(FAILED).remove(SKIPPED).apply();
        try {
            UpdateDownloadJob.enqueue(c, id, unmetered);
            c.getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);
        } catch (RuntimeException e) {
            Log.w(TAG, "queue failed", e);
            CrashReporter.report(TAG, "queue failed", e);
            p.edit().remove(TRANSFER).putBoolean(FAILED, true).apply();
        }
        refresh();
    }

    /** A short background outage should not need a tap. Keep the partial file between bounded system retries. */
    static boolean retryAutomatically(Context c, String id) {
        if (requested(c, id) == null || !prefs(c).getBoolean("unmetered", false)) return false;
        int tries = prefs(c).getInt("retries", 0);
        if (tries >= 2) return false;
        prefs(c).edit().putInt("retries", tries + 1).apply();
        refresh();
        return true;
    }

    static void finished(Context c, String id, boolean verified) {
        Release r = requested(c, id);
        if (r == null) return;
        boolean ok = ready(c, r) || verified && file(c, r, true).renameTo(file(c, r, false));
        prefs(c).edit().remove(TRANSFER).putBoolean(FAILED, !ok).apply();
        if (ok) notify(c, r, true);
        refresh();
    }

    private static void cancel(Context c, Release r) {
        prefs(c).edit().remove(TRANSFER).putBoolean(SKIPPED, true).remove(FAILED).apply();
        UpdateDownloadJob.cancel(c);
        file(c, r, true).delete();
        refresh();
    }

    static void autoChanged(Context c) {
        schedule(c);
        Release r = stored(c);
        if (Toggles.on(Toggles.UPDATE_AUTO_DOWNLOAD)) {
            if (r != null && !pending(c)) queue(c, r, true);
            if (r == null) checkNow(c, UpdateCheckSource.BACKGROUND);
        } else if (r != null && pending(c) && prefs(c).getBoolean("unmetered", false)) {
            cancel(c, r);
        }
    }

    static HttpURLConnection mirror(Release r, UpdateApk.Source source, long offset) throws IOException {
        return connect(SvagaReleases.download(r.version), offset);
    }

    static String title() { return Strings.pick("Обновления мода", "Mod updates"); }
    private static String readyText() { return Strings.pick("Готово к установке", "Ready to install"); }

    static String homeSubtitle(Context c, String fallback) {
        return stored(c) == null ? fallback : summary(c);
    }

    static String summary(Context c) {
        Release r = stored(c);
        if (r == null) return Strings.pickf("Установлена версия %s", "Installed version %s", BuildInfo.VERSION_NAME);
        return Strings.updateTitle(r.version) + " · " + (ready(c, r) ? readyText() : pending(c)
                ? Strings.pick("Загрузка", "Downloading") : Strings.pick("Доступно", "Available"));
    }

    static void refresh() {
        SettingsScreen s = screen.get();
        if (s != null) s.refreshIfVisible();
    }

    static void page(SettingsScreen s) {
        Context c = s.context;
        if (!s.searching()) screen = new WeakReference<>(s);
        Release r = stored(c);
        s.section(summary(c));
        if (r != null) {
            if (ready(c, r)) {
                s.action(Strings.pick("Установить обновление", "Install update"), readyText(), () -> installReady(c, r));
            } else if (pending(c)) {
                boolean unmetered = prefs(c).getBoolean("unmetered", false);
                s.progress(Strings.updateTitle(r.version), () -> UpdateDownloadJob.status(unmetered),
                        () -> (int) (100 * file(c, r, true).length() / r.size), () -> "", null, () -> cancel(c, r));
                if (unmetered && !UpdateDownloadJob.active()) {
                    s.action(Strings.pick("Скачать через любую сеть", "Download on any network"), null, () -> queue(c, r, false));
                }
            } else {
                s.action(prefs(c).getBoolean(FAILED, false) ? Strings.pick("Повторить загрузку", "Retry download")
                                : Strings.pick("Скачать обновление", "Download update"),
                        android.text.format.Formatter.formatFileSize(c, r.size), () -> queue(c, r, false));
            }
            if (!r.notes.isEmpty()) s.action(Strings.changelogTitle(), r.version, () -> new AlertDialog.Builder(c)
                    .setTitle(Strings.updateTitle(r.version)).setMessage(Html.fromHtml(r.notes, Html.FROM_HTML_MODE_LEGACY))
                    .setPositiveButton(android.R.string.ok, null).show());
        }
        s.action(checking ? Strings.pick("Проверяем обновления...", "Checking for updates...")
                : Strings.pick("Проверить обновления сейчас", "Check for updates now"), null, () -> checkNow(c, UpdateCheckSource.MANUAL));
        s.section(Strings.pick("Автоматические обновления", "Automatic updates"));
        s.toggle(Toggles.UPDATE_CHECK);
        s.toggle(Toggles.UPDATE_NOTIFY);
        s.toggle(Toggles.UPDATE_AUTO_DOWNLOAD);
        NotificationManager notifications = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL);
        boolean appNotifications = notifications.areNotificationsEnabled();
        if (!appNotifications || channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
            s.action(Strings.pick("Разрешить уведомления Android", "Allow Android notifications"),
                    Strings.pick("Сейчас уведомления выключены. Готовое обновление можно установить здесь.",
                            "Notifications are off. You can install a downloaded update here."), () -> {
                        Intent intent = new Intent(appNotifications ? Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS : Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName());
                        if (appNotifications) intent.putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL);
                        c.startActivity(intent);
                    });
        }
        if (backgroundChecks()) {
            s.markNew("0.5.32-beta").choice(Strings.pick("Как часто проверять", "How often to check"),
                    new String[]{Strings.pick("Раз в 30 минут", "Every 30 minutes"), Strings.pick("Раз в час", "Every hour"),
                            Strings.pick("Раз в 3 часа", "Every 3 hours"), Strings.pick("Раз в 6 часов", "Every 6 hours"),
                            Strings.pick("Дважды в день", "Twice a day"), Strings.pick("Раз в день", "Once a day")},
                    intervalIndex(c), false, i -> setIntervalIndex(c, i));
        }
        s.external(Strings.pick("Релизы на GitHub", "GitHub releases"), SvagaReleases.REPO,
                () -> SettingsHook.openLink(c, SvagaReleases.HOME + "/releases"));
    }

    static void installFromNotification(Activity activity, String expectedHash) {
        try {
            Release r = stored(activity);
            if (r != null && r.sha256.equals(expectedHash)) installReady(activity, r);
        } catch (RuntimeException e) {
            CrashReporter.report(TAG, "open ready update", e);
            Toast.makeText(activity, Strings.updateFailed(), Toast.LENGTH_SHORT).show();
        }
    }

    private static void installReady(Context c, Release r) {
        Activity a = SettingsBackup.activity(c);
        if (a == null || !ready(c, r)) { refresh(); return; }
        if (a.getPackageManager().canRequestPackageInstalls()) openInstaller(a, file(c, r, false));
        else {
            permissionHost = new WeakReference<>(a);
            permissionFor = r.sha256;
            Toast.makeText(a, Strings.updateAllowInstall(), Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
        }
    }

    /** Twitch's FileProvider exports external storage as "shared"; its class is obfuscated, so the URI is built here. */
    static Uri sharedUri(Context context, File file) throws IOException {
        String root = Environment.getExternalStorageDirectory().getCanonicalPath();
        Uri.Builder uri = new Uri.Builder().scheme("content")
                .authority(context.getPackageName() + ".fileprovider").appendPath("shared");
        for (String part : file.getCanonicalPath().substring(root.length() + 1).split("/")) {
            uri.appendPath(part);
        }
        return uri.build();
    }

    private static void openInstaller(Activity activity, File file) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(new Uri.Builder().scheme("content").authority(activity.getPackageName() + ".provider")
                            .appendPath("debug").appendPath("retwitch-updates").appendPath(file.getName()).build(), APK_MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            Log.w(TAG, "installer failed", e);
            CrashReporter.report(TAG, "installer failed", e);
            Toast.makeText(activity, Strings.updateFailed(), Toast.LENGTH_LONG).show();
        }
    }
}
