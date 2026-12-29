package tv.retwitch.mod;

import android.util.Log;

import tv.retwitch.mod.ads.VaftLog;

/**
 * Keeps channels in Twitch's native theatre: 31.x routes live channels into a
 * React Native theatre where none of the mod's native hooks (chat emotes and
 * badges, player buttons, usher proxy/VAFT) run. {@code ClassicTheatrePatch}
 * passes every returned {@code RNTheatreRouteDecision} through {@link #route}; turning a
 * {@code Route} answer into a refusal makes Twitch fall back to the native
 * theatre. No way back to the RN theatre: none of the mod's patches reach it.
 */
public final class RnTheatreHook {

    private static final String TAG = "RTRnTheatre";

    private RnTheatreHook() {
    }

    /**
     * Injected at each return of {@code rnTheatreRouteDecision(...)}. Never throws.
     * Callers only compare with {@code Route}; the refusal is named
     * {@code RefuseUltralightOff} in 31.8.0 and {@code RefuseUltralightUnsupported} in 31.9.0.
     */
    public static Object route(Object decision) {
        Object result = decision;
        try {
            if (decision instanceof Enum) {
                String from = ((Enum<?>) decision).name();
                if ("Route".equals(from)) {
                    result = null;
                    for (Object c : ((Enum<?>) decision).getDeclaringClass().getEnumConstants()) {
                        if (((Enum<?>) c).name().startsWith("RefuseUltralight")) {
                            result = c;
                            break;
                        }
                    }
                    if (result == null) throw new IllegalStateException("no RefuseUltralight* constant");
                }
                String to = ((Enum<?>) result).name();
                Log.i(TAG, "route " + from + " -> " + to);
                VaftLog.log("theatre route " + from + " -> " + to);
            }
        } catch (Throwable t) {
            Log.w(TAG, "route failed, keeping Twitch's decision", t);
            CrashReporter.report(TAG, "route failed, keeping Twitch's decision", t);
            result = decision;
        }
        return result;
    }
}
