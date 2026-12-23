package tv.retwitch.mod;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

import java.lang.ref.WeakReference;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.WeakHashMap;

/** One in-memory catalog per channel visit and account. No changes to the host adapter's item positions. */
final class SvagaRewards {
    private static final int CARD = 0x7e706031, HEADER = 0x7e706032;
    private static final String DEFAULT_TAB = "svaga_reward_default_tab";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<Card> open = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Runnable LOAD = SvagaRewards::load;
    private static WeakReference<View> theatre = new WeakReference<>(null);
    private static RewardCatalog catalog;
    private static final SharedPreferences.OnSharedPreferenceChangeListener ACCOUNT = (prefs,key) -> {
        if (key == null || "authToken_v2".equals(key) || "userIdInt".equals(key)) {
            reset();
            changed(false);
        }
    };
    private static String room, owner;
    private static boolean busy;
    private static long refreshed;
    private static int generation;

    static boolean enabled() {
        Context c = AppContext.get();
        return c != null && Toggles.prefs(c).getBoolean("svaga_reward_tools",true);
    }

    static void settings(SettingsScreen s) {
        s.toggle("Избранное и очередь наград", "Нажмите ☆, чтобы добавить награду в избранное. Во время кулдауна её можно отложить.",
                enabled(), false, on -> {
                    Toggles.prefs(s.context).edit().putBoolean("svaga_reward_tools",on).apply();
                    if (!on) {
                        reset();
                        RewardOrders.cancelAll();
                    } else changed(false);
                });
        s.choice("Вкладка наград по умолчанию",new String[]{"Все","Избранное"},defaultTab(s.context),false,
                index -> Toggles.prefs(s.context).edit().putInt(DEFAULT_TAB,index).apply());
        s.action("Отложенные награды","Просмотреть и отменить заявки на всех каналах",
                () -> s.open("Отложенные награды", page -> page.addToCard(new RewardMenu(page.context,null,
                        Color.luminance(page.fg) > 0.4f))));
    }

    static int defaultTab(Context context) {
        return Toggles.prefs(context).getInt(DEFAULT_TAB,0) == 1 ? 1 : 0;
    }

    static SharedPreferences pins(Context c) {
        return c.getSharedPreferences("svaga_reward_pins",Context.MODE_PRIVATE);
    }

    static String key(RewardCatalog source, String id) {
        return source.account + "." + source.channel + "." + id;
    }

    static boolean bind(RelativeLayout host, Object row) throws Exception {
        Card card = (Card) host.getTag(CARD);
        Object reward = active() ? RewardStatus.value(row,Object.class) : null;
        if (reward == null || !reward.getClass().getName().endsWith("CommunityPointsReward$Custom")
                || bits(row)) {
            if (card != null) card.bind(null,0);
            return false;
        }
        String id = (String)reward.getClass().getMethod("getId").invoke(reward);
        String expiry = (boolean)reward.getClass().getMethod("isInStock").invoke(reward) ? null
                : (String)reward.getClass().getMethod("getCoolDownExpiration").invoke(reward);
        long until = 0;
        if (expiry != null) try { until = Instant.parse(expiry).toEpochMilli(); } catch (Exception ignored) {}
        if (card == null) {
            card = new Card(host);
            host.setTag(CARD,card);
        }
        card.bind(id,until);
        return true;
    }

    private static boolean bits(Object row) throws IllegalAccessException {
        for (java.lang.reflect.Field field : row.getClass().getDeclaredFields()) {
            if (field.getType().getName().endsWith(".RewardPricingType")) {
                field.setAccessible(true);
                return "TYPE_BITS".equals(String.valueOf(field.get(row)));
            }
        }
        return false;
    }

    static void onTheatre(View current) {
        boolean switched = theatre.get()!=current;
        if (switched) theatre = new WeakReference<>(current);
        if (room != null && (switched || !room.equals(ChannelTracker.getCurrentChannelId()))) {
            reset();
            changed(false);
        }
    }

    private static void reset() {
        generation++;
        busy = false;
        refreshed = 0;
        catalog = null;
        room = owner = null;
        MAIN.removeCallbacks(LOAD);
    }

