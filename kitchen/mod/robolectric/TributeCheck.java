package tv.retwitch.mod;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ContextThemeWrapper;
import android.app.AlertDialog;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.shadows.ShadowLooper;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class TributeCheck {
    Activity a;
    SharedPreferences user;

    List<String> logins;
    String original;
    @Before public void init() {
        logins = ReflectionHelpers.getStaticField(TributeGifts.class, "LOGINS");
        original = logins.set(0,"fY6xPWQ6NQnLXrATx98CH36vXqJEGZzMjNvkworjWPQ=");
        a = Robolectric.buildActivity(Activity.class).setup().get();
        AppContext.attach(a.getApplication());
        Toggles.set(a,Toggles.CHANNEL_DROPS,false);
        user = a.getSharedPreferences("twitch_user_prefs",0);
        user.edit().clear().putInt("userIdInt",42).putString("name","Allowed_Test")
                .putString("authToken_v2","test").commit();
    }

    @After public void finish() {
        TributeSession.close();
        logins.set(0, original);
    }

    private String enable() {
        String owner = TributeGifts.account(a);
        TributeGifts.bind(a, owner, "fake-profile");
        a.getSharedPreferences("svaga_tribute",0).edit().putBoolean(owner,true).commit();
        return owner;
    }

    @Test public void nativeSwitchRechecksAccountAndReadsCurrentValue() {
        Object unit = new Object();
        ChatPreference item = ChatPreference.row(unit);
        assertNotNull(item);
        assertTrue(item.title.contains("Tribute"));
        assertFalse(item.checked);
        assertSame(unit, item.invoke(true));
        assertFalse(ChatPreference.row(unit).checked); // Telegram not yet connected
        String owner = enable();
        assertTrue(ChatPreference.row(unit).checked);
        ChatPreference.row(unit).invoke(false);
        assertFalse(ChatPreference.row(unit).checked);
        enable();
        user.edit().putString("name","other").putString("DisplayName","allowed_test").commit();
        assertNull(ChatPreference.row(unit));
        item.invoke(false);
        user.edit().putString("name","allowed_test").commit();
        assertTrue(TributeGifts.enabled(a,owner));
        user.edit().remove("authToken_v2").commit();
        assertFalse(TributeGifts.enabled(a,owner));
        assertNull(ChatPreference.row(unit));
    }

    @Test @Config(qualifiers="night")
    public void noStandaloneRowInDarkTheme() { assertNativePlacement(android.R.style.Theme_Material, true); }

    @Test @Config(qualifiers="notnight")
    public void noStandaloneRowInLightTheme() { assertNativePlacement(android.R.style.Theme_Material_Light, false); }

    public interface Click { Object invoke(); }

    private void assertNativePlacement(int theme, boolean dark) {
        View nativeSheet = new View(a);
        assertSame(nativeSheet, ChannelDrops.wrap(nativeSheet));
        assertNull(ChannelDrops.nativeTitle());
        assertNotNull(ChatPreference.row(null));
        Toggles.set(a,Toggles.CHANNEL_DROPS,true);
        assertSame(nativeSheet, ChannelDrops.wrap(nativeSheet));
        assertEquals(Toggles.CHANNEL_DROPS.label(), ChannelDrops.nativeTitle());
        assertNotNull(ChatPreference.row(null));
        user.edit().remove("name").putString("DisplayName","allowed_test").commit();
        assertNull(ChatPreference.row(null));
        assertSame(nativeSheet, ChannelDrops.wrap(nativeSheet));
        assertEquals(Toggles.CHANNEL_DROPS.label(), ChannelDrops.nativeTitle());

        ContextThemeWrapper context = new ContextThemeWrapper(a, theme);
        ChannelDrops legacy = new ChannelDrops(context, null);
        assertEquals(dark, android.graphics.Color.luminance(legacy.getCurrentTextColor()) > 0.5f);
        Object unit = new Object();
        Click click = (Click) ChannelDrops.nativeAction(context, Click.class, unit);
        assertSame(unit, click.invoke());
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());
        dialog.dismiss();
        Toggles.set(a,Toggles.CHANNEL_DROPS,false);
        assertNull(ChannelDrops.nativeTitle());
        assertSame(unit, click.invoke());
        assertFalse(dialog.isShowing());
        assertSame(dialog, ShadowAlertDialog.getLatestAlertDialog());
    }

    @Test public void exactLoginAndValidAccountRequired() {
        for (String invalid : new String[]{"", "allowed_test0","prefixallowed_test","allowed_test "}) {
            user.edit().putString("name",invalid).commit();
            assertNull(ChatPreference.row(null));
        }
        user.edit().putString("name","allowed_test").putInt("userIdInt",0).commit();
        assertNull(ChatPreference.row(null));
    }
    @Test public void settingsRowAndBindingDisappearOnLogout() {
        TributeGifts.resume(a);
        SettingsScreen.show(a,"Chat",TributeGifts::settingsRow,false,null);
        View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ArrayList<View> rows = new ArrayList<>();
        root.findViewsWithText(rows,"Tribute",View.FIND_VIEWS_WITH_TEXT);
        assertFalse(rows.isEmpty());
        String owner = enable();
        user.edit().remove("authToken_v2").commit();
        rows.clear();
        root.findViewsWithText(rows,"Tribute",View.FIND_VIEWS_WITH_TEXT);
        assertTrue(rows.isEmpty());
        user.edit().putString("authToken_v2","new").commit();
        assertNull(TributeGifts.profile(a,owner));
        assertFalse(TributeGifts.enabled(a,owner));
    }

    enum Command { CLEARCHAT, PRIVMSG }
    static class Event {
        Map<String,String> tags = new HashMap<>();
        Command command = Command.PRIVMSG;
        String message;
        Event(String room, String code) {
            tags.put("room-id",room);
            message = "https://t.me/tribute/app?startapp=gift_" + code;
        }
    }

    private static final String ONE = "12345678-1000-4321-a123-123456789012";
    private static final String TWO = "12345678-2000-4321-a123-123456789012";
    final List<String> sent = new ArrayList<>(), results = new ArrayList<>();
    private TributeClaims launch() {
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId","77");
        TributeClaims claims = new TributeClaims(enable(),sent::add,results::add);
        claims.start();
        return claims;
    }
    private void event(Event e) {
        ModLogs.onIrcEvent(e);
        ShadowLooper.idleMainLooper();
    }

    @Test public void liveOnlyOnceWithMatchingReply() {
        TributeClaims claims = launch();
        Event old = new Event("77",ONE);
        old.tags.put("historical","1");
        event(old);
        event(new Event("78", ONE));
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentVodId","321");
        event(new Event("77",ONE));
        ReflectionHelpers.setStaticField(ChannelTracker.class,"currentVodId",null);
        assertTrue(sent.isEmpty());
        event(new Event("77", ONE));
        event(new Event("77", ONE));
        event(new Event("77", TWO));
        assertEquals(Collections.singletonList(ONE),sent);
        claims.reply(TWO + ":ok");
        assertTrue(results.isEmpty());
        claims.reply(ONE + ":ok");
        ShadowLooper.idleMainLooper(550,TimeUnit.MILLISECONDS);
        claims.reply(TWO + ":taken");
        assertEquals(Arrays.asList(ONE,TWO),sent);
        assertEquals(Arrays.asList("ok","taken"),results);
    }

    @Test public void cancellationAndTimeoutNeverSendNextGift() {
        launch();
        event(new Event("77", ONE));
        event(new Event("77", TWO));
        ShadowLooper.idleMainLooper(16,TimeUnit.SECONDS);
        assertEquals(Collections.singletonList(ONE),sent);
        assertEquals(Collections.singletonList("unknown"),results);
        assertFalse(TributeClaims.wanted());
        launch();
        event(new Event("77", ONE));
        event(new Event("77", TWO));
        TributeGifts.setEnabled(a,TributeGifts.account(a),false);
        ShadowLooper.idleMainLooper(20,TimeUnit.SECONDS);
        assertEquals(Arrays.asList(ONE,ONE),sent);
        assertEquals(1,results.size());
    }

    @Test public void switchingAccountsBlocksDispatchAndResults() {
        TributeClaims claims = launch();
        event(new Event("77", ONE));
        event(new Event("77", TWO));
        user.edit().putInt("userIdInt",43).commit();
        claims.reply(ONE + ":ok");
        ShadowLooper.idleMainLooper(1,TimeUnit.SECONDS);
        assertEquals(Collections.singletonList(ONE),sent);
        assertTrue(results.isEmpty());
    }
}
