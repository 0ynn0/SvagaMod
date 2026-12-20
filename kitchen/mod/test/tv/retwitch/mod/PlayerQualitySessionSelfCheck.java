package tv.retwitch.mod;

/** Run with -ea, compiling with PlayerQualitySession.java. No Android classes needed. */
public final class PlayerQualitySessionSelfCheck {
    public static void main(String[] args) {
        PlayerQualitySession session = new PlayerQualitySession();
        session.opened("auto");
        assert !session.apply("720p60");
        Object a = new Object(), b = new Object();
        session.theatre(a);
        assert !session.tracksMenu(0);
        assert session.tracksMenu(-1);
        session.opened("1080p");
        assert !session.apply("1080p"); // changed something else
        session.opened("1080p"); // cancelled, no Apply
        session.opened("1080p");
        assert session.selected() == null;
        assert session.apply("720p60");
        session.theatre(a);
        assert "720p60".equals(session.selected());
        assert session.tracksMenu(0); // Wi-Fi Highest -> cellular Auto, same theatre
        session.opened("720p60");
        assert session.apply("auto");
        session.theatre(a);
        for (String invalid : new String[]{null, "", "audio_only", "auto"}) {
            session.opened("auto");
            assert !session.apply(invalid);
            assert "auto".equals(session.selected());
        }
        session.opened("auto");
        session.theatre(b);
        assert !session.tracksMenu(0);
        assert !session.apply("720p60");
        assert session.selected() == null;
        session.opened("1080p");
        assert session.apply("360p");
        session.theatre(null);
        session.theatre(b);
        assert session.selected() == null;
        Object player = new Object();
        session.enterPip(player, 360);
        assert !session.recoverAfterPip(player, 360, 1080); // never had HD
        session.enterPip(player, 1080);
        assert !session.recoverAfterPip(player, 1080, 0); // ABR may be playing 360p
        session.enterPip(player, 1080);
        assert !session.recoverAfterPip(player, 360, 0);
        session.enterPip(player, 1080);
        assert !session.recoverAfterPip(player, 0, 1080);
        session.enterPip(player, 1080);
        assert !session.recoverAfterPip(new Object(), 360, 1080);
        session.enterPip(player, 1080);
        session.theatre(a);
        assert !session.recoverAfterPip(player, 360, 1080);
        session.enterPip(player, 1080);
        assert session.recoverAfterPip(player, 360, 1080);
        assert !session.recoverAfterPip(player, 360, 1080); // duplicate exit
        session.enterPip(player, 1080); // new visit with HD restored
        assert !session.recoverAfterPip(player, 0, 0); // still loading on first check
        assert session.recoverAfterPip(player, 360, 1080);
        System.out.println("PlayerQualitySessionSelfCheck OK");
    }
}
