package tv.retwitch.mod;

import android.app.Activity;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import java.lang.ref.WeakReference;

/** Twitch's own media session follows its native player even when another app takes audio focus in PiP. */
public final class PipPlayback {
    public interface Actions {
        void retwitchShowPipPlaying(boolean playing);
    }

    private static WeakReference<Actions> owner = new WeakReference<>(null);
    private static WeakReference<Activity> host = new WeakReference<>(null);
    private static Session session;
    private static boolean shownPlaying, hidden;

    private PipPlayback() { }

    public static void bind(MediaSession nativeSession, String tag) {
        try {
            // The native viewer's tag is "Twitch". RN feed previews publish "TwitchMediaSession" separately.
            if (!"Twitch".equals(tag)) return;
            MediaController next = nativeSession.getController();
            Handler main = new Handler(Looper.getMainLooper());
            main.post(() -> {
                try {
                    if (session != null) session.controller.unregisterCallback(session);
                    Session listener = new Session(next);
                    session = listener;
                    next.registerCallback(listener, main);
                    listener.onPlaybackStateChanged(next.getPlaybackState());
                } catch (Throwable t) {
                    CrashReporter.report("RTPipPlayback", "observe native media session", t);
                }
            });
        } catch (Throwable t) {
            CrashReporter.report("RTPipPlayback", "bind native media session", t);
        }
    }

    public static boolean actions(Actions actions, Activity activity, boolean playing, boolean suppress) {
        try {
            if (owner.get() != actions) owner = new WeakReference<>(actions);
            if (host.get() != activity) host = new WeakReference<>(activity);
            hidden = suppress;
            shownPlaying = canUpdate(activity) ? playingForState(session.state, playing) : playing;
            return shownPlaying;
        } catch (Throwable t) {
            CrashReporter.report("RTPipPlayback", "read native PiP state", t);
            return playing;
        }
    }

    private static boolean canUpdate(Activity activity) {
        return !hidden && session != null && activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && activity.isInPictureInPictureMode() && Toggles.on(Toggles.PIP_PLAYBACK_STATE);
    }

    static boolean playingForState(int state, boolean fallback) {
        if (state == PlaybackState.STATE_PAUSED) return false;
        if (state == PlaybackState.STATE_PLAYING) return true;
        return fallback;
    }

    private static final class Session extends MediaController.Callback {
        final MediaController controller;
        int state = PlaybackState.STATE_NONE;

        Session(MediaController controller) { this.controller = controller; }

        @Override public void onPlaybackStateChanged(PlaybackState playback) {
            try {
                if (session != this) return;
                state = playback == null ? PlaybackState.STATE_NONE : playback.getState();
                Actions actions = owner.get();
                boolean desired = playingForState(state, shownPlaying);
                if (actions != null && desired != shownPlaying && canUpdate(host.get())) {
                    // Rebuild the native actions, including Twitch's own PendingIntent, seek buttons and Replay.
                    actions.retwitchShowPipPlaying(desired);
                }
            } catch (Throwable t) {
                CrashReporter.report("RTPipPlayback", "refresh native PiP actions", t);
            }
        }

        @Override public void onSessionDestroyed() {
            if (session == this) session = null;
        }
    }
}
