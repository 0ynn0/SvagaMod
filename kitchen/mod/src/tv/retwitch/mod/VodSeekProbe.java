package tv.retwitch.mod;

import android.util.Log;

/** Diagnostic-only VOD presenter/IVS trace; disabled in normal builds. Filter logcat by RTVodProbe. */
public final class VodSeekProbe {

    private static final String TAG = "RTVodProbe";

    private VodSeekProbe() {
    }

    /** Presenter programmatic seek (resume/reload). */
    public static void seekTo(int positionMs) {
        Log.i(TAG, "presenter.seekTo pos=" + positionMs + "ms", new Throwable("caller"));
    }

    /**
     * Presenter seek executor. Every seek --
     * user seekbar/skip AND programmatic -- funnels through here carrying its
     * trigger. {@code trigger} is Twitch's obfuscated SeekTrigger enum; its
     * {@code toString()} is the constant name (UNSPECIFIED / SEEKBAR /
     * BACK_BUTTON / FORWARD_BUTTON / SEEK_MODAL).
     */
    public static void seekExec(int positionMs, Object trigger) {
        Log.i(TAG, "presenter.seekExec pos=" + positionMs + "ms trigger=" + trigger,
                new Throwable("caller"));
    }

    /** Presenter manifest reload. */
    public static void reload(Integer positionMs) {
        Log.i(TAG, "presenter.reload pos=" + positionMs, new Throwable("caller"));
    }

    /** Retained for older diagnostic patches. */
    public static void engineSeek(int positionMs) {
        engineSeek((long) positionMs);
    }

    public static void engineSeek(long positionMs) {
        Log.i(TAG, "ivs.seekTo pos=" + positionMs + "ms", new Throwable("caller"));
    }

    /** IVS source load, including a playlist reload. */
    public static void engineSetSource() {
        Log.i(TAG, "ivs.load (playlist (re)load)", new Throwable("caller"));
    }
}
