package tv.retwitch.mod.emotes;

import android.app.Activity;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.Collections;
import java.util.Map;

import tv.retwitch.mod.ChatSettings;
import tv.retwitch.mod.ChannelTracker;
import tv.retwitch.mod.SvagaApi;
import tv.retwitch.mod.UiHider;
import tv.retwitch.mod.ViewerCardDetails;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class StylePriorityCheck {
    private Activity activity;
    private FrameLayout root;
    private TextView title;
    private Map<String,Object> seven;
    private final NickPaint paint = new NickPaint(false, false, 0, 0xff225588, null, null);
    private final ClickableSpan click = new ClickableSpan() { public void onClick(View v) {} };
    private final ForegroundColorSpan twitch = new ForegroundColorSpan(0xff998811);

    public static class Sender {
        public String id="31337", login="viewer", display="Зритель";
    }

    public static class Fragment {
        public Bundle getArguments() {
            Bundle args = new Bundle();
            args.putString("channelId", SvagaApi.ROOM);
            args.putString("targetId", "31337");
            args.putString("targetUserName", "Viewer");
            return args;
        }
    }

    @Before public void setup() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        ReflectionHelpers.setStaticField(tv.retwitch.mod.AppContext.class,"cached",activity.getApplication());
        ReflectionHelpers.setStaticField(tv.retwitch.mod.Toggles.class,"prefs",activity.getSharedPreferences("retwitch_toggles",0));
        activity.getSharedPreferences("retwitch_toggles",0).edit().putBoolean("colored_mentions",true).commit();
        ChatSettings.setNickPaintsEnabled(activity, true);
        ChatSettings.setRteBadgesEnabled(activity, false);
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId",SvagaApi.ROOM);
        ReflectionHelpers.setStaticField(SvagaChat.class,"next",Long.MAX_VALUE);
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",Collections.emptyMap());
        seven = ReflectionHelpers.getStaticField(RteBadgeStore.class,"SEVENTV_PAINTS");
        seven.put("31337",paint);
        Map<String,Integer> ids = ReflectionHelpers.getStaticField(UiHider.class,"IDS");
        ids.put("target_username",301);
        root = new FrameLayout(activity);
        title = new TextView(activity);
        title.setId(301);
        root.addView(title);
        activity.setContentView(root);
    }

    @After public void cleanup() {
        seven.remove("31337");
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",Collections.emptyMap());
        ReflectionHelpers.setStaticField(SvagaChat.class,"next",0L);
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId",null);
        ReflectionHelpers.setStaticField(tv.retwitch.mod.AppContext.class,"cached",null);
        ReflectionHelpers.setStaticField(tv.retwitch.mod.Toggles.class,"prefs",null);
        Map<String,Integer> ids = ReflectionHelpers.getStaticField(UiHider.class,"IDS");
        ids.remove("target_username");
        Map<String,?> aliases = ReflectionHelpers.getStaticField(ChatDecor.class,"USERS");
        aliases.clear();
    }

    private void snapshot() throws Exception {
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",SvagaChat.parse(new JSONObject(
                "{viewers:{viewer:{name_color:'#aabbcc'},unseen:{name_gradient:'linear-gradient(#ff0000, #00ff00)'}}}")));
    }

    private SpannableString label(String text) {
        SpannableString s = new SpannableString(text);
        s.setSpan(click,0,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(twitch,0,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private NickPaint.Span span(CharSequence text, String token) {
        if (!(text instanceof Spanned)) return null;
        Spanned line = (Spanned)text;
        int a = text.toString().indexOf(token);
        assertTrue(a >= 0);
        NickPaint.Span[] styles = line.getSpans(a,a+token.length(),NickPaint.Span.class);
        if (styles.length == 0) return null;
        assertEquals(1,styles.length);
        assertEquals(a,line.getSpanStart(styles[0]));
        assertEquals(a+token.length(),line.getSpanEnd(styles[0]));
        return styles[0];
    }

    @Test public void mentionsUpdateIndependentlyAndPreserveClicks() throws Exception {
        ChatDecor.noteSender(new Sender());
        SpannableString message = label("@ViEwEr, @Зритель @Unseen mail@viewer");
        Spanned line = (Spanned)ChatDecor.onSpanGroup(label("Зритель"),"",message);
        assertTrue(span(line,"@ViEwEr").shows(paint));
        assertNull(span(line,"@Unseen"));
        snapshot();
        line = SvagaChat.refresh(line,null);
        assertEquals(0xffaabbcc,span(line,"@ViEwEr").viewer.paint.color);
        assertEquals(0xffaabbcc,span(line,"@Зритель").viewer.paint.color);
        assertNotNull(span(line,"@Unseen").viewer.paint.colors);
        assertEquals(3,line.getSpans(0,line.length(),NickPaint.Span.class).length);
        assertEquals(0,line.getSpanStart(click));
        assertEquals(message.length(),line.getSpanEnd(click));
        assertNull(SvagaChat.refresh(line,null));
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",Collections.emptyMap());
        line = SvagaChat.refresh(line,null);
        assertTrue(span(line,"@ViEwEr").shows(paint));
        assertNull(span(line,"@Unseen"));
        ChatSettings.setNickPaintsEnabled(activity,false);
        line = SvagaChat.refresh(line,null);
        assertNull(span(line,"@ViEwEr"));
        assertTrue(line.getSpans(0,7,ForegroundColorSpan.class).length > 0);
    }

    @Test public void openCardReplacesSevenTvAndRestoresTwitch() throws Exception {
        title.setText(label("Зритель"));
        ViewerCardDetails.bind(new Fragment(),root,"","");
        assertEquals("31337",ViewerCardDetails.targetId(title));
        assertTrue(ChatSettings.isNickPaintsEnabled());
        assertSame(paint,RteBadgeStore.getSevenTvPaint("31337"));
        CardCosmetics.apply(activity,root);
        assertTrue(span(title.getText(),"Зритель").shows(paint));
        snapshot();
        CardCosmetics.refreshName();
        CharSequence styled = title.getText();
        assertEquals(0xffaabbcc,span(styled,"Зритель").viewer.paint.color);
        CardCosmetics.apply(activity,root);
        assertSame(styled,title.getText());
        activity.getSharedPreferences("retwitch_chat_settings",0).edit().putBoolean("svaga_names",false).commit();
        CardCosmetics.refreshName();
        assertTrue(span(title.getText(),"Зритель").shows(paint));
        seven.put("31337",new Object());
        CardCosmetics.refreshName();
        assertNull(span(title.getText(),"Зритель"));
        assertEquals(0,((Spanned)title.getText()).getSpanStart(twitch));
        assertEquals(0,((Spanned)title.getText()).getSpanStart(click));
    }

    @Test public void badgesAloneDoNotHideLateSevenTvPaint() throws Exception {
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",SvagaChat.parse(new JSONObject(
                "{viewers:{viewer:{badge_ids:[3]}}}")));
        seven.put("31337",new Object());
        ChatDecor.noteSender(new Sender());
        Spanned line = (Spanned)ChatDecor.onSpanGroup(label("Зритель (viewer)"),"", "@Viewer");
        assertNull(span(line,"@Viewer"));
        title.setText("Viewer");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        assertNull(span(title.getText(),"Viewer"));
        seven.put("31337",paint);
        CardCosmetics.refreshName();
        assertTrue(span(title.getText(),"Viewer").shows(paint));
        assertTrue(span(SvagaChat.refresh(line,null),"@Viewer").shows(paint));
    }

    @Test public void svagaWorksAloneAndOnlyInItsRoom() throws Exception {
        snapshot();
        ChatSettings.setNickPaintsEnabled(activity,false);
        title.setText("Зритель (Viewer)");
        CardCosmetics.apply(activity,root);
        assertNotNull(span(title.getText(),"Зритель (Viewer)").viewer);
        assertNotNull(span(ChatDecor.onSpanGroup("sender:", "", "@Unseen"),"@Unseen").viewer);
        title.setText("Unknown");
        CardCosmetics.apply(activity,root);
        assertNull(span(title.getText(),"Unknown"));
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId","1234");
        title.setText("Viewer");
        CardCosmetics.apply(activity,root);
        assertNull(span(title.getText(),"Viewer"));
        assertNull(span(ChatDecor.onSpanGroup("sender:", "", "@Unseen"),"@Unseen"));
    }
}
