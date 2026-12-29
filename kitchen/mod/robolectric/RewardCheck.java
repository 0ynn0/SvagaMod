package tv.retwitch.mod;

import android.app.Activity;
import android.os.Looper;
import android.view.DragEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager.LayoutParams;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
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
        static volatile CountDownLatch holdCatalog;
        static final AtomicInteger fetches = new AtomicInteger();
        static final AtomicInteger sends = new AtomicInteger();

        @Implementation public static RewardCatalog fetch(String room,String token) {
            fetches.incrementAndGet();
            CountDownLatch latch = holdCatalog;
            if (latch!=null) try { latch.await(5,TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            return next;
        }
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
        SvagaRewards.onTheatre(a.getWindow().getDecorView());
        a.getSharedPreferences("twitch_user_prefs",0).edit().putString("authToken_v2","dummy").putInt("userIdInt",42).commit();
        FakeTwitch.holdCatalog=null;
        FakeTwitch.fetches.set(0);
        FakeTwitch.sends.set(0);
        FakeTwitch.answer="OK";
        FakeTwitch.block=null;
        FakeTwitch.next=catalog(0);
    }

    @After public void cleanup() {
        if (FakeTwitch.holdCatalog!=null) FakeTwitch.holdCatalog.countDown();
        a.setContentView(new View(a));
        RewardOrders.cancelAll();
        Toggles.prefs(a).edit().remove("svaga_reward_default_tab").remove("svaga_reward_tools").commit();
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

    @Test public void every100msFromOneSecondEarlyThroughAndAfterZero() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(1600);
        Actions.waitFor(()->first.verifiedAt!=0);
        advance(599);
        assertEquals(0,FakeTwitch.sends.get());
        advance(1);
        rejected(first,1);
        for (int i=2;i<=14;i++) {
            advance(99);
            assertEquals(i-1,FakeTwitch.sends.get());
            advance(1);
            rejected(first,i);
        }
        assertTrue(first.due<RewardOrders.now());
        FakeTwitch.answer="OK";
        advance(100);
        Actions.waitFor(()->RewardOrders.list("42",null,null).isEmpty());
        advance(1000);
        assertEquals(15,FakeTwitch.sends.get());
    }

    @Test public void confirmedNewTimerPausesAndRestarts() throws Exception {
        FakeTwitch.answer="GLOBAL_COOLDOWN";
        RewardOrders.Order first=enqueue(100);
        rejected(first,1);
        FakeTwitch.next=catalog(60000);
        advance(100);
        Actions.waitFor(()->first.due==FakeTwitch.next.items.get("coin").until);
        assertEquals(2,FakeTwitch.sends.get());
        advance(58100);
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
    private void mount(long cooldown) throws Exception {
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
        ids.put("earn_button",305);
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
    }

    private void sheet(long cooldown) throws Exception {
        mount(cooldown);
        RewardStatus.onBind(holder,row);
        Actions.waitFor(()->SvagaRewards.current()!=null && Actions.find(frame,"Избранное")!=null
                && Actions.find(frame,"Загружаем награды…")==null);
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

    @Test public void tabsBeforeCardsOrNetworkAndReopenDuringLoad() throws Exception {
        FakeTwitch.holdCatalog=new CountDownLatch(1);
        Toggles.prefs(a).edit().putInt("svaga_reward_default_tab",1).commit();
        mount(0);
        SvagaRewards.bindSheet(frame);
        SvagaRewards.bindSheet(frame);
        assertEquals(2,frame.getChildCount());
        assertTrue(Actions.find(frame,"Избранное").isSelected());
        assertNotNull(Actions.find(frame,"Загружаем награды…"));
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                frame.getChildAt(0).getImportantForAccessibility());
        click("В очереди");
        assertNotNull(Actions.find(frame,"Нет отложенных отправок."));
        Actions.waitFor(()->FakeTwitch.fetches.get()==1);
        a.setContentView(new View(a));
        mount(0);
        SvagaRewards.bindSheet(frame);
        RewardStatus.onBind(holder,row);
        click("Все");
        FakeTwitch.holdCatalog.countDown();
        Actions.waitFor(()->SvagaRewards.current()!=null && Actions.find(frame,"Загружаем награды…")==null);
        assertTrue(Actions.find(frame,"Все").isSelected());
        assertEquals(1,FakeTwitch.fetches.get());
        assertEquals(2,frame.getChildCount());
        assertEquals(View.VISIBLE,icon(holder.card).getVisibility());
    }

    @Test public void cachedFavoritesOnFirstFrameAndBackgroundRefresh() throws Exception {
        View theatre=new View(a);
        SvagaRewards.onTheatre(theatre);
        sheet(0);
        toggleStar();
        Toggles.prefs(a).edit().putInt("svaga_reward_default_tab",1).commit();
        a.setContentView(new View(a));
        mount(0);
        SvagaRewards.bindSheet(frame);
        assertNotNull(Actions.find(frame.getChildAt(1),"Song"));
        assertNull(Actions.find(frame,"Загружаем награды…"));
        advance(1000);
        assertEquals(1,FakeTwitch.fetches.get());
        a.setContentView(new View(a));
        advance(16000);
        assertEquals(1,FakeTwitch.fetches.get());
        mount(65000);
        SvagaRewards.bindSheet(frame);
        assertNotNull(Actions.find(frame.getChildAt(1),"Song"));
        Actions.waitFor(()->Actions.find(frame.getChildAt(1),"◷  01:05")!=null);
        assertEquals(2,FakeTwitch.fetches.get());
        a.setContentView(new View(a));
        SvagaRewards.onTheatre(null);
        assertNull(SvagaRewards.current());
    }

    @Test public void cacheDoesNotCrossChannelOrAccount() throws Exception {
        sheet(0);
        a.setContentView(new View(a));
        assertNotNull(SvagaRewards.current());
        java.lang.reflect.Field field=ChannelTracker.class.getDeclaredField("currentChannelId");
        field.setAccessible(true);
        field.set(null,"8");
        assertNull(SvagaRewards.current());
        SvagaRewards.onTheatre(null);
        field.set(null,"7");
        assertNull(SvagaRewards.current());
        sheet(0);
        a.setContentView(new View(a));
        a.getSharedPreferences("twitch_user_prefs",0).edit().putInt("userIdInt",43).commit();
        assertNull(SvagaRewards.current());
        a.getSharedPreferences("twitch_user_prefs",0).edit().putInt("userIdInt",42).commit();
        assertNull(SvagaRewards.current());
    }

    @Test public void disabledOrAnonymousLeavesNativeGridAlone() throws Exception {
        Toggles.prefs(a).edit().putBoolean("svaga_reward_tools",false).commit();
        mount(0);
        SvagaRewards.bindSheet(frame);
        RewardStatus.onBind(holder,row);
        advance(1);
        assertEquals(1,frame.getChildCount());
        Toggles.prefs(a).edit().putBoolean("svaga_reward_tools",true).commit();
        a.getSharedPreferences("twitch_user_prefs",0).edit().remove("authToken_v2").commit();
        SvagaRewards.bindSheet(frame);
        RewardStatus.onBind(holder,row);
        advance(1);
        assertEquals(1,frame.getChildCount());
        assertEquals(0,FakeTwitch.fetches.get());
    }

    @Test public void unavailableCatalogKeepsTabsAndNativeFallback() throws Exception {
        mount(0);
        FakeTwitch.next=null;
        SvagaRewards.bindSheet(frame);
        String retry="Не удалось загрузить награды · Повторить";
        Actions.waitFor(()->Actions.find(frame,retry)!=null);
        assertTrue(Actions.find(frame,"Все").isSelected());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,frame.getChildAt(0).getImportantForAccessibility());
        FakeTwitch.next=catalog(0);
        click(retry);
        Actions.waitFor(()->SvagaRewards.current()!=null && Actions.find(frame,"Загружаем награды…")==null);
        assertNull(Actions.find(frame,retry));
    }

    private FrameLayout earningsRow() {
        FrameLayout row = new FrameLayout(a);
        LinearLayout button = new LinearLayout(a);
        button.setId(305);
        TextView earn = new TextView(a);
        earn.setText("Как получить монеты");
        button.addView(earn);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER_HORIZONTAL);
        lp.topMargin = 3;
        row.addView(button,lp);
        ((ViewGroup)frame.getChildAt(0)).addView(row,-1,-2);
        frame.getViewTreeObserver().dispatchOnGlobalLayout();
        return row;
    }

    private void refreshBalance(int amount) throws Exception {
        JSONObject data=RewardCatalogSelfCheck.data();
        JSONObject points=data.getJSONObject("data").getJSONObject("user").getJSONObject("channel")
                .getJSONObject("self").getJSONObject("communityPoints");
        if (amount<0) points.remove("balance");
        else points.put("balance",amount);
        FakeTwitch.next=new RewardCatalog("7",data);
        SvagaRewards.retry();
        advance(550);
        Actions.waitFor(()->SvagaRewards.current()==FakeTwitch.next);
        advance(16);
    }

    private void aboveAction(String amount,String action) {
        TextView button=Actions.find(frame,action);
        assertNotNull(action,button);
        LinearLayout box=(LinearLayout)button.getParent();
        TextView balance=Actions.find(box,"Баланс: "+amount);
        assertNotNull(balance);
        assertEquals(box.indexOfChild(button)-1,box.indexOfChild(balance));
    }

    @Test public void balanceFollowsRecycledEarningsButtonAndRestoresMargins() throws Exception {
        sheet(0);
        FrameLayout row=earningsRow();
        View button=row.findViewById(305);
        AtomicInteger clicks=new AtomicInteger();
        button.setOnClickListener(v->clicks.incrementAndGet());
        for (int i=0;i<3;i++) frame.getViewTreeObserver().dispatchOnGlobalLayout();
        assertEquals(2,row.getChildCount());
        TextView label=Actions.find(row,"Баланс: 400");
        assertSame(label,row.getChildAt(0));
        row.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
        row.layout(0,0,320,row.getMeasuredHeight());
        assertTrue(label.getHeight()>0);
        assertEquals(label.getBottom()+3,button.getTop());
        assertTrue(button.performClick());
        assertEquals(1,clicks.get());
        ((ViewGroup)row.getParent()).removeView(row);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(frame.getViewTreeObserver(),"dispatchOnScrollChanged");
        assertEquals(1,row.getChildCount());
        FrameLayout replacement=earningsRow();
        assertEquals(3,((FrameLayout.LayoutParams)button.getLayoutParams()).topMargin);
        assertNotNull(Actions.find(replacement,"Баланс: 400"));
        refreshBalance(123456);
        assertNotNull(Actions.find(replacement,"Баланс: 123 456"));
        assertEquals(2,replacement.getChildCount());
        click("Избранное");
        assertEquals(1,replacement.getChildCount());
        assertNotNull(Actions.find(frame.getChildAt(1),"Баланс: 123 456"));
        click("В очереди");
        assertNotNull(Actions.find(frame.getChildAt(1),"Баланс: 123 456"));
        click("Все");
        assertEquals(2,replacement.getChildCount());
        a.setContentView(new View(a));
        assertEquals(1,replacement.getChildCount());
    }

    @Test public void balanceClearsWhenSwitchingChannelsWithOpenSheet() throws Exception {
        sheet(0);
        FrameLayout row=earningsRow();
        assertNotNull(Actions.find(row,"Баланс: 400"));
        org.robolectric.util.ReflectionHelpers.setStaticField(ChannelTracker.class,"currentChannelId","8");
        SvagaRewards.onTheatre(new View(a));
        advance(16);
        assertNull(Actions.find(frame,"Баланс: 400"));
        assertEquals(1,row.getChildCount());
    }

    @Test public void balanceAboveRedeemHandlesZeroAndUnavailableData() throws Exception {
        sheet(0);
        FrameLayout row=earningsRow();
        assertTrue(title.performClick());
        assertEquals(1,row.getChildCount());
        aboveAction("400","Получить за  ◈ 50");
        editor(frame).setText("draft");
        refreshBalance(500);
        aboveAction("500","Получить за  ◈ 50");
        assertEquals("draft",editor(frame).getText().toString());
        refreshBalance(0);
        aboveAction("0","Недостаточно баллов  ◈ 50");
        click("←  Назад");
        assertNotNull(Actions.find(row,"Баланс: 0"));
        refreshBalance(-1);
        assertEquals(1,row.getChildCount());
        assertTrue(title.performClick());
        assertNull(Actions.find(frame,"Баланс: -1"));
        assertNull(Actions.find(frame,"Баланс: 0"));
        assertEquals(0,FakeTwitch.sends.get());
    }

    @Test public void cornerStarAtOddAndEvenSizes() throws Exception {
        RewardIcon star=new RewardIcon(a,false);
        java.lang.reflect.Field path=RewardIcon.class.getDeclaredField("star");
        path.setAccessible(true);
        android.graphics.RectF bounds=new android.graphics.RectF();
        for (int size : new int[]{40,81,120}) {
            star.layout(0,0,size,size);
            ((android.graphics.Path)path.get(star)).computeBounds(bounds,true);
            assertTrue(bounds.width()>0);
            assertEquals(size*0.625f,bounds.centerX(),0.01f);
            assertEquals(size*0.375f,bounds.centerY(),0.01f);
            assertTrue(bounds.top>0 && bounds.right<size);
        }
    }

    @Test public void drawSingleStarWithoutBackdropOrOutline() {
        for (boolean close : new boolean[]{false,true}) {
            RewardIcon icon=new RewardIcon(a,close);
            icon.layout(0,0,40,40);
            for (boolean selected : new boolean[]{false,true}) {
                icon.setSelected(selected);
                android.graphics.Canvas c=new android.graphics.Canvas();
                icon.draw(c);
                org.robolectric.shadows.ShadowCanvas canvas=Shadows.shadowOf(c);
                assertEquals(close ? 1 : 0,canvas.getCirclePaintHistoryCount());
                if (!close) {
                    assertEquals(1,canvas.getPathPaintHistoryCount());
                    assertEquals(selected ? 0xFFFFDA64 : 0xFFFFFFFF,canvas.getDrawnPathPaint(0).getColor());
                }
            }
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

    @Test public void firstDrawInSeparateWindowAndLateStreakWithoutRootId() throws Exception {
        mount(0);
        a.setContentView(new View(a));
        android.app.Dialog dialog=new android.app.Dialog(a);
        FrameLayout root=new FrameLayout(dialog.getContext());
        root.addView(frame);
        FrameLayout tracker=new FrameLayout(dialog.getContext());
        tracker.setId(303);
        root.addView(tracker);
        dialog.setContentView(root);
        dialog.show();
        try {
            advance(16);
            assertTrue(frame.isAttachedToWindow());
            FakeTwitch.holdCatalog=new CountDownLatch(1);
            RewardStatus.onBind(holder,row);
            assertTrue(frame.getViewTreeObserver().dispatchOnPreDraw());
            assertNotNull(Actions.find(frame,"Все"));
            assertNull(icon(tracker));
            View content=new View(a);
            content.setElevation(30f);
            tracker.addView(content);
            frame.getViewTreeObserver().dispatchOnGlobalLayout();
            RewardIcon close=icon(tracker);
            assertNotNull(close);
            assertTrue(close.getZ()>content.getZ());
            assertEquals(android.view.Gravity.TOP|android.view.Gravity.RIGHT,
                    ((FrameLayout.LayoutParams)close.getLayoutParams()).gravity);
            tracker.removeView(content);
            frame.getViewTreeObserver().dispatchOnGlobalLayout();
            assertEquals(View.GONE,close.getVisibility());
            tracker.addView(new View(a));
            frame.getViewTreeObserver().dispatchOnGlobalLayout();
            assertSame(close,tracker.getChildAt(tracker.getChildCount()-1));
            assertEquals(View.VISIBLE,close.getVisibility());
            assertTrue(close.performClick());
            assertEquals(View.GONE,tracker.getVisibility());
            root.removeView(tracker);
            FrameLayout replacement=new FrameLayout(a);
            replacement.setId(303);
            replacement.addView(new View(a));
            root.addView(replacement);
            frame.getViewTreeObserver().dispatchOnGlobalLayout();
            assertEquals(View.GONE,replacement.getVisibility());
            RewardStreak.bind(a.getWindow().getDecorView(),new View(a),"7");
            frame.getViewTreeObserver().dispatchOnGlobalLayout();
            assertEquals(View.VISIBLE,replacement.getVisibility());
            assertNotNull(icon(replacement));
        } finally {
            dialog.dismiss();
        }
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

    private void favoriteSheet(int count) throws Exception {
        mount(0);
        JSONObject data=RewardCatalogSelfCheck.data();
        org.json.JSONArray list=data.getJSONObject("data").getJSONObject("user").getJSONObject("channel")
                .getJSONObject("communityPointsSettings").getJSONArray("customRewards");
        for (int i=1;i<count;i++) list.put(new JSONObject(list.getJSONObject(0).toString())
                .put("id","r"+i).put("title","Reward "+i).put("isPaused",i==1));
        FakeTwitch.next=new RewardCatalog("7",data);
        // Pre-existing pins from before ordering was introduced.
        for (String id : FakeTwitch.next.items.keySet())
            SvagaRewards.pins(a).edit().putBoolean(SvagaRewards.key(FakeTwitch.next,id),true).commit();
        SvagaRewards.bindSheet(frame);
        Actions.waitFor(()->SvagaRewards.current()!=null && Actions.find(frame,"Загружаем награды…")==null);
        click("Избранное");
    }

    private LinearLayout favorite(String title) {
        return (LinearLayout)Actions.find(frame.getChildAt(1),title).getParent();
    }

    private ScrollView viewport(View tile) {
        ScrollView scroll=(ScrollView)tile.getParent().getParent().getParent();
        scroll.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(420,View.MeasureSpec.EXACTLY));
        scroll.layout(0,0,360,420);
        return scroll;
    }

    private boolean drag(ScrollView scroll,View tile,int action,float x,float y) {
        DragEvent event=org.robolectric.shadows.DragEventBuilder.newBuilder().setAction(action)
                .setLocalState(tile).setX(x).setY(y).build();
        return scroll.dispatchDragEvent(event);
    }

    private void assertOrder(String... ids) {
        java.util.List<String> order=new java.util.ArrayList<>();
        for (RewardCatalog.Item item:SvagaRewards.favorites(a,FakeTwitch.next)) order.add(item.id);
        assertEquals(java.util.Arrays.asList(ids),order);
    }

    @Test public void dragFavoriteAcrossRowsAndReopen() throws Exception {
        favoriteSheet(5);
        assertOrder("coin","r1","r2","r3","r4");
        View first=favorite("Song");
        ScrollView scroll=viewport(first);
        View lastRow=(View)favorite("Reward 4").getParent();
        int y=lastRow.getTop()+40;
        assertTrue(first.performLongClick());
        assertTrue(drag(scroll,first,DragEvent.ACTION_DRAG_STARTED,0,0));
        assertTrue(drag(scroll,first,DragEvent.ACTION_DRAG_LOCATION,300,y));
        SvagaRewards.changed(false);
        advance(1);
        assertSame(first,favorite("Song"));
        assertTrue(drag(scroll,first,DragEvent.ACTION_DROP,300,y));
        drag(scroll,first,DragEvent.ACTION_DRAG_ENDED,0,0);
        advance(1);
        assertOrder("r1","r2","r3","r4","coin");
        assertEquals(0,FakeTwitch.sends.get());
        assertEquals(1,((ViewGroup)favorite("Song").getParent()).indexOfChild(favorite("Song")));
        a.setContentView(new View(a));
        mount(0);
        SvagaRewards.bindSheet(frame);
        View shortcut=(View)Actions.find(frame.getChildAt(1),"Reward 1").getParent().getParent();
        assertEquals(0,((ViewGroup)shortcut.getParent()).indexOfChild(shortcut));
        click("Избранное");
        assertEquals(0,((ViewGroup)favorite("Reward 1").getParent()).indexOfChild(favorite("Reward 1")));
        assertTrue(favorite("Song").performClick());
        assertNotNull(editor(frame));
    }

    @Test public void cancelScrollAndScopeFavoriteOrder() throws Exception {
        favoriteSheet(12);
        View first=favorite("Song");
        ScrollView scroll=viewport(first);
        assertTrue(drag(scroll,first,DragEvent.ACTION_DRAG_STARTED,0,0));
        drag(scroll,first,DragEvent.ACTION_DRAG_LOCATION,180,419);
        advance(64);
        assertTrue(scroll.getScrollY()>0);
        drag(scroll,first,DragEvent.ACTION_DRAG_ENDED,0,0);
        advance(1);
        assertEquals(1f,first.getAlpha(),0.001f);
        assertEquals("coin",SvagaRewards.favorites(a,FakeTwitch.next).get(0).id);
        SvagaRewards.moveFavorite(a,FakeTwitch.next,"r2","coin");
        assertEquals("r2",SvagaRewards.favorites(a,FakeTwitch.next).get(0).id);
        SvagaRewards.toggle(a,"r2");
        SvagaRewards.toggle(a,"r2");
        assertEquals("r2",SvagaRewards.favorites(a,FakeTwitch.next).get(11).id);
        JSONObject other=RewardCatalogSelfCheck.data();
        assertTrue(SvagaRewards.favorites(a,new RewardCatalog("8",other)).isEmpty());
        other.getJSONObject("data").getJSONObject("currentUser").put("id","43");
        assertTrue(SvagaRewards.favorites(a,new RewardCatalog("7",other)).isEmpty());
    }

    @Test public void favoriteUsesNativeIconBoundsAndDimmedCross() throws Exception {
        favoriteSheet(2);
        LinearLayout tile=favorite("Reward 1");
        viewport(tile);
        FrameLayout card=(FrameLayout)tile.getChildAt(0);
        View art=card.getChildAt(0);
        int side=Math.round(24*a.getResources().getDisplayMetrics().density);
        assertEquals(side,art.getWidth());
        assertEquals(side,art.getHeight());
        assertEquals(Math.round(30*a.getResources().getDisplayMetrics().density),art.getTop());
        TextView cross=Actions.find(card,"❌");
        assertNotNull(cross);
        assertEquals(art.getLeft(),cross.getLeft());
        assertEquals(art.getTop(),cross.getTop());
        assertEquals(art.getWidth(),cross.getWidth());
        assertEquals(art.getHeight(),cross.getHeight());
        assertEquals(0xA6000000,((android.graphics.drawable.GradientDrawable)cross.getBackground())
                .getColor().getDefaultColor());
        assertNull(Actions.find(favorite("Song"),"❌"));
        assertTrue(icon(card).performClick());
        assertFalse(SvagaRewards.pinned(a,FakeTwitch.next,"r1"));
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
        aboveAction("400","Отложить за  ◈ 50");
        advance(1000);
        assertNotNull(Actions.find(frame,"Получить за  ◈ 50"));
        assertEquals("draft",editor(frame).getText().toString());
        assertEquals(0,FakeTwitch.sends.get());
    }

    private void assertEqualTabs(String queueLabel) {
        TextView all=Actions.find(frame,"Все");
        TextView favorites=Actions.find(frame,"Избранное");
        TextView queue=Actions.find(frame,queueLabel);
        View row=(View)all.getParent().getParent();
        for (int width : new int[]{320,360,1080}) {
            row.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            for (View tab : new View[]{all,favorites,queue}) {
                assertEquals(width/3.0,tab.getMeasuredWidth(),0.99);
            }
        }
    }

    @Test public void liveCountdownDraftAndInlineQueue() throws Exception {
        sheet(65000);
        assertEqualTabs("В очереди");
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
        assertEqualTabs("В очереди  1");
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
