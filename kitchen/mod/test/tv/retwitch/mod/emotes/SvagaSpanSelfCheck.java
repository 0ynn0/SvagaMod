package tv.retwitch.mod.emotes;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.view.View;

import org.json.JSONObject;

import java.lang.reflect.Field;

import tv.retwitch.mod.ChannelTracker;
import tv.retwitch.mod.SvagaApi;

/** Run on an Android main thread in a fresh test application with default chat preferences. */
public final class SvagaSpanSelfCheck {
    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static void main(String[] args) throws Exception {
        for (String kind : new String[]{"linear", "radial", "conic"}) {
            JSONObject style = new JSONObject().put("name_gradient", kind+"-gradient(#ff000080 0%, #00ff00 63%, #0000ff 100%)");
            NickPaint paint = SvagaStyle.parse(style);
            assert paint.colors[0] == 0x80ff0000 && paint.positions[1] == .63f;
            android.graphics.Shader shader = paint.shader(0,0,180,25);
            if ("linear".equals(kind)) assert shader instanceof android.graphics.LinearGradient;
            if ("radial".equals(kind)) assert shader instanceof android.graphics.RadialGradient;
            if ("conic".equals(kind)) assert shader instanceof android.graphics.SweepGradient;
        }
        Field room = field(ChannelTracker.class, "currentChannelId");
        Field users = field(SvagaChat.class, "viewers");
        Field next = field(SvagaChat.class, "next");
        Object initial = room.get(null), previous = users.get(null), deadline = next.get(null);
        try {
            next.set(null, Long.MAX_VALUE);
            users.set(null, SvagaChat.parse(new JSONObject("{viewers:{viewer:{name_color:'#aabbcc'}}}")));
            SpannableString name = new SpannableString("Имя (Viewer): ");
            ClickableSpan click = new ClickableSpan() { public void onClick(View v) {} };
            name.setSpan(click, 0, 12, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            name.setSpan(new ForegroundColorSpan(0xff0000ff), 0, 12, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            room.set(null, "1234");
            if (ChatCosmetics.paintName(name) != name) throw new AssertionError("Wrong room");
            room.set(null, SvagaApi.ROOM);
            Spanned line = (Spanned) ChatCosmetics.paintName(name);
            if (line.getSpanStart(click) != 1 || line.getSpanEnd(click) != 13) throw new AssertionError("Nick click");
            if (line.getSpans(0, 1, RteBadgeSpan.class).length != 1) throw new AssertionError("Badge slot");
            NickPaint.Span[] paints = line.getSpans(1, 13, NickPaint.Span.class);
            if (paints.length != 1 || paints[0].viewer.paint.color != 0xffaabbcc) throw new AssertionError("Paint");
            if (SvagaChat.refresh(line, null) != null) throw new AssertionError("Unnecessary rebind");
            users.set(null, java.util.Collections.emptyMap());
            Spanned reset = SvagaChat.refresh(line, null);
            if (reset == null || reset.getSpanStart(click) != 1 || reset.getSpanStart(paints[0]) >= 0)
                throw new AssertionError("Style reset");
        } finally {
            room.set(null, initial);
            users.set(null, previous);
            next.set(null, deadline);
        }
    }
}
