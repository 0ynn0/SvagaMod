package tv.retwitch.mod;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager.LayoutParams;
import android.view.inputmethod.EditorInfo;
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
        ids.put("copo_milestone_streak_tracker",303);
        ids.put("milestone_item_container",304);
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

    private RewardIcon icon(View root) {
        if (root instanceof RewardIcon) return (RewardIcon)root;
        if (root instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)root;
            for (int i=0;i<group.getChildCount();i++) {
                RewardIcon found=icon(group.getChildAt(i));
                if (found!=null) return found;
            }
        }
        return null;
    }

    private void toggleStar() {
        RewardIcon star=icon(holder.card);
        assertFalse(star.isSelected());
        assertTrue(star.performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void centeredStarAtOddAndEvenSizes() throws Exception {
        RewardIcon star=new RewardIcon(a,false);
        java.lang.reflect.Field path=RewardIcon.class.getDeclaredField("star");
        path.setAccessible(true);
        android.graphics.RectF bounds=new android.graphics.RectF();
        for (int size : new int[]{40,81,120}) {
            star.layout(0,0,size,size);
            ((android.graphics.Path)path.get(star)).computeBounds(bounds,true);
            assertTrue(bounds.width()>0);
            assertEquals(size/2f,bounds.centerX(),0.01f);
            assertEquals(size/2f,bounds.centerY(),0.01f);
        }
    }

    private FrameLayout footer() {
        FrameLayout tracker=new FrameLayout(a);
        tracker.setId(303);
        View content=new View(a);
        content.setId(304);
        content.setPadding(3,4,5,6);
        tracker.addView(content);
        frame.addView(tracker);
        return tracker;
    }

    @Test public void dismissOnlyForThisStreamVisit() throws Exception {
        sheet(0);
        View theatre=new View(a);
        FrameLayout tracker=footer();
        RewardStreak.bind(frame,theatre,"7");
        int padding=tracker.getChildAt(0).getPaddingRight();
        assertTrue(padding>5);
        RewardStreak.bind(frame,theatre,"7");
        assertEquals(2,tracker.getChildCount());
        assertEquals(padding,tracker.getChildAt(0).getPaddingRight());
        assertTrue(icon(tracker).performClick());
        assertEquals(View.GONE,tracker.getVisibility());
        frame.removeView(tracker);
        tracker=footer();
        RewardStreak.bind(frame,theatre,"7");
        assertEquals(View.GONE,tracker.getVisibility());
        RewardStreak.bind(frame,null,"7");
        RewardStreak.bind(frame,theatre,"7");
        assertEquals(View.VISIBLE,tracker.getVisibility());
        assertTrue(icon(tracker).performClick());
        RewardStreak.bind(frame,theatre,"8");
        assertEquals(View.VISIBLE,tracker.getVisibility());
        assertTrue(icon(tracker).performClick());
        RewardStreak.bind(frame,new View(a),"8");
        assertEquals(View.VISIBLE,tracker.getVisibility());
        tracker.setVisibility(View.GONE);
        RewardStreak.bind(frame,theatre,"9");
        assertEquals(View.GONE,tracker.getVisibility());
    }

    @Test public void rewardKeyboardDoesNotSwitchPanelsOrSubmit() throws Exception {
        sheet(2000);
        title.performClick();
        RewardInput field=(RewardInput)editor(frame);
        assertTrue(field.requestFocus());
        View decor=a.getWindow().getDecorView();
        int oldMode=a.getWindow().getAttributes().softInputMode;
        AtomicInteger chatKeyboard=new AtomicInteger();
        field.protect(a.getWindow(),(view,insets) -> {
            if (insets.isVisible(WindowInsets.Type.ime())) chatKeyboard.incrementAndGet();
            return insets;
        });
        WindowInsets keyboard=new WindowInsets.Builder()
                .setInsets(WindowInsets.Type.ime(),android.graphics.Insets.of(0,0,0,500))
                .setVisible(WindowInsets.Type.ime(),true).build();
        decor.dispatchApplyWindowInsets(keyboard);
        assertEquals(0,chatKeyboard.get());
        assertEquals(LayoutParams.SOFT_INPUT_ADJUST_PAN,
                a.getWindow().getAttributes().softInputMode & LayoutParams.SOFT_INPUT_MASK_ADJUST);
        field.setText("draft");
        field.setSelection(2);
        advance(2000);
        decor.dispatchApplyWindowInsets(keyboard);
        assertEquals(0,chatKeyboard.get());
        EditText replacement=editor(frame);
        assertTrue(replacement.hasFocus());
        assertEquals("draft",replacement.getText().toString());
        assertEquals(2,replacement.getSelectionStart());
        replacement.onEditorAction(EditorInfo.IME_ACTION_DONE);
        assertEquals(0,FakeTwitch.sends.get());
        assertTrue(RewardOrders.list("42","7",null).isEmpty());
        click("←  Назад");
        assertEquals(oldMode,a.getWindow().getAttributes().softInputMode);
        decor.dispatchApplyWindowInsets(keyboard);
        assertEquals(1,chatKeyboard.get());
    }

    @Test public void pinAndRecycle() throws Exception {
        sheet(0);
        assertTrue(Actions.find(frame,"Все").isSelected());
        toggleStar();
        RewardIcon chip=icon(holder.card);
        assertTrue(chip.isSelected());
        assertTrue(SvagaRewards.pinned(a,FakeTwitch.next,"coin"));
        click("Избранное");
        RewardIcon favorite=icon(frame.getChildAt(1));
        assertTrue(favorite.isSelected());
        assertTrue(favorite.performClick());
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
        toggleStar();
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
