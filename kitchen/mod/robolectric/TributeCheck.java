package tv.retwitch.mod;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;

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

    @Test public void privateSwitchSurvivesReopeningAndHidesOnAccountChange() {
        ViewGroup sheet = (ViewGroup) ChannelDrops.wrap(new View(a));
        a.setContentView(sheet);
        Switch toggle = (Switch) sheet.getChildAt(1);
        assertFalse(toggle.isChecked());
        String owner = TributeGifts.account(a);
        assertNotNull(owner);
        toggle.performClick();
        assertFalse(toggle.isChecked());
        enable();
        assertTrue(toggle.isChecked());
        assertTrue(TributeGifts.enabled(a,owner));
        assertTrue(((Switch) TributeGifts.row(a)).isChecked());
        user.edit().putString("name","other").putString("DisplayName","allowed_test").commit();
        assertEquals(View.GONE,toggle.getVisibility());
        assertFalse(TributeGifts.enabled(a,owner));
        View original = new View(a);
        assertSame(original,ChannelDrops.wrap(original));
        toggle.performClick();
        user.edit().putString("name","allowed_test").commit();
        assertTrue(TributeGifts.enabled(a,owner));
        user.edit().remove("authToken_v2").commit();
        assertFalse(TributeGifts.enabled(a,owner));
        assertEquals(View.GONE,toggle.getVisibility());
        assertNull(TributeGifts.row(a));
    }

    @Test public void dropsAndGiftSettingsAreIndependent() {
        Toggles.set(a,Toggles.CHANNEL_DROPS,true);
        ViewGroup sheet = (ViewGroup) ChannelDrops.wrap(new View(a));
        assertTrue(sheet.getChildAt(1) instanceof ChannelDrops);
        assertTrue(sheet.getChildAt(2) instanceof Switch);
        user.edit().remove("name").putString("DisplayName","allowed_test").commit();
        ViewGroup other = (ViewGroup) ChannelDrops.wrap(new View(a));
        assertEquals(2,other.getChildCount());
        assertTrue(other.getChildAt(1) instanceof ChannelDrops);
    }

    @Test public void exactLoginAndValidAccountRequired() {
        for (String invalid : new String[]{"", "allowed_test0","prefixallowed_test","allowed_test "}) {
            user.edit().putString("name",invalid).commit();
            assertNull(TributeGifts.row(a));
        }
        user.edit().putString("name","allowed_test").putInt("userIdInt",0).commit();
        assertNull(TributeGifts.row(a));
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
