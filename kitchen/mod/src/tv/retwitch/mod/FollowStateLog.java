package tv.retwitch.mod;

/** Only the existing local chat diagnostic log; exception messages may contain request details. */
public final class FollowStateLog {
    private FollowStateLog() { }

    public static void onErrorDefault(Object fallback, Throwable error) {
        if (BanDiag.enabled() && fallback != null
                && "tv.twitch.android.models.FollowModelResponse".equals(fallback.getClass().getName())) {
            BanDiag.log("follow lookup: native fallback after " + errorType(error));
        }
    }

    public static void buttonError(Throwable error) {
        if (BanDiag.enabled()) BanDiag.log("follow button: lookup failed with " + errorType(error));
    }

    public static void chatResult(boolean follows) {
        if (BanDiag.enabled()) BanDiag.log("chat follow state: " + follows);
    }

    private static String errorType(Throwable error) {
        return error == null ? "unknown" : error.getClass().getSimpleName();
    }
}
