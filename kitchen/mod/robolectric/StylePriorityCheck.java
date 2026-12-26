package tv.retwitch.mod.emotes;

import android.app.Activity;
import android.graphics.Paint;
import android.graphics.Typeface;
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
        Map<String,?> cache = ReflectionHelpers.getStaticField(TwitchColors.class,"cache");
        cache.clear();
        java.util.Set<?> pending = ReflectionHelpers.getStaticField(TwitchColors.class,"pending");
        pending.clear();
        ReflectionHelpers.setStaticField(TwitchColors.class,"busy",false);
        Map<String,Typeface> fonts = ReflectionHelpers.getStaticField(SvagaChat.class,"fonts");
        fonts.remove("Test Font");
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

    private void fontOnly() throws Exception {
        Map<String,Typeface> fonts = ReflectionHelpers.getStaticField(SvagaChat.class,"fonts");
        fonts.put("Test Font",Typeface.MONOSPACE);
        JSONObject data = new JSONObject("{font_presets:{'10':{font_family:'Test Font'}},"
                + "viewers:{viewer:{font_preset_id:10,name_color:null,name_gradient:null,"
                + "name_css:'font-family: Test Font; font-size: 1.2em;'}}}");
        ReflectionHelpers.setStaticField(SvagaChat.class,"viewers",SvagaChat.parse(data));
    }

    private void assertFontColor(CharSequence text, String token, int color) {
        NickPaint.Span nick = span(text, token);
        assertNotNull(nick);
        Paint base = new Paint();
        base.setColor(0xffaaaaaa);
        Paint styled = ReflectionHelpers.callInstanceMethod(nick, "styled",
                ReflectionHelpers.ClassParameter.from(Paint.class,base));
        assertEquals(color, styled.getColor());
        assertSame(Typeface.MONOSPACE, styled.getTypeface());
        assertEquals(0xffaaaaaa, base.getColor());
    }

    private int plainColor(CharSequence text) {
        assertTrue(text instanceof Spanned);
        TwitchColors.Ink ink = TwitchColors.ink((Spanned)text,0,text.length());
        assertNotNull(ink);
        return ink.getForegroundColor();
    }

    @Test public void fontOnlyKeepsTwitchColorInSenderMentionAndCard() throws Exception {
        fontOnly();
        assertFontColor(ChatCosmetics.paintName(label("Viewer")),"Viewer",0xff998811);
        ChatDecor.noteSender(new Sender());
        CharSequence line = ChatDecor.onSpanGroup(label("Зритель"),"", "@Viewer");
        assertFontColor(line,"@Viewer",0xff998811);
        title.setText("Зритель");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        assertFontColor(title.getText(),"Зритель",0xff998811);
    }

    @Test public void lateTwitchColorRefreshesFontWithoutLosingIt() throws Exception {
        fontOnly();
        title.setText("Зритель");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        Spanned line = (Spanned)ChatDecor.onSpanGroup("sender:", "", "@ViEwEr");
        TwitchColors.complete(Collections.singletonList("viewer"), new JSONObject(
                "{u0:{id:'31337',login:'viewer',chatColor:'#129BE6'}}"));
        CardCosmetics.refreshName();
        assertFontColor(title.getText(),"Зритель",0xff129be6);
        Spanned updated = SvagaChat.refresh(line,null);
        assertFontColor(updated,"@ViEwEr",0xff129be6);
        assertNull(SvagaChat.refresh(updated,null));
        CharSequence before = title.getText();
        CardCosmetics.refreshName();
        assertSame(before,title.getText());
    }

    @Test public void nativeOnlyColorWorksWithoutPaintOrMentionSettingsOnCard() {
        ChatSettings.setNickPaintsEnabled(activity,false);
        activity.getSharedPreferences("retwitch_toggles",0).edit().putBoolean("colored_mentions",false).commit();
        CardCosmetics.noteUser("Зритель","31337","#C02489");
        title.setText("Зритель");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        assertEquals(0xffc02489,plainColor(title.getText()));
        CardCosmetics.noteUser("Зритель","31337","#00AA11");
        CardCosmetics.refreshName();
        assertEquals(0xff00aa11,plainColor(title.getText()));
        title.setText("Different");
        CardCosmetics.paintName(title,"98765");
        assertNull(span(title.getText(),"Different"));
        assertFalse(title.getText() instanceof Spanned &&
                TwitchColors.ink((Spanned)title.getText(),0,title.length()) != null);
    }

    @Test public void nativeOnlyMentionLoadsColorWithoutPriorMessage() throws Exception {
        ChatSettings.setNickPaintsEnabled(activity,false);
        SpannableString message = new SpannableString("@Unseen");
        message.setSpan(click,0,message.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Spanned line = (Spanned) ChatDecor.onSpanGroup("sender:", "", message);
        TwitchColors.complete(Collections.singletonList("unseen"),new JSONObject(
                "{u0:{id:'12345',login:'unseen',chatColor:'#00BB55'}}"));
        Spanned updated = SvagaChat.refresh(line,null);
        assertEquals(0xff00bb55,plainColor(updated));
        assertEquals(0,updated.getSpanStart(click));
        assertEquals(message.length(),updated.getSpanEnd(click));
        assertNull(SvagaChat.refresh(updated,null));
        title.setText("Unseen");
        CardCosmetics.apply(activity,root);
        assertEquals(0xff00bb55,plainColor(title.getText()));
    }

    @Test public void profileCannotOverrideLiveColorOrDifferentAccount() throws Exception {
        TwitchColors.live("31337","viewer","#ffaabb");
        TwitchColors.complete(java.util.Arrays.asList("viewer","#31338"), new JSONObject(
                "{u0:{id:'31337',login:'viewer',chatColor:'#ffeeee'},u1:{id:'99',login:'other',chatColor:'#ffffff'}}"));
        assertEquals(0xffffaabb,TwitchColors.find("viewer","31337",false).color);
        assertEquals(0,TwitchColors.find("viewer","31338",false).color);
        assertNull(TwitchColors.find("other",null,false));
    }

    @Test public void nativeOnlyColorInAnotherRoomDoesNotApplySvaga() throws Exception {
        snapshot();
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId","1234");
        ChatSettings.setNickPaintsEnabled(activity,false);
        TwitchColors.live("31337","viewer","#119966");
        title.setText("Viewer");
        CardCosmetics.apply(activity,root);
        assertEquals(0xff119966,plainColor(title.getText()));
        assertEquals(0xff119966,plainColor(ChatDecor.onSpanGroup("sender:", "", "@Viewer")));
        assertNull(span(title.getText(),"Viewer"));
    }
}