    private static void load() {
        if ((open.isEmpty() && !RewardMenu.hasSheet()) || !active()) return;
        String channel = ChannelTracker.getCurrentChannelId();
        String account = TwitchAuth.getUserId();
        if (channel == null || account.isEmpty()) {
            if (room != null) reset();
            return;
        }
        if (!channel.equals(room) || !account.equals(owner)) {
            reset();
            room = channel;
            TwitchAuth.watchAccount(ACCOUNT);
            owner = account;
        }
        if (busy || refreshed != 0 && SystemClock.elapsedRealtime()-refreshed < 15000) return;
        busy = true;
        int request = generation;
        String token = TwitchAuth.getAuthToken();
        SvagaApi.IO.execute(() -> {
            RewardCatalog loaded = null;
            try {
                loaded = RewardCatalog.fetch(channel,token);
            } catch (Exception e) {
                try { loaded = RewardCatalog.fetch(channel,""); } catch (Exception ignored) {}
            }
            RewardCatalog result = loaded;
            MAIN.post(() -> {
                if (generation != request) return;
                busy = false;
                if (!channel.equals(ChannelTracker.getCurrentChannelId()) || !account.equals(TwitchAuth.getUserId())) {
                    reset();
                    return;
                }
                refreshed = SystemClock.elapsedRealtime();
                if (result != null && (result.account.isEmpty() || account.equals(result.account))) {
                    if (!result.account.isEmpty() && result.sameView(catalog)) return;
                    catalog = result;
                }
                changed(false);
            });
        });
    }

    static void changed(boolean refresh) {
        if (refresh) {
            refreshed = 0;
            MAIN.removeCallbacks(LOAD);
            if (!open.isEmpty() || RewardMenu.hasSheet()) MAIN.postDelayed(LOAD,500);
        }
        for (Card card : new ArrayList<>(open)) card.draw();
        RewardMenu.changed();
    }

    private static int px(View view, int dp) {
        return Math.round(view.getResources().getDisplayMetrics().density*dp);
    }

    static boolean active() {
        return enabled() && !TwitchAuth.getAuthToken().isEmpty();
    }

    static boolean failed() {
        String channel = ChannelTracker.getCurrentChannelId();
        String account = TwitchAuth.getUserId();
        return channel==null || account.isEmpty() || (refreshed!=0 && channel.equals(room)
                && account.equals(owner) && (catalog==null || catalog.account.isEmpty()));
    }

    static void retry() { changed(true); }

    static RewardCatalog current() {
        return active() && catalog != null && !catalog.account.isEmpty()
                && catalog.account.equals(TwitchAuth.getUserId())
                && catalog.channel.equals(ChannelTracker.getCurrentChannelId()) ? catalog : null;
    }

    static void refresh() { MAIN.post(LOAD); }

    static void closed() {
        // Closing the sheet stops polling. Keep the snapshot and any in-flight request
        // for the next open, subject to the same 15 s refresh interval as an open sheet.
        if (open.isEmpty() && !RewardMenu.hasSheet()) MAIN.removeCallbacks(LOAD);
    }

    static long until(RewardCatalog.Item item) {
        long end = item.until;
        for (Card card : open) if (item.id.equals(card.id)) end = Math.max(end,card.nativeUntil);
        for (RewardOrders.Order order : RewardOrders.list(owner,room,item.id)) {
            end = Math.max(end,order.due);
            break;
        }
        return end;
    }

    static boolean pinned(Context context, RewardCatalog source, String id) {
        return pins(context).getBoolean(key(source,id),false);
    }

    private static String orderKey(RewardCatalog source) {
        return "order."+source.account+"."+source.channel;
    }

