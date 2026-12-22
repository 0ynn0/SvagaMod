package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Map;

/** Device-local playback samples. Count only adjacent playing samples from the same theatre. */
final class PersonalStats {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable SAMPLE = PersonalStats::sample;
    private static final int PERIOD = 15000;
    private static long last;
    private static String previous;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("svaga_watch_time", Context.MODE_PRIVATE);
    }

    static void theatre(boolean open) {
        MAIN.removeCallbacks(SAMPLE);
        previous = null;
        if (open && AppContext.get() != null && prefs(AppContext.get()).getBoolean("enabled", false)) MAIN.post(SAMPLE);
    }

    private static void sample() {
        if (!PlayerHook.theatreOpen()) return;
        SharedPreferences p = prefs(AppContext.get());
        if (!p.getBoolean("enabled", false)) return;
        MAIN.postDelayed(SAMPLE, PERIOD);
        Object player = PlayerHook.currentPlayer();
        String channel = player != null && "PLAYING".equals(String.valueOf(PlayerStats.call(player,"getState")))
                ? ChannelTracker.theatreLogin() : null;
        long now = SystemClock.elapsedRealtime();
        if (channel != null && channel.equals(previous) && now > last && now-last < 2*PERIOD) {
            add(p,channel,now-last,today());
        }
        last = now;
        previous = channel;
    }

    static void add(SharedPreferences p, String channel, long ms, int day) {
        String key = "channel." + channel;
        p.edit().putLong(key,p.getLong(key,0)+ms).putLong("total",p.getLong("total",0)+ms)
                .putLong("today",(p.getInt("day",0)==day ? p.getLong("today",0) : 0)+ms)
                .putInt("day",day).apply();
    }

    private static int today() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR)*1000 + c.get(Calendar.DAY_OF_YEAR);
    }

    private static String time(long millis) {
        long minutes = millis/60000;
        if (minutes == 0 && millis > 0) return "< 1 мин";
        return (minutes >= 60 ? minutes/60+" ч " : "") + minutes%60+" мин";
    }

    static void show(SettingsScreen s) {
        SharedPreferences p = prefs(s.context);
        s.toggle("Считать время просмотра", "Только на этом устройстве, для всех аккаунтов",
                p.getBoolean("enabled",false), false, enabled -> {
                    p.edit().putBoolean("enabled",enabled).apply();
                    theatre(PlayerHook.theatreOpen());
                });
        if (s.searching()) return;
        s.section("Просмотр");
        s.action("Сегодня", time(p.getInt("day",0)==today() ? p.getLong("today",0) : 0),null);
        s.action("За всё время", time(p.getLong("total",0)),null);
        Map<String,?> entries = p.getAll();
        ArrayList<String> channels = new ArrayList<>();
        for (String key : entries.keySet()) if (key.startsWith("channel.")) channels.add(key);
        channels.sort((a,b) -> Long.compare((Long)entries.get(b),(Long)entries.get(a)));
        if (!channels.isEmpty()) s.section("Топ каналов");
        for (int i=0; i<Math.min(5,channels.size()); i++) {
            String key = channels.get(i);
            s.action(key.substring(8),time((Long)entries.get(key)),null);
        }
        s.hint("Примерное время воспроизведения у известных каналов. Паузы и загрузка не учитываются.");
        s.action("Обновить",null,() -> s.render(true));
        s.danger("Очистить статистику",null,() -> new AlertDialog.Builder(s.context)
                .setMessage("Удалить всю статистику просмотра на этом устройстве?")
                .setNegativeButton("Отмена",null).setPositiveButton("Очистить",(d,w) -> {
                    p.edit().clear().putBoolean("enabled",p.getBoolean("enabled",false)).apply();
                    theatre(PlayerHook.theatreOpen());
                    s.render(true);
                }).show());
    }
}
