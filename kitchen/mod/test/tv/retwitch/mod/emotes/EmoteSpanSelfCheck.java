package tv.retwitch.mod.emotes;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.style.ClickableSpan;
import android.text.style.ImageSpan;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Run from local Android instrumentation on the main thread in a fresh process with 7TV and modifiers enabled. */
public final class EmoteSpanSelfCheck {
    private static final String ROOM = "fixture-room", OWNER = "fixture-owner", SET = "fixture-set";

    // Match the native chat drawable's URL and type fields. Twitch has not loaded its image yet.
    public static final class Placeholder extends ColorDrawable {
        public enum Kind { Emote }
        public String url = "https://example.invalid/fixture/2.0";
        public Kind kind = Kind.Emote;
    }

    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> cache(String type, String name) throws Exception {
        Field field = Class.forName("tv.retwitch.mod.emotes." + type).getDeclaredField(name);
        field.setAccessible(true);
        return (Map<String, V>) field.get(null);
    }

    private static Spanned inject(Spanned text, String sender) throws Exception {
        Method method = EmoteChatHook.class.getDeclaredMethod("buildInjected", Spanned.class, String.class, String.class);
        method.setAccessible(true);
        return (Spanned) method.invoke(null, text, ROOM, sender);
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    public static void main(String[] args) throws Exception {
        Map<String, Object> channels = cache("EmoteCache", "channelCache");
        Map<String, Drawable> images = cache("EmoteImageCache", "cache");
        Map<String, Boolean> pending = cache("EmoteImageCache", "pending");
        Map<String, Map<String, Emote>> sets = cache("SevenTvPersonal", "SETS");
        Map<String, Set<String>> owners = cache("SevenTvPersonal", "USER_SETS");
        Constructor<?> ctor = Class.forName("tv.retwitch.mod.emotes.EmoteCache$ProviderSets")
                .getDeclaredConstructor(Map.class, Map.class, Map.class, long.class, boolean.class);
        ctor.setAccessible(true);
        Placeholder nativeImage = new Placeholder();
        ColorDrawable ready = new ColorDrawable(Color.BLUE);
        ready.setBounds(0, 0, 28, 28);
        Map<String, Emote> channel = new HashMap<>();
        channel.put("Base", new Emote("Base", "fixture:room", EmoteSource.SEVENTV, false));
        channel.put("Hat", new Emote("Hat", "fixture:hat", EmoteSource.SEVENTV, false, true));
        channels.put(ROOM, ctor.newInstance(Collections.emptyMap(), Collections.emptyMap(), channel, 0L, false));
        try {
            images.put("fixture:room", ready);
            images.put("fixture:hat", ready);
            ColorDrawable own = new ColorDrawable(Color.RED);
            own.setBounds(0, 0, 28, 28);
            images.put("fixture:owner", own);
            SpannableString nativeText = new SpannableString("w! Kappa Hat");
            ClickableSpan click = new ClickableSpan() { public void onClick(View v) {} };
            nativeText.setSpan(new ImageSpan(nativeImage), 3, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            nativeText.setSpan(click, 3, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            pending.put(nativeImage.url, true);
            check(inject(nativeText, null) == null, "removed the unbound Twitch placeholder");
            images.put(nativeImage.url, ready);
            Spanned stacked = inject(nativeText, null);
            check(stacked.getSpanStart(click) == 3 && stacked.getSpans(0, 12, ImageSpan.class).length == 1,
                    "lost native click or overlay");
            check(stacked.getSpans(3, 8, ImageSpan.class)[0].getDrawable().getBounds().width() == 84,
                    "used the empty placeholder as a base");

            Spanned before = inject(new SpannedString("Base Hat"), null);
            check(before.getSpans(0, 8, ImageSpan.class).length == 1, "overlay did not stack");
            channel.put("Hat", new Emote("Hat", "fixture:hat", EmoteSource.SEVENTV, false));
            Spanned split = inject(before, null);
            check(split.getSpans(0, 8, ImageSpan.class).length == 2 && inject(split, null) == null,
                    "former overlay still hidden or unstable");

            sets.put(SET, Collections.singletonMap("Base", new Emote("Base", "fixture:owner", EmoteSource.SEVENTV, false)));
            owners.put(OWNER, Collections.singleton(SET));
            Spanned personal = inject(new SpannedString("/me Base"), OWNER);
            check(personal.getSpans(4, 8, ImageSpan.class)[0].getDrawable() == own, "wrong initial owner");
            check(inject(personal, null) == null, "refresh lost the personal emote");
        } finally {
            channels.remove(ROOM);
            sets.remove(SET);
            owners.remove(OWNER);
            pending.remove(nativeImage.url);
            for (String url : new String[]{"fixture:room", "fixture:hat", "fixture:owner", nativeImage.url}) images.remove(url);
        }
        System.out.println("EmoteSpanSelfCheck OK");
    }
}
