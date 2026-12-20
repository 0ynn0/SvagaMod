package tv.retwitch.mod.emotes;

import java.util.HashMap;
import java.util.Map;

/** JVM self-check: compile with the mod sources, run with -ea and android.jar on the classpath.
 * Only the nested lookup-only scanner is loaded; no Android runtime or network is needed.
 * Real TextView span replacement/animation still needs an Android instrumentation check.
 */
public final class EmoteCompositionSelfCheck {
    public static void main(String[] args) {
        assert EmoteChatHook.TrailingGroup.reservedModifier("w!", true);
        assert EmoteChatHook.TrailingGroup.reservedModifier("ffzW", true);
        assert !EmoteChatHook.TrailingGroup.reservedModifier("w!", false);
        assert ModifiedEmoteDrawable.boxWidth(200, 28, EmoteModifiers.WIDE) == 84;
        assert ModifiedEmoteDrawable.boxWidth(50, 28, EmoteModifiers.ROTATE_LEFT) == 28;
        assert ModifiedEmoteDrawable.boxWidth(50, 28, EmoteModifiers.ROTATE_RIGHT | EmoteModifiers.WIDE) == 28;
        assert ModifiedEmoteDrawable.boxWidth(50, 28, 0) == 50;
        Map<String, Emote> set = new HashMap<>();
        set.put("SnowTime", emote("SnowTime", true));
        set.put("Sleep", emote("Sleep", true));
        set.put("ffzW", emote("ffzW", true));
        assert scan("mauCat w! ffzW", set, true, (s, e) -> true).overlays.isEmpty();
        set.put("w!", emote("w!", true)); // Prefix is also a real emote.
        String text = "mauCat w! SnowTime ffzX Sleep ffzY";
        EmoteChatHook.TrailingGroup group = scan(text, set, true, (s, e) -> true);
        assert group.end == text.length();
        assert group.overlays.size() == 2;
        assert group.flags.get(0) == 0;
        assert group.flags.get(1) == (EmoteModifiers.WIDE | EmoteModifiers.FLIP_X);
        assert group.flags.get(2) == EmoteModifiers.FLIP_Y;

        assert scan("mauCat z! SnowTime", set, true, (s, e) -> true).zeroSpace();
        group = scan("mauCat ffzW SnowTime", set, true, (s, e) -> true);
        assert group.flags.get(0) == EmoteModifiers.WIDE && group.flags.get(1) == 0;
        group = scan("mauCat w! SnowTime", set, false, (s, e) -> true);
        assert group.overlays.size() == 2 && group.flags.get(1) == 0;
        group = scan("mauCat w! unknown SnowTime", set, true, (s, e) -> true);
        assert group.end == 6 && group.overlays.isEmpty();
        group = scan("mauCat SnowTime plain Sleep", set, true, (s, e) -> true);
        assert group.end == 15 && group.overlays.size() == 1;
        // A native image/link boundary cannot be crossed, including through a prefix.
        group = scan(text, set, true, (s, e) -> s < 9);
        assert group.end == 6 && group.overlays.isEmpty();
        group = scan(text, set, true, (s, e) -> s != 6 + 1);
        assert group.end == 6;

        set.put("Sleep", emote("Sleep", false));
        group = scan(text, set, true, (s, e) -> true);
        assert group.overlays.size() == 1 && group.end == text.indexOf(" Sleep");
        assert !group.sameLayers(scan("mauCat SnowTime", set, true, (s, e) -> true));
        set.put("Sleep", emote("Sleep", true));
        set.remove("SnowTime");
        assert scan(text, set, true, (s, e) -> true).end == 6;
        set.put("SnowTime", emote("SnowTime", true));
        group = scan(text, set, true, (s, e) -> true);
        for (int i = 0; i < 10; i++) {
            EmoteChatHook.TrailingGroup again = scan(text, set, true, (s, e) -> true);
            assert again.end == group.end && again.sameLayers(group);
            assert again.overlays.equals(group.overlays);
        }
        // No drawable/image-cache lookup participates: missing images cannot split a known group.
        System.out.println("EmoteCompositionSelfCheck OK");
    }

    private static EmoteChatHook.TrailingGroup scan(String text, Map<String, Emote> set,
            boolean modifiers, EmoteChatHook.TrailingGroup.Boundary boundary) {
        return new EmoteChatHook.TrailingGroup(text, 6, modifiers, set::get, boundary);
    }

    private static Emote emote(String code, boolean zeroWidth) {
        return new Emote(code, "https://example.invalid/" + code, EmoteSource.BTTV, false, zeroWidth);
    }
}