    // Boolean pins from older versions stay authoritative. Keep temporarily missing
    // rewards in the saved sequence, and append pins without a saved position.
    private static ArrayList<String> order(Context context,RewardCatalog source) {
        SharedPreferences prefs = pins(context);
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString(orderKey(source),"[]"));
            for (int i=0;i<saved.length();i++) {
                String id = saved.optString(i,"");
                if (prefs.getBoolean(key(source,id),false)) ids.add(id);
            }
        } catch (JSONException ignored) { /* Fall back to the catalog order. */ }
        for (String id : source.items.keySet()) {
            if (prefs.getBoolean(key(source,id),false)) ids.add(id);
        }
        return new ArrayList<>(ids);
    }

    static ArrayList<RewardCatalog.Item> favorites(Context context,RewardCatalog source) {
        ArrayList<RewardCatalog.Item> items = new ArrayList<>();
        for (String id : order(context,source)) {
            RewardCatalog.Item item = source.items.get(id);
            if (item!=null) items.add(item);
        }
        return items;
    }

    static void moveFavorite(Context context,RewardCatalog source,String moved,String target) {
        RewardCatalog latest = current();
        if (latest==null || !source.account.equals(latest.account) || !source.channel.equals(latest.channel)
                || !source.stream.equals(latest.stream) || !latest.items.containsKey(moved)
                || !latest.items.containsKey(target)) return;
        ArrayList<String> ids = order(context,latest);
        int from = ids.indexOf(moved), to = ids.indexOf(target);
        if (from<0 || to<0 || from==to) return;
        ids.add(to,ids.remove(from));
        pins(context).edit().putString(orderKey(latest),new JSONArray(ids).toString()).apply();
        changed(false);
    }

    static void toggle(Context context,String id) {
        RewardCatalog source = current();
        if (source == null || !source.items.containsKey(id)) return;
        ArrayList<String> ids = order(context,source);
        boolean add = !ids.remove(id);
        if (add) ids.add(id);
        pins(context).edit().putBoolean(key(source,id),add)
                .putString(orderKey(source),new JSONArray(ids).toString()).apply();
        changed(false);
    }

    // The global layout pass sees the list before the first frame, even when no
    // custom reward has been bound yet. Card attachment is a fallback on other hosts.
    static void bindSheet(View container) {
        if (!(container instanceof FrameLayout) || !container.isShown()) return;
        FrameLayout parent = (FrameLayout)container;
        RewardMenu menu = (RewardMenu)parent.getTag(HEADER);
        if (menu != null && menu.getParent()==parent && menu.ownsGrid(parent)) {
            if (active() != (menu.getVisibility()==View.VISIBLE)) menu.requestRender();
            return;
        }
        if (menu != null) {
            parent.setTag(HEADER,null);
            parent.removeView(menu);
        }
        if (!active() || parent.getChildCount()!=1 || !(parent.getChildAt(0) instanceof ViewGroup)) return;
        install(parent,parent.getChildAt(0));
    }

    private static RewardMenu install(FrameLayout parent,View grid) {
        Context c = parent.getContext();
        View title = grid.findViewById(UiHider.id(c,"reward_title"));
        if (!(title instanceof TextView) && parent.getParent() instanceof View) {
            title = ((View)parent.getParent()).findViewById(UiHider.id(c,"header_title"));
        }
        boolean dark = !(title instanceof TextView)
                || Color.luminance(((TextView)title).getCurrentTextColor()) > 0.4f;
        RewardMenu menu = new RewardMenu(c,grid,dark);
        parent.setTag(HEADER,menu);
        parent.addView(menu,parent.indexOfChild(grid)+1,new FrameLayout.LayoutParams(-1,-1));
        return menu;
    }

    private static RewardMenu sheet(View view,boolean create) {
        int id = UiHider.id(view.getContext(),"copo_rewards_list_container");
        if (id == 0) return null;
        View child = view;
        while (child.getParent() instanceof View) {
            View parent = (View)child.getParent();
            if (parent.getId() == id && parent instanceof FrameLayout) {
                RewardMenu menu = (RewardMenu)parent.getTag(HEADER);
                if (menu != null && menu.getParent()==parent && menu.ownsGrid(parent)) return menu;
                if (!create || !active()) return null;
                if (menu != null) ((FrameLayout)parent).removeView(menu);
                return install((FrameLayout)parent,child);
            }
            child = parent;
        }
        return null;
    }

    private static final class Card implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener, Runnable {
        final TextView label, status, title;
        final RewardIcon star;
        final View tap;
        RewardMenu menu;
        String id;
        long nativeUntil, expiry;

        Card(RelativeLayout host) {
            Context c = host.getContext();
            tap = new View(c);
            host.addView(tap,-1,-1);
            tap.setOnClickListener(v -> details());
            label = RewardStatus.overlay(host);
            label.setOnClickListener(v -> details());
            star = new RewardIcon(c,false);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(px(host,40),px(host,40));
            lp.addRule(RelativeLayout.ALIGN_PARENT_END);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            host.addView(star,lp);
            star.setOnClickListener(v -> toggle(c,id));
            star.addOnAttachStateChangeListener(this);

            View outer = host.getParent() instanceof LinearLayout ? (View)host.getParent() : null;
            View text = outer == null ? null : outer.findViewById(UiHider.id(c,"reward_title"));
            title = text instanceof TextView ? (TextView)text : null;
            status = new TextView(c);
            status.setGravity(Gravity.CENTER);
            status.setSingleLine(true);
            status.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            status.setOnClickListener(v -> details());
            if (title != null) {
                ((LinearLayout)outer).addView(status,-1,px(host,21));
                title.setOnClickListener(v -> details());
            }
        }

        void details() {
            if (menu != null && id != null) menu.details(id);
        }

        void bind(String reward,long until) {
            id = reward;
            if (nativeUntil != until && until > RewardOrders.now()) {
                refreshed = 0;
                RewardMenu.changed();
            }
            nativeUntil = until;
            if (id == null || !star.isAttachedToWindow()) {
                onViewDetachedFromWindow(star);
                hide();
            } else onViewAttachedToWindow(star);
        }

        void hide() {
            label.setVisibility(View.GONE);
            star.setVisibility(View.GONE);
            status.setVisibility(View.GONE);
            tap.setVisibility(View.GONE);
            if (title != null) title.setClickable(false);
        }

        @Override public void onViewAttachedToWindow(View view) {
            if (id == null) return;
            open.add(this);
            menu = sheet(star,false);
            star.getViewTreeObserver().removeOnPreDrawListener(this);
            if (menu==null) star.getViewTreeObserver().addOnPreDrawListener(this);
            draw();
            star.post(() -> {
                if (!star.isAttachedToWindow() || id == null) return;
                menu = sheet(star,true);
                draw();
                load();
            });
        }

        @Override public boolean onPreDraw() {
            star.getViewTreeObserver().removeOnPreDrawListener(this);
            if (menu!=null || id==null || !star.isAttachedToWindow()) return true;
            // Do not change the hierarchy inside RecyclerView binding. In a separate
            // window install before drawing even if the posted callback hasn't run.
            menu = sheet(star,true);
            draw();
            return menu==null || menu.isLaidOut();
        }

        @Override public void onViewDetachedFromWindow(View view) {
            star.getViewTreeObserver().removeOnPreDrawListener(this);
            label.removeCallbacks(this);
            menu = null;
            if (open.remove(this)) closed();
        }

        void draw() {
            label.removeCallbacks(this);
            if (id == null || !active()) { hide(); return; }
            Context c = star.getContext();
            RewardCatalog source = current();
            RewardCatalog.Item item = catalog == null || !catalog.channel.equals(ChannelTracker.getCurrentChannelId())
                    || (source == null && !catalog.account.isEmpty()) ? null : catalog.items.get(id);
            boolean usable = source != null && item != null && menu != null;
            tap.setVisibility(usable ? View.VISIBLE : View.GONE);
            if (title != null) title.setClickable(usable);
            label.setClickable(usable);
            boolean pinned = usable && pinned(c,source,id);
            star.setSelected(pinned);
            star.setContentDescription((pinned ? "Убрать из избранного " : "В избранное ")
                    + (item == null ? "" : item.title));
            star.setVisibility(usable ? View.VISIBLE : View.GONE);
            expiry = item == null ? nativeUntil : until(item);
            boolean sold = item != null && (item.sold || !item.enabled || !item.stock && expiry == 0);
            boolean queued = !RewardOrders.list(owner,room,id).isEmpty();
            label.setVisibility(sold ? View.VISIBLE : View.GONE);
            label.setText(sold ? "❌" : "");
            status.setClickable(usable);
            status.setVisibility(View.GONE);
            boolean dark = title == null || Color.luminance(title.getCurrentTextColor()) > 0.4f;
            if (!sold && expiry > RewardOrders.now()) {
                status.setTextColor(dark ? 0xFFBF94FF : 0xFF772CE8);
                run();
            } else if (item != null) {
                String text = sold ? (item.remaining == 0 ? "Лимит исчерпан" : "Недоступно")
                        : queued ? "В очереди" : RewardMenu.remaining(item);
                status.setText(text);
                status.setTextColor(sold ? (dark ? 0xFFFF747A : 0xFFB31523) : (dark ? 0xFFADADB8 : 0xFF53535F));
                if (!text.isEmpty()) status.setVisibility(View.VISIBLE);
            }
        }

        @Override public void run() {
            long left = expiry - RewardOrders.now();
            if (left <= 0) {
                changed(true);
                return;
            }
            TextView target = title == null ? label : status;
            target.setText("◷  "+RewardMenu.time(left));
            target.setVisibility(View.VISIBLE);
            label.postDelayed(this,(left-1)%1000+1);
        }
    }
}
