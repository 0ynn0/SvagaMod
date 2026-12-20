package tv.retwitch.mod;

public final class MiniPlayerSizeSelfCheck {
    public static void main(String[] args) {
        assert MiniPlayerSize.savedWidth(540, 1080) == 500;
        assert MiniPlayerSize.savedWidth(0, 1080) == 0;
        assert MiniPlayerSize.savedWidth(540, 0) == 0;
        assert MiniPlayerSize.savedWidth(1081, 1080) == 0;
        int[] size = MiniPlayerSize.fit(700, 400, 225, 320, 1056, 2000);
        assert size[0] == 700 && size[1] == 394;
        size = MiniPlayerSize.fit(200, 400, 225, 320, 1056, 2000);
        assert size[0] == 320 && size[1] == 180;
        size = MiniPlayerSize.fit(Integer.MAX_VALUE, 400, 225, 320, 1056, 2000);
        assert size[0] == 1056 && size[1] == 594;
        size = MiniPlayerSize.fit(900, 225, 400, 200, 1056, 900);
        assert size[0] == 506 && size[1] == 900;
        assert MiniPlayerSize.fit(700, 225, 400, 600, 1056, 900) == null;
        assert MiniPlayerSize.fit(700, 0, 400, 200, 1056, 900) == null;
        assert MiniPlayerSize.fit(700, 225, 400, 200, 100, 900) == null;
        assert PlayerSettings.miniWidthPermille() == 0;
        assert SettingsBackup.fileAllowed("retwitch_player_settings");
        assert "i".equals(SettingsBackup.tag(500));
        System.out.println("Mini player size: normalization, aspect, bounds and backup OK");
    }
}
