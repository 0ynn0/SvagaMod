package tv.retwitch.mod.emotes;

import java.util.Map;

/** JVM, -ea, real org.json before android.jar. An empty main roster must never replace a good one. */
public final class RteBadgeSelfCheck {
    public static void main(String[] args) {
        assert RteBadgeStore.retryMs(1) == 3000;
        assert RteBadgeStore.retryMs(2) == 6000;
        assert RteBadgeStore.retryMs(3) == 12000;
        assert RteBadgeStore.retryMs(6) == 96000;
        assert RteBadgeStore.retryMs(7) == 120000;
        assert RteBadgeStore.retryMs(8) == 120000;
        assert RteBadgeStore.retryMs(1000) == 120000;
        for (String invalid : new String[]{null, "", "{}", "[]", "bad", "[{}]", "[null]",
                "[{\"userId\":null,\"badgeUrl\":\"https://example.com/image\"}]",
                "[{\"userId\":\"42\",\"badgeUrl\":null}]"}) {
            assert RteBadgeStore.parse(invalid, false) == null;
        }
        assert RteBadgeStore.parse("[{\"userId\":\"abc\",\"badgeUrl\":\"https://example.com/image\"}]", false) == null;
        assert RteBadgeStore.parse("[{\"userId\":42,\"badgeUrl\":\"https://\"}]", false) == null;
        assert RteBadgeStore.parse("[]", true).isEmpty();
        assert RteBadgeStore.parse("[{}]", true) == null;
        Map<String, String> parsed = RteBadgeStore.parse("[{\"userId\":\"42\","
                + "\"badgeUrl\":\"https://example.com/image.webp?v=2\"},{}]", false);
        assert parsed.size() == 1;
        assert "https://example.com/image.webp?v=2".equals(parsed.get("42"));
        System.out.println("RteBadgeSelfCheck OK");
    }
}
