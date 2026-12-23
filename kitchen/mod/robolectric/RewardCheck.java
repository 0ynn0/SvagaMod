package tv.retwitch.mod;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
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
        static volatile CountDownLatch block;
        static final AtomicInteger sends = new AtomicInteger();

        @Implementation public static RewardCatalog fetch(String room,String token) { return next; }
        @Implementation public static String redeem(RewardCatalog.Item item,String channel,String text,String token) {
            sends.incrementAndGet();
            CountDownLatch latch = block;
            if (latch!=null) try { latch.await(4,TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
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
        FakeTwitch.block=null;
        FakeTwitch.next=catalog(0);
    }

    @After public void cleanup() {
        a.setContentView(new View(a));
        RewardOrders.cancelAll();
        Toggles.prefs(a).edit().remove("svaga_reward_default_tab").commit();
        SvagaRewards.pins(a).edit().clear().commit();
    }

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

    private static void advance(int ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);
    }

    private static void rejected(RewardOrders.Order order,int n) throws Exception {
        Actions.waitFor(()->FakeTwitch.sends.get()==n && !order.sending);
    }

    @Test public void every200msFromOneSecondEarlyThroughAndAfterZero() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(1600);
        Actions.waitFor(()->first.verifiedAt!=0);
        advance(599);
        assertEquals(0,FakeTwitch.sends.get());
        advance(1);
        rejected(first,1);
        for (int i=2;i<=9;i++) {
            advance(199);
            assertEquals(i-1,FakeTwitch.sends.get());
            advance(1);
            rejected(first,i);
        }
        assertTrue(first.due<RewardOrders.now());
        FakeTwitch.answer="OK";
        advance(200);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        advance(1000);
        assertEquals(10,FakeTwitch.sends.get());
    }

    @Test public void confirmedNewTimerPausesAndRestarts() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(200);
        rejected(first,1);
        FakeTwitch.next=catalog(60000);
        advance(200);
        Actions.waitFor(()->first.due==FakeTwitch.next.items.get("coin").until);
        assertEquals(2,FakeTwitch.sends.get());
        advance(58000);
        Actions.waitFor(()->first.verifiedAt==android.os.SystemClock.elapsedRealtime());
        assertEquals(2,FakeTwitch.sends.get());
        FakeTwitch.answer="OK";
        advance(800);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        assertEquals(3,FakeTwitch.sends.get());
    }

    @Test public void noOverlapAndCancellationWhileInFlight() throws Exception {
        FakeTwitch.block=new CountDownLatch(1);
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(500);
        Actions.waitFor(()->FakeTwitch.sends.get()==1);
        advance(2000);
        assertEquals(1,FakeTwitch.sends.get());
        assertTrue(RewardOrders.cancel(first));
        FakeTwitch.block.countDown();
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        advance(2000);
        assertEquals(1,FakeTwitch.sends.get());
    }

    @Test public void limitAndImmediateOrdersNeverRetry() throws Exception {
        FakeTwitch.answer="MAX_PER_USER_PER_STREAM";
        enqueue(0);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardCatalog c=catalog(0);
        RewardOrders.add(new RewardOrders.Order(c,c.items.get("coin"),"song",false));
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        advance(2000);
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

    private Holder holder;
    private Row row;
    private TextView title;
    private FrameLayout frame;

    @SuppressWarnings("unchecked")
    private void sheet(long cooldown) throws Exception {
        java.lang.reflect.Field field=ChannelTracker.class.getDeclaredField("currentChannelId");
        field.setAccessible(true);
        field.set(null,"7");
        field=UiHider.class.getDeclaredField("IDS");
        field.setAccessible(true);
        Map<String,Integer> ids=(Map<String,Integer>)field.get(null);
        ids.put("copo_rewards_list_container",301);
        ids.put("reward_title",302);
        FakeTwitch.next=catalog(cooldown);
        holder=new Holder();
        holder.card=new RelativeLayout(a);
        row=new Row();
        frame=new FrameLayout(a);
        frame.setId(301);
        LinearLayout grid=new LinearLayout(a);
        frame.addView(grid,-1,-1);
        LinearLayout tile=new LinearLayout(a);
        tile.setOrientation(LinearLayout.VERTICAL);
        grid.addView(tile,108,-2);
        tile.addView(holder.card,-1,100);
        title=new TextView(a);
        title.setText("Song");
        title.setId(302);
        tile.addView(title);
        a.setContentView(frame);
        RewardStatus.onBind(holder,row);
        Actions.waitFor(()->Actions.find(frame,"Избранное")!=null);
        assertEquals(2,frame.getChildCount());
        assertNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
    }

    private void click(String label) throws Exception {
        TextView v=Actions.find(frame,label);
        assertNotNull(label,v);
        assertTrue(label,v.performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private EditText editor(View v) {
        if (v instanceof EditText) return (EditText)v;
        if (v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) {
                EditText child=editor(group.getChildAt(i));
                if (child!=null) return child;
            }
        }
        return null;
    }

    @Test public void pinAndRecycle() throws Exception {
        sheet(0);
        assertTrue(Actions.find(frame,"Все").isSelected());
        click("☆");
        TextView chip=Actions.find(holder.card,"★");
        assertNotNull(chip);
        assertTrue(SvagaRewards.pinned(a,FakeTwitch.next,"coin"));
        click("Избранное");
        assertTrue(Actions.find(frame.getChildAt(1),"★").performClick());
        advance(1);
        assertFalse(SvagaRewards.pinned(a,FakeTwitch.next,"coin"));
        click("Все награды");
        row.value=null;
        RewardStatus.onBind(holder,row);
        assertEquals(View.GONE,chip.getVisibility());
        assertFalse(title.isClickable());
    }

    @Test public void defaultTabFromModSettingsOnly() throws Exception {
        assertEquals(0,SvagaRewards.defaultTab(a));
        SettingsScreen.show(a,"Удобства",SvagaRewards::settings,false,null);
        android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View settings=dialog.getWindow().getDecorView();
        assertNotNull(Actions.find(settings,"Вкладка наград по умолчанию"));
        Actions.find(settings,"Избранное").performClick();
        assertEquals(1,SvagaRewards.defaultTab(a));
        dialog.dismiss();
        sheet(0);
        assertTrue(Actions.find(frame,"Избранное").isSelected());
        click("Все");
        assertEquals(1,SvagaRewards.defaultTab(a));
        assertNull(Actions.find(frame,"Вкладка наград по умолчанию"));
    }

    @Test public void countdownChangesActionWithoutSpendingOrLosingText() throws Exception {
        sheet(2000);
        assertNotNull(Actions.find(frame,"◷  00:02"));
        click("☆");
        click("Избранное");
        advance(1000);
        assertNotNull(Actions.find(frame.getChildAt(1),"◷  00:01"));
        assertTrue(((View)Actions.find(frame.getChildAt(1),"Song").getParent()).performClick());
        editor(frame).setText("draft");
        assertNotNull(Actions.find(frame,"Отложить за  ◈ 50"));
        advance(1000);
        assertNotNull(Actions.find(frame,"Получить за  ◈ 50"));
        assertEquals("draft",editor(frame).getText().toString());
        assertEquals(0,FakeTwitch.sends.get());
    }

    @Test public void liveCountdownDraftAndInlineQueue() throws Exception {
        sheet(65000);
        title.performClick();
        EditText input=editor(frame);
        assertNotNull(input);
        input.setText("hello");
        input.setSelection(2);
        advance(1000);
        assertNotNull(Actions.find(frame,"◷  01:04   ·   Осталось 2 из 5"));
        assertSame(input,editor(frame));
        assertEquals(2,input.getSelectionStart());
        click("Отложить за  ◈ 50");
        assertEquals(1,RewardOrders.list("42","7","coin").size());
        advance(1000);
        assertNotNull(Actions.find(frame,"Через 01:03"));
        assertNotNull(Actions.find(frame,"hello"));
        click("Отменить");
        click("Да, отменить");
        assertNotNull(Actions.find(frame,"Нет отложенных отправок."));
        assertTrue(RewardOrders.list("42",null,null).isEmpty());
        assertNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
        assertEquals(0,FakeTwitch.sends.get());
    }
}
