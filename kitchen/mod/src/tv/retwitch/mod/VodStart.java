package tv.retwitch.mod;

import android.util.Log;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The VOD's broadcast and its owner's current stream already arrive in the same Twitch response. */
public final class VodStart {
    private static final String TAG = "RTVodStart";
    private static final Pattern STREAM = Pattern.compile("\\bStream\\(id=([0-9]+)[,)]");
    private static final String RECORDING_FIELD = "retwitchOngoingBroadcast";

    private VodStart() {
    }

    /** Called after Twitch maps its VideoFragment; the field is added by the same patch. */
    public static void noteModel(Object vod, Object fragment) {
        try {
            if (vod == null || fragment == null) return;
            Object broadcast = vod.getClass().getMethod("getBroadcastId").invoke(vod);
            boolean ongoing = broadcast instanceof Number
                    && sameBroadcast(((Number) broadcast).longValue(), fragment.toString());
            vod.getClass().getField(RECORDING_FIELD).setBoolean(vod, ongoing);
        } catch (Throwable t) {
            Log.w(TAG, "VOD broadcast check failed", t);
            CrashReporter.report(TAG, "VOD broadcast check failed", t);
        }
    }

    static boolean sameBroadcast(long broadcast, String fragment) {
        if (broadcast <= 0 || fragment == null) return false;
        Matcher stream = STREAM.matcher(fragment);
        return stream.find() && Long.toString(broadcast).equals(stream.group(1));
    }

    static int initialMillis(boolean enabled, boolean ongoing, Integer history, int requested) {
        // Twitch's deferred seek ignores 0; 1 ms still decodes the first frame, without a second seek/listener.
        return enabled && ongoing && history == null && requested == 0 ? 1 : requested;
    }

    static int manualMillis(boolean enabled, boolean ongoing, int requested, String trigger) {
        return enabled && ongoing && requested == 0 && ("SEEKBAR".equals(trigger) || "SEEK_MODAL".equals(trigger)) ? 1 : requested;
    }

    private static boolean ongoing(Object vod) throws ReflectiveOperationException {
        boolean current = vod.getClass().getField(RECORDING_FIELD).getBoolean(vod);
        Object status = vod.getClass().getMethod("getStatus").invoke(vod);
        return current || status instanceof String && "recording".equalsIgnoreCase((String) status);
    }

    /** A manual zero must not mean IVS's live edge, even when this VOD already has saved history. */
    public static int manualMillis(Object vod, int requested, Object trigger) {
        try {
            if (vod == null || requested != 0 || !Toggles.on(Toggles.VOD_START_BEGINNING)) return requested;
            String name = trigger instanceof Enum<?> ? ((Enum<?>) trigger).name() : null;
            if (!"SEEKBAR".equals(name) && !"SEEK_MODAL".equals(name)) return requested;
            int result = manualMillis(true, ongoing(vod), requested, name);
            if (result != requested) Log.i(TAG, "manual ongoing VOD starts at beginning: " + name);
            return result;
        } catch (Throwable t) {
            Log.w(TAG, "manual VOD position failed", t);
            CrashReporter.report(TAG, "manual VOD position failed", t);
            return requested;
        }
    }

    /** Filters the controller's resolved initial position; positive resume/timestamp offsets are untouched. */
    public static int initialMillis(Object vod, int requested) {
        try {
            if (vod == null || requested != 0 || !Toggles.on(Toggles.VOD_START_BEGINNING)) return requested;
            Object saved = vod.getClass().getMethod("getViewingHistoryPositionSec").invoke(vod);
            Integer history = saved instanceof Integer ? (Integer) saved : null;
            boolean ongoing = ongoing(vod);
            Log.d(TAG, "initial VOD: history " + history + ", ongoing " + ongoing);
            int result = initialMillis(true, ongoing, history, requested);
            if (result != requested) Log.i(TAG, "unwatched ongoing VOD starts at beginning");
            return result;
        } catch (Throwable t) {
            Log.w(TAG, "initial VOD position failed", t);
            CrashReporter.report(TAG, "initial VOD position failed", t);
            return requested;
        }
    }
}
