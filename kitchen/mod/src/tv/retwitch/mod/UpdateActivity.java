package tv.retwitch.mod;

import android.app.Activity;
import android.os.Bundle;

/** A notification opens the same update controls as About, including when Twitch was closed. */
public final class UpdateActivity extends Activity {
    static final String INSTALL_READY = "tv.retwitch.mod.INSTALL_READY_UPDATE";
    private String installHash;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null && INSTALL_READY.equals(getIntent().getAction()) && getIntent().getData() != null) {
            installHash = getIntent().getData().getSchemeSpecificPart();
        }
        SettingsScreen.show(this, ModUpdate.title(), ModUpdate::page, false, this::finish);
    }
    @Override protected void onPostResume() {
        super.onPostResume();
        if (installHash != null) {
            String hash = installHash;
            installHash = null;
            ModUpdate.installFromNotification(this, hash);
        }
    }
}
