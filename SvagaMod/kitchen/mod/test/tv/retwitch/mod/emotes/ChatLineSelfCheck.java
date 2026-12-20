package tv.retwitch.mod.emotes;

import tv.retwitch.mod.DeletedMessagesHook;

/** JVM self-check for chat row logic: highlight terms, nick paint colours/geometry, deleted-line header. Build/run like ads/PlaylistSelfCheck. */
public final class ChatLineSelfCheck {

    public static void main(String[] args) {
        MentionHighlighter.Names names = new MentionHighlighter.Names("Test_42", "Тестер", "123");
        assert names.matchesToken("TEST_42") && names.matchesToken("тестер");
        assert names.inBody("test_42", "456");
        assert names.inBody("Привет, ТЕСТЕР!", "456");
        assert names.inBody("(@test_42)", null);
        assert names.inBody("x_test_42 test_42?", "456");
        assert !names.inBody("test_42", "123");
        assert !names.inBody("test_421 test_42_more onetest_42", "456");
        assert !names.inBody("супертестер тестеры", "456");
        assert !names.inBody("mail@test_42.com test_42@example.test https://twitch.tv/test_42", null);
        assert !new MentionHighlighter.Names("", "", "").inBody("hi", null);

        MentionHighlighter.AlertGate alerts = new MentionHighlighter.AlertGate();
        assert !alerts.accept("backlog", 10_000, 2999);
        assert !alerts.accept("backlog", 12_000, 4999); // Same row rebuilt after joining.
        assert alerts.accept("first", 12_000, 3000);
        assert !alerts.accept("burst", 12_699, 3699);
        assert alerts.accept("second", 12_700, 3700);
        assert !alerts.accept("second", 13_400, 4400); // Reply and mention on the same message.
        assert alerts.accept("Aa", 13_400, 4400);
        assert alerts.accept("BB", 14_100, 5100); // Same String.hashCode(), different ids.
        assert alerts.accept(null, 14_800, 5800);
        assert alerts.accept("", 15_500, 6500);
        for (int i = 0; i < 128; i++) assert alerts.accept("id" + i, 16_200 + 700L * i, 7200);
        assert !alerts.accept("id0", 120_000, 10_000);
        assert alerts.accept("id128", 120_000, 10_000);
        assert alerts.accept("id0", 120_701, 10_701);

        MentionHighlighter.Terms terms = new MentionHighlighter.Terms(" Kappa , @SomeOne,, привет ");
        assert terms.inBody("lol kappa!");
        assert terms.inBody("ПРИВЕТ всем");
        assert !terms.inBody("kappahd");
        assert !terms.inBody("xkappa");
        assert terms.byNick("12:00 someone: hi");
        assert !terms.byNick("other: @someone: hi");
        assert new MentionHighlighter.Terms("").isEmpty();
        assert new MentionHighlighter.Terms("a.b").inBody("x a.b y") && !new MentionHighlighter.Terms("a.b").inBody("axb");

        assert NickPaint.rgbaToArgb(0xFF0000FFL) == 0xFFFF0000;
        assert NickPaint.rgbaToArgb(-16776961L) == 0xFFFF0000; // same, as a signed int32
        assert NickPaint.rgbaToArgb(0x00FF0080L) == 0x8000FF00;
        float[] right = NickPaint.linearEnds(90, 100, 20);
        assert Math.abs(right[0]) < 0.01 && Math.abs(right[2] - 100) < 0.01 && Math.abs(right[1] - 10) < 0.01;
        float[] down = NickPaint.linearEnds(180, 100, 20);
        assert Math.abs(down[1]) < 0.01 && Math.abs(down[3] - 20) < 0.01;

        assert "hello".equals(DeletedMessagesHook.stripHeader("name: hello", "name: ").toString());
        assert "hello".equals(DeletedMessagesHook.stripHeader("⁧name: hello⁩", "name: ").toString());
        assert "hello".equals(DeletedMessagesHook.stripHeader("hello", "name: ").toString());
        assert "hello".equals(DeletedMessagesHook.stripHeader("hello", "").toString());
        assert "hi https://i.imgur.com/a.png".equals(DeletedMessagesHook.copyText("hi https://i.imgur.com/a.png\n\uFFFC"));
        assert "a b".equals(DeletedMessagesHook.copyText("a\uFFFC b"));
        assert "multi\nline".equals(DeletedMessagesHook.copyText("multi\nline"));
        assert ChatCosmetics.reformatName("Имя (login_1)", tv.retwitch.mod.ChatSettings.NAME_LOGIN).equals("login_1");
        assert ChatCosmetics.reformatName("Имя (login_1)", tv.retwitch.mod.ChatSettings.NAME_DISPLAY).equals("Имя");
        assert ChatCosmetics.reformatName("Имя (login_1)", tv.retwitch.mod.ChatSettings.NAME_BOTH) == null;
        assert ChatCosmetics.reformatName("plain", tv.retwitch.mod.ChatSettings.NAME_LOGIN) == null;
        assert ChatCosmetics.reformatName("名字 (a b)", tv.retwitch.mod.ChatSettings.NAME_LOGIN) == null;
        System.out.println("ChatLineSelfCheck OK");
    }
}
