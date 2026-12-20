package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class ClipPlaybackQuality {
    private static final int OWNER = 0x7e701511;
    private static final Map<Object, Object> clips = Collections.synchronizedMap(new WeakHashMap<>());

    private ClipPlaybackQuality() { }

    public static boolean enabled() { return Toggles.on(Toggles.CLIP_QUALITY); }

    public static void clipLoaded(Object player) { clips.put(player, new Object()); }

    public static void otherLoaded(Object player) { clips.remove(player); }

    static boolean manages(Object player) { return clips.containsKey(player) && enabled(); }

    public static void bind(Object fragment, View root) {
        try {
            View page = root.findViewById(UiHider.id(root.getContext(), "portrait_clip_player_theatre_container"));
            if (page != null) page.setTag(OWNER, fragment);
        } catch (Throwable t) { CrashReporter.report("RTClipQuality", "bind clip page", t); }
    }

    private static Object playerFor(View button) {
        if (!(button.getParent() instanceof View)) return null;
        Object owner = ((View) button.getParent()).getTag(OWNER);
        return owner == null ? null : PlayerStats.call(owner, "retwitchClipPlayer");
    }

    static void setting(SettingsScreen screen) {
        ArrayList<Integer> values = new ArrayList<>();
        for (int height : PlayerSettings.QUALITY_HEIGHTS) values.add(height);
        int target = PlayerSettings.clipHeight();
        if (!values.contains(target)) values.add(target);
        String[] labels = java.util.Arrays.copyOf(Strings.qualityLabels(), values.size());
        if (values.size() > PlayerSettings.QUALITY_HEIGHTS.length) labels[labels.length - 1] = target + "p";
        screen.choice(Strings.pick("Разрешение клипов", "Clip resolution"), labels, values.indexOf(target), false,
                i -> PlayerSettings.setClipHeight(screen.context, values.get(i)));
    }

    static View button(Context c) {
        TextView button = new TextView(c);
        button.setGravity(Gravity.CENTER);
        button.setText("HD");
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setContentDescription(Toggles.CLIP_QUALITY.label());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB3222222);
        bg.setCornerRadius(100 * c.getResources().getDisplayMetrics().density);
        button.setBackground(bg);
        button.setOnClickListener(v -> {
            try {
                Object player = playerFor(v);
                Object load = clips.get(player);
                Object qs = load == null ? null : PlayerStats.call(player, "getQualities");
                Set<Integer> heights = new TreeSet<>(Collections.reverseOrder());
                if (qs instanceof Collection<?>) for (Object q : (Collection<?>) qs) {
                    Object h = PlayerStats.call(q, "getHeight");
                    if (h instanceof Number && ((Number) h).intValue() > 0) heights.add(((Number) h).intValue());
                }
                if (heights.isEmpty()) {
                    Toast.makeText(c, Strings.pick("Дождитесь загрузки клипа", "Wait for the clip to load"), Toast.LENGTH_SHORT).show();
                    return;
                }
                ArrayList<Integer> values = new ArrayList<>(heights);
                values.add(0, 0);
                String[] labels = new String[values.size()];
                labels[0] = Strings.pick("Авто", "Auto");
                for (int i = 1; i < labels.length; i++) labels[i] = values.get(i) + "p";
                int preferred = PlayerSettings.clipHeight();
                int selected = values.indexOf(preferred == -1 ? values.get(1) : preferred);
                if (selected < 0) {
                    Object current = PlayerStats.call(player, "getQuality");
                    Object actual = current == null ? null : PlayerStats.call(current, "getHeight");
                    if (actual instanceof Number) selected = values.indexOf(((Number) actual).intValue());
                }
                new AlertDialog.Builder(c).setTitle(Toggles.CLIP_QUALITY.label()).setSingleChoiceItems(labels,
                        selected, (d, i) -> {
                            d.dismiss();
                            if (playerFor(v) != player || clips.get(player) != load || !enabled()) return;
                            PlayerSettings.setClipHeight(c, values.get(i));
                            if (i == 0) {
                                try { player.getClass().getMethod("setAutoQualityMode", boolean.class).invoke(player, true); }
                                catch (Throwable t) { CrashReporter.report("RTClipQuality", "auto", t); }
                            } else PlayerHook.applyDefaultQuality(player);
                        }).setNegativeButton(Strings.cancel(), null).show();
            } catch (Throwable t) {
                CrashReporter.report("RTClipQuality", "show qualities", t);
            }
        });
        return button;
    }
}
