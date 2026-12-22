package tv.retwitch.mod;

import android.app.Activity;
import android.os.Looper;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE, shadows=RewardCheck.FakeTwitch.class,instrumentedPackages={"tv.retwitch.mod"})
public class RewardCheck {
    @Implements(value=RewardCatalog.class,isInAndroidSdk=false)
    public static class FakeTwitch {
        static volatile RewardCatalog next;
        static volatile String answer;
        static final AtomicInteger sends = new AtomicInteger();

        @Implementation public static RewardCatalog fetch(String room,String token) { return next; }
        @Implementation public static String redeem(RewardCatalog.Item item,String channel,String text,String token) {
            sends.incrementAndGet();
            return answer;
        }
    }

    private Activity a;

    @Before public void setup() throws Exception {
        a=Robolectric.buildActivity(Activity.class).setup().get();
        AppContext.attach(a.getApplication());
        a.getSharedPreferences("twitch_user_prefs",0).edit().putString("authToken_v2","dummy").putInt("userIdInt",42).commit();
        FakeTwitch.sends.set(0);
        FakeTwitch.answer="OK";
        FakeTwitch.next=catalog(0);
    }

    @After public void cleanup() { RewardOrders.cancelAll(); }

    private RewardCatalog catalog(long delay) throws Exception {
        JSONObject data=RewardCatalogSelfCheck.data();
        if (delay>0) RewardCatalogSelfCheck.reward(data).put("isInStock",false)
                .put("cooldownExpiresAt",Instant.ofEpochMilli(RewardOrders.now()+delay).toString());
        return new RewardCatalog("7",data);
    }

    private RewardOrders.Order enqueue(long delay) throws Exception {
        RewardCatalog c=catalog(delay);
        RewardOrders.Order order=new RewardOrders.Order(c,c.items.get("coin"),"song",true);
        RewardOrders.add(order);
        return order;
    }

    @Test public void cancelAndIsolate() throws Exception {
        RewardOrders.Order first=enqueue(60000), second=enqueue(60000);
        assertEquals(2,RewardOrders.list("42","7","coin").size());
        assertTrue(RewardOrders.list("99","7","coin").isEmpty());
        assertTrue(RewardOrders.cancel(first));
        assertTrue(RewardOrders.cancel(second));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(65,TimeUnit.SECONDS);
        assertEquals(0,FakeTwitch.sends.get());
    }

    @Test public void confirmedCooldownWaitsForNewTimer() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(0);
        Actions.waitFor(()->first.waitingForTimer==1);
        assertEquals(1,FakeTwitch.sends.get());
        FakeTwitch.next=catalog(60000);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(900,TimeUnit.MILLISECONDS);
        Actions.waitFor(()->first.waitingForTimer==0);
        assertTrue(first.due>RewardOrders.now());
        assertEquals(1,FakeTwitch.sends.get());
        assertTrue(RewardOrders.cancel(first));
    }

    @Test public void cooldownCanCompleteAtTheNextDeadline() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(0);
        Actions.waitFor(()->first.waitingForTimer==1);
        FakeTwitch.answer="OK";
        FakeTwitch.next=catalog(1600);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(900,TimeUnit.MILLISECONDS);
        Actions.waitFor(()->first.waitingForTimer==0);
        assertEquals(1,FakeTwitch.sends.get());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1800,TimeUnit.MILLISECONDS);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        assertEquals(2,FakeTwitch.sends.get());
    }

    @Test public void accountSwitchClearsPendingOrders() throws Exception {
        enqueue(60000);
        a.getSharedPreferences("twitch_user_prefs",0).edit().putInt("userIdInt",99).commit();
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        assertEquals(0,FakeTwitch.sends.get());
    }

    @Test public void unknownNeverResends() throws Exception {
        FakeTwitch.answer="UNKNOWN";
        enqueue(0);
        enqueue(0);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        assertEquals(1,FakeTwitch.sends.get());
    }

    @Test public void successfulSubmissionRemoved() throws Exception {
        enqueue(0);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        assertEquals(1,FakeTwitch.sends.get());
    }

    public static class CommunityPointsReward {
        public static class Custom {
            public boolean isInStock(){ return true; }
            public String getId(){ return "coin"; }
        }
    }
    @org.robolectric.annotation.internal.DoNotInstrument
    static class Row { Object value=new CommunityPointsReward.Custom(); }
    static class Holder { RelativeLayout card; }

    @Test public void pinAndRecycle() throws Exception {
        java.lang.reflect.Field field=ChannelTracker.class.getDeclaredField("currentChannelId");
        field.setAccessible(true);
        field.set(null,"7");
        Holder h=new Holder();
        h.card=new RelativeLayout(a);
        a.setContentView(h.card);
        Row row=new Row();
        RewardStatus.onBind(h,row);
        Actions.waitFor(()->Actions.find(h.card,"☆ 2/5")!=null);
        TextView chip=Actions.find(h.card,"☆ 2/5");
        chip.performClick();
        android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getListView().performItemClick(null,0,0);
        assertEquals("★ 2/5",chip.getText().toString());
        row.value=null;
        RewardStatus.onBind(h,row);
        assertEquals(android.view.View.GONE,chip.getVisibility());
    }
}
