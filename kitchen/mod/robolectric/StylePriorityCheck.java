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
        ChatDecor.noteSender(null);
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

    private Spanned sender() {
        ThreadLocal<String> id = ReflectionHelpers.getStaticField(ChatCosmetics.class,"PAINT_USER");
        id.set("31337");
        return (Spanned) ChatCosmetics.paintName(label("Viewer"));
    }

    private void assertMixed(CharSequence text, String token, NickPaint expected) {
        NickPaint.Span nick = span(text, token);
        assertSame(Typeface.MONOSPACE, nick.type);
        assertSame(expected, nick.fixed);
        assertNull(SvagaChat.refresh((Spanned)text, null));
    }

    @Test public void lateGradientRepaintsAllThreeWithoutReplacingFontOrClicks() throws Exception {
        fontOnly();
        seven.put("31337", new Object());
        Spanned author = sender();
        ChatDecor.noteSender(new Sender());
        Spanned mention = (Spanned)ChatDecor.onSpanGroup(label("Viewer"), "", label("@Viewer"));
        title.setText(label("Зритель"));
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        assertMixed(author,"Viewer",null);
        assertMixed(mention,"@Viewer",null);
        assertMixed(title.getText(),"Зритель",null);

        NickPaint gradient = NickPaint.parse(new JSONObject("{function:'RADIAL_GRADIENT',repeat:true,"
                + "stops:[{at:0,color:255},{at:1,color:65535}]}"));
        seven.put("31337",gradient);
        author = SvagaChat.refresh(author,null);
        mention = SvagaChat.refresh(mention,null);
        CardCosmetics.refreshName();
        assertMixed(author,"Viewer",gradient);
        assertMixed(mention,"@Viewer",gradient);
        assertMixed(title.getText(),"Зритель",gradient);
        assertEquals(mention.length(),mention.getSpanEnd(click));
        assertEquals(author.length(),author.getSpanEnd(click));

        ChatSettings.setNickPaintsEnabled(activity,false);
        assertMixed(SvagaChat.refresh(author,null),"Viewer",null);
        assertMixed(SvagaChat.refresh(mention,null),"@Viewer",null);
        CardCosmetics.refreshName();
        assertMixed(title.getText(),"Зритель",null);
    }

    @Test public void senderKeepsFontAndSevenTvWithMentionsOff() throws Exception {
        fontOnly();
        activity.getSharedPreferences("retwitch_toggles",0).edit().putBoolean("colored_mentions",false).commit();
        assertMixed(sender(),"Viewer",paint);
    }

    @Test public void localizedSenderDrawsSevenTvColorWithSvagaFont() throws Exception {
        fontOnly();
        ChatDecor.noteSender(new Sender());
        ThreadLocal<String> id = ReflectionHelpers.getStaticField(ChatCosmetics.class,"PAINT_USER");
        id.set("31337");
        CharSequence author = ChatCosmetics.paintName(label("Зритель"));
        assertMixed(author,"Зритель",paint);
        int[] draws = {0};
        android.graphics.Canvas canvas = new android.graphics.Canvas() {
            @Override public void drawText(CharSequence text, int start, int end, float x, float y, Paint p) {
                draws[0]++;
                assertEquals(paint.color,p.getColor());
                assertSame(Typeface.MONOSPACE,p.getTypeface());
            }
        };
        span(author,"Зритель").draw(canvas,"Зритель",0,7,0,0,18,24,new Paint());
        assertEquals(1,draws[0]);
    }

    @Test public void effectsComposeIndependentlyAndLeaveSharedPaintsIntact() throws Exception {
        NickPaint lower = NickPaint.parse(new JSONObject("{function:'URL',image_url:'//cdn.7tv.app/a.webp',"
                + "shadows:[{x_offset:1,radius:0,color:65535},{radius:3,color:16711935}]}"));
        NickPaint glow = SvagaStyle.parse(new JSONObject("{name_effects:{glow_color:'#ff0000'}}"));
        NickPaint combined = NickPaint.combine(glow,lower);
        assertEquals("https://cdn.7tv.app/a.webp", combined.imageUrl);
        assertArrayEquals(new int[]{0xff0000ff,0xffff0000},combined.shadowColors);

        NickPaint stroke = SvagaStyle.parse(new JSONObject("{name_color:'#abcdef',"
                + "name_effects:{stroke_width:1,stroke_color:'#111111'}}"));
        combined = NickPaint.combine(stroke,lower);
        assertNull(combined.imageUrl);
        assertEquals(0xffabcdef,combined.color);
        assertArrayEquals(new int[]{0xff00ff00,0xff111111,0xff111111,0xff111111,0xff111111},combined.shadowColors);
        assertArrayEquals(new int[]{0xff0000ff,0xff00ff00},lower.shadowColors);
        assertEquals(4,stroke.shadows.length);
        assertEquals(1,glow.shadows.length);
    }

    @Test public void svagaFillKeepsSevenTvGlowInAllThree() throws Exception {
        snapshot();
        NickPaint shadow = NickPaint.parse(new JSONObject("{shadows:[{radius:2,color:65535}]}"));
        seven.put("31337",shadow);
        ChatDecor.noteSender(new Sender());
        CharSequence mention = ChatDecor.onSpanGroup(label("Viewer"),"", "@Viewer");
        title.setText("Зритель");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        for (NickPaint.Span style : new NickPaint.Span[]{span(sender(),"Viewer"),span(mention,"@Viewer"),
                span(title.getText(),"Зритель")}) {
            assertEquals(0xffaabbcc,style.fixed.color);
            assertArrayEquals(new int[]{0xff0000ff},style.fixed.shadowColors);
        }
    }

    @Test public void svagaCssAndExplicitEffectsTakePriorityOverSevenTv() throws Exception {
        NickPaint both = SvagaStyle.parse(new JSONObject("{name_css:'filter:drop-shadow(0 0 2px #aabbcc)',"
                + "name_effects:{stroke_width:1,stroke_color:'#123456',glow_color:'#333333'}}"));
        NickPaint lower = NickPaint.parse(new JSONObject("{color:65535,"
                + "shadows:[{x_offset:1,radius:0,color:65535},{radius:3,color:16711935}]}"));
        NickPaint combined = NickPaint.combine(both,lower);
        assertEquals(0xff0000ff,combined.color);
        assertArrayEquals(new int[]{0xffaabbcc,0xff123456,0xff123456,0xff123456,0xff123456}, combined.shadowColors);
    }

    @Test public void fontOnlyKeepsTwitchColorInSenderMentionAndCard() throws Exception {
        seven.put("31337",new Object());
        fontOnly();
        assertFontColor(sender(),"Viewer",0xff998811);
        ChatDecor.noteSender(new Sender());
        CharSequence line = ChatDecor.onSpanGroup(label("Зритель"),"", "@Viewer");
        assertFontColor(line,"@Viewer",0xff998811);
        title.setText("Зритель");
        ViewerCardDetails.bind(new Fragment(),root,"","");
        CardCosmetics.apply(activity,root);
        assertFontColor(title.getText(),"Зритель",0xff998811);
    }

    @Test public void lateTwitchColorRefreshesFontWithoutLosingIt() throws Exception {
        seven.put("31337",new Object());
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
