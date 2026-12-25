package tv.retwitch.mod;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Switch;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, manifest=Config.NONE)
public class PlayerModeCheck {
    // The injected code reads constraint fields by value, even if R8 renamed them.
    public static class Params extends FrameLayout.LayoutParams {
        public int endToStart;
        public Params(int w, int h) { super(w,h); }
    }

    private static View pass(FrameLayout bar) throws Exception {
        bar.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY));
        bar.layout(0,0,400,48);
        for (String name : new String[]{"scanPass", "update"}) {
            Method method = ReloadHook.class.getDeclaredMethod(name, View.class);
            method.setAccessible(true);
            method.invoke(null, bar);
        }
        return bar.findViewWithTag("retwitch_reload_button");
    }

    @SuppressWarnings("unchecked")
    @Test public void switchOwnsEndOfLiveBarUntilVideoReturns() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        AppContext.attach(a.getApplication());
        RefreshSettings.setButtonEnabled(a, true);
        Field field = UiHider.class.getDeclaredField("IDS");
        field.setAccessible(true);
        Map<String,Integer> ids = (Map<String,Integer>)field.get(null);
        FrameLayout bar = new FrameLayout(a);
        a.setContentView(bar);
        View rotate = new View(a), chat = new View(a);
        Switch toggle = new Switch(a);
        rotate.setId(0x7f0b1196);
        chat.setId(0x7f0b047e);
        toggle.setId(0x7f0b1540);
        ids.put("rotate_button",rotate.getId());
        ids.put("toggle_player_mode",toggle.getId());
        Params neighbour = new Params(48,48);
        neighbour.endToStart = rotate.getId();
        bar.addView(chat,neighbour);
        bar.addView(rotate,new Params(48,48));
        bar.addView(toggle,new Params(48,48));
        chat.setVisibility(View.GONE);
        rotate.setVisibility(View.GONE);

        View strip = pass(bar);
        assertNotNull(strip);
        assertEquals(View.VISIBLE,strip.getVisibility());
        assertEquals(toggle.getId(),((Params)strip.getLayoutParams()).endToStart);
        assertEquals(strip.getId(),neighbour.endToStart);
        toggle.setVisibility(View.GONE);
        rotate.setVisibility(View.VISIBLE);
        assertSame(strip,pass(bar));
        assertEquals(rotate.getId(),((Params)strip.getLayoutParams()).endToStart);
        toggle.setVisibility(View.VISIBLE);
        assertSame(strip,pass(bar));
        assertEquals(toggle.getId(),((Params)strip.getLayoutParams()).endToStart);
        Method detach = ReloadHook.class.getDeclaredMethod("detach",View.class);
        detach.setAccessible(true);
        detach.invoke(null,strip);
        assertEquals(rotate.getId(),neighbour.endToStart);
    }
}
