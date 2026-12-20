package tv.retwitch.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Shows the current room's chat restrictions beside the input while its banner is hidden. */
public final class ChatModeIndicator {
    private static final int BUTTON_TAG = 0x7e70ee12;
    private static final Map<String, String> MODES = Collections.synchronizedMap(new LinkedHashMap<String, String>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> eldest) { return size() > 32; }
    });
    private static volatile WeakReference<View> visibleInput = new WeakReference<>(null);

    private ChatModeIndicator() { }

    /** Twitch's display-type resolver receives its committed ChatRestrictionsState, including the channel. */
    public static void onState(Object state) {
        try {
            boolean first = Toggles.on(Toggles.FIRST_MESSAGE);
            boolean mode = Toggles.on(Toggles.HIDE_CHAT_RESTRICTIONS) && Toggles.on(Toggles.CHAT_MODE_INDICATOR);
            if (state == null) return;
            Object channel = get(state, "getChannelInfo");
            if (channel == null) return;
            Object id = get(channel, "getTuid");
            if (id == null) return;
            String room = id.toString();
            if (first) FirstMessageHighlight.eligibility(room, Boolean.TRUE.equals(get(state, "isFirstTimeChatter")));
            // The input can opt in after the last room update. Keep its current modes even while the icon is off.
            ArrayList<String> labels = new ArrayList<>();
            if (Boolean.TRUE.equals(get(state, "getFollowRequired"))) labels.add(Strings.pick("Только для фолловеров", "Followers only"));
            if (Boolean.TRUE.equals(get(state, "getSubscriptionRequired"))) labels.add(Strings.pick("Только для платных подписчиков", "Subscribers only"));
            if (Boolean.TRUE.equals(get(state, "getEmoteOnly"))) labels.add(Strings.pick("Только эмоуты", "Emotes only"));
            int slow = ((Number) get(state, "getSlowModeDuration")).intValue();
            if (slow > 0) labels.add(Strings.pickf("Медленный режим: %d с", "Slow mode: %d s", slow));
            String text = String.join("\n", labels);
            String previous = MODES.put(room, text);
            if (mode && !text.equals(previous)) {
                View input = visibleInput.get();
                if (input != null) input.post(input::requestLayout);
            }
        } catch (Throwable t) {
            CrashReporter.report("RTChatMode", "read chat restrictions", t);
        }
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    static String currentModes(String room) {
        return room == null ? null : MODES.get(room);
    }

    static void apply(Activity activity, View slot, boolean enabled) {
        if (!(slot.getParent() instanceof ViewGroup)) return;
        ViewGroup host = (ViewGroup) slot.getParent();
        ImageButton button = (ImageButton) host.getTag(BUTTON_TAG);
        if (!enabled && button == null) return;
        String room = ChannelTracker.getCurrentChannelId();
        String text = enabled ? currentModes(room) : null;
        if (enabled && host.isShown() && visibleInput.get() != host) visibleInput = new WeakReference<>(host);
        if (enabled && text == null) {
            TextView label = slot.findViewById(UiHider.id(activity, "chat_restrictions_label_text"));
            if (label != null && visibleInside(label, slot)) text = label.getText().toString();
        }
        if (TextUtils.isEmpty(text)) {
            if (button != null) {
                if (button.getParent() instanceof ViewGroup) ((ViewGroup) button.getParent()).removeView(button);
                host.setTag(BUTTON_TAG, null);
            }
            return;
        }
        if (button == null) {
            TextView field = host.findViewById(UiHider.id(activity, "message_input"));
            if (field == null || !(field.getParent() instanceof LinearLayout)) return;
            LinearLayout input = (LinearLayout) field.getParent();
            button = new ImageButton(activity);
            float density = activity.getResources().getDisplayMetrics().density;
            int pad = Math.round(8 * density);
            button.setPadding(pad, pad, pad, pad);
            button.setImageResource(UiHider.res(activity, "info", "drawable"));
            button.setColorFilter(field.getCurrentHintTextColor());
            TypedValue ripple = new TypedValue();
            if (activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
                button.setBackgroundResource(ripple.resourceId);
            }
            button.setOnClickListener(v -> {
                try {
                    new AlertDialog.Builder(activity).setMessage(v.getContentDescription())
                            .setPositiveButton(android.R.string.ok, null).show();
                } catch (Throwable t) {
                    CrashReporter.report("RTChatMode", "show chat modes", t);
                }
            });
            input.addView(button, input.indexOfChild(field) + 1,
                    new LinearLayout.LayoutParams(Math.round(40 * density), ViewGroup.LayoutParams.MATCH_PARENT));
            host.setTag(BUTTON_TAG, button);
        }
        if (!text.equals(button.getTag())) {
            button.setTag(text);
            button.setContentDescription(Strings.pickf("Режим чата: %s", "Chat mode: %s", text));
        }
    }

    private static boolean visibleInside(View view, View slot) {
        while (view != slot) {
            if (view.getVisibility() != View.VISIBLE || !(view.getParent() instanceof View)) return false;
            view = (View) view.getParent();
        }
        return true;
    }
}
