package tv.retwitch.mod;

import android.util.Log;

/** Only Twitch's automatic focus-loss pause, never the player's general pause API. */
public final class AudioFocusPolicy {
    private AudioFocusPolicy() { }

    public static boolean ignoreLoss(int change) {
        try { return ignoreLoss(change, Toggles.on(Toggles.KEEP_PLAYING_ON_FOCUS_LOSS)); }
        catch (Throwable t) {
            Log.w("RTAudioFocus", "focus policy unavailable", t);
            CrashReporter.report("RTAudioFocus", "focus policy unavailable", t);
            return false;
        }
    }

    static boolean ignoreLoss(int change, boolean enabled) {
        return enabled && (change == -1 || change == -2);
    }
}
