package tv.retwitch.mod;

enum UpdateCheckSource {
    STARTUP, BACKGROUND, MANUAL;

    boolean offersDialog(boolean startupEnabled, boolean autoDownload) {
        return this == STARTUP && startupEnabled && !autoDownload;
    }

    boolean notifiesAvailable(boolean notificationsEnabled) {
        return this != MANUAL && notificationsEnabled;
    }
}
