package tv.retwitch.mod;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** One authenticated catalog per open rewards sheet. No changes to the host adapter's item positions. */
final class SvagaRewards {
    private static final int CARD = 0x7e706031, HEADER = 0x7e706032;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<Card> open = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Runnable LOAD = SvagaRewards::load;
    private static RewardCatalog catalog;
    private static String room, owner;
    private static boolean busy;
    private static long refreshed;
    private static int generation;

    static boolean enabled() {
        Context c = AppContext.get();
        return c != null && Toggles.prefs(c).getBoolean("svaga_reward_tools",true);
    }

    static void settings(SettingsScreen s) {
        s.toggle("Избранное и очередь наград", "★ открывает закреплённые награды. На карточке видно, сколько осталось.",
                enabled(), false, on -> {
                    Toggles.prefs(s.context).edit().putBoolean("svaga_reward_tools",on).apply();
                    if (!on) RewardOrders.cancelAll();
                });
        s.action("Отложенные награды","Просмотреть и отменить заявки на всех каналах",
                () -> RewardMenu.queue(s.context,null,null));
    }

    static SharedPreferences pins(Context c) {
        return c.getSharedPreferences("svaga_reward_pins",Context.MODE_PRIVATE);
    }

    static String key(RewardCatalog source, String id) {
        return source.account + "." + source.channel + "." + id;
    }

    static boolean bind(RelativeLayout host, Object row) throws Exception {
        Card card = (Card) host.getTag(CARD);
        boolean active = enabled() && !TwitchAuth.getAuthToken().isEmpty();
        Object reward = active ? RewardStatus.value(row,Object.class) : null;
        if (reward == null || !reward.getClass().getName().endsWith("CommunityPointsReward$Custom")) {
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

    private static void reset() {
        generation++;
        busy = false;
        refreshed = 0;
        catalog = null;
        MAIN.removeCallbacks(LOAD);
    }

    private static void load() {
        if (open.isEmpty() || !enabled()) return;
        String channel = ChannelTracker.getCurrentChannelId();
        String account = TwitchAuth.getUserId();
        if (channel == null || !channel.equals(room) || !account.equals(owner)) {
            reset();
            room = channel;
            owner = account;
        }
        if (channel == null || account.isEmpty() || busy
                || refreshed != 0 && SystemClock.elapsedRealtime()-refreshed < 15000) return;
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
                if (result != null && (result.account.isEmpty() || account.equals(result.account))) catalog = result;
                changed(false);
            });
        });
    }

    static void changed(boolean refresh) {
        if (refresh) {
            refreshed = 0;
            MAIN.removeCallbacks(LOAD);
            if (!open.isEmpty()) MAIN.postDelayed(LOAD,500);
        }
        for (Card card : new ArrayList<>(open)) card.draw();
    }

    private static int px(View view, int dp) {
        return Math.round(view.getResources().getDisplayMetrics().density*dp);
    }

    private static void header(View view) {
        Context c = view.getContext();
        int id = UiHider.id(c,"reward_layout_header_parent");
        if (id == 0) return;
        ViewParent ancestor = view.getParent();
        while (ancestor instanceof View) {
            View parent = (View)ancestor;
            if (parent.getId() == UiHider.id(c,"community_points_reward_container")) {
                View found = parent.findViewById(id);
                if (!(found instanceof LinearLayout)) return;
                LinearLayout bar = (LinearLayout)found;
                TextView button = (TextView)bar.getTag(HEADER);
                if (button == null) {
                    button = new TextView(c);
                    button.setTextColor(0xFFFFBD39);
                    button.setTextSize(17);
                    button.setGravity(Gravity.CENTER);
                    button.setPadding(px(view,8),0,px(view,8),0);
                    button.setOnClickListener(v -> show(c,null));
                    bar.addView(button, Math.max(0,bar.getChildCount()-1),
                            new LinearLayout.LayoutParams(-2,px(view,44)));
                    bar.setTag(HEADER,button);
                }
                int queued = RewardOrders.list(owner,room,null).size();
                button.setText(queued == 0 ? "★" : "★  ◷ "+queued);
                button.setContentDescription("Закреплённые награды и очередь");
                button.setVisibility(enabled() ? View.VISIBLE : View.GONE);
                return;
            }
            ancestor = parent.getParent();
        }
    }

    private static void show(Context c, String id) {
        if (catalog == null || !catalog.channel.equals(ChannelTracker.getCurrentChannelId())
                || !catalog.account.equals(TwitchAuth.getUserId()) || (id != null && !catalog.items.containsKey(id))) {
            changed(true);
            android.widget.Toast.makeText(c, "Обновляем награды. Повторите нажатие",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (id == null) RewardMenu.list(c,catalog);
        else RewardMenu.details(c,catalog,catalog.items.get(id));
    }

    private static final class Card implements View.OnAttachStateChangeListener, Runnable {
        final TextView label, tools;
        String id;
        long nativeUntil, expiry;
        boolean timer;

        Card(RelativeLayout host) {
            label = RewardStatus.overlay(host);
            tools = new TextView(host.getContext());
            tools.setTextSize(13);
            tools.setTypeface(Typeface.DEFAULT_BOLD);
            tools.setTextColor(0xFFFFFFFF);
            tools.setGravity(Gravity.CENTER);
            tools.setBackground(SettingsScreen.rounded(0xDC211B32,px(host,10)));
            tools.setMinWidth(px(host,40));
            tools.setSingleLine(true);
            tools.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            tools.setPadding(px(host,6),0,px(host,6),0);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(-2,px(host,32));
            lp.addRule(RelativeLayout.ALIGN_PARENT_END);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            host.addView(tools,lp);
            tools.setOnClickListener(v -> show(v.getContext(),id));
            label.setOnClickListener(v -> show(v.getContext(),id));
            tools.addOnAttachStateChangeListener(this);
        }

        void bind(String reward, long until) {
            id = reward;
            boolean newCooldown = nativeUntil != until && until > System.currentTimeMillis();
            nativeUntil = until;
            if (newCooldown) refreshed = 0;
            if (id == null || !tools.isAttachedToWindow()) {
                onViewDetachedFromWindow(tools);
                label.setVisibility(View.GONE);
                tools.setVisibility(View.GONE);
            } else onViewAttachedToWindow(tools);
        }

        @Override public void onViewAttachedToWindow(View view) {
            if (id == null) return;
            open.add(this);
            draw();
            MAIN.removeCallbacks(LOAD);
            MAIN.post(LOAD);
        }

        @Override public void onViewDetachedFromWindow(View view) {
            label.removeCallbacks(this);
            if (open.remove(this) && open.isEmpty()) reset();
        }

        void draw() {
            label.removeCallbacks(this);
            Context c = tools.getContext();
            RewardCatalog.Item item = catalog == null ? null : catalog.items.get(id);
            boolean pinned = item != null && pins(c).getBoolean(key(catalog,id),false);
            boolean queued = !RewardOrders.list(owner,room,id).isEmpty();
            String count = item == null ? "" : item.count();
            tools.setText((pinned ? "★" : "☆") + (count.isEmpty() ? "" : " "+count) + (queued ? " ◷" : ""));
            tools.setTextColor(pinned ? 0xFFFFD466 : 0xFFFFFFFF);
            tools.setContentDescription("Меню награды" + (item == null ? "" : " " + item.title)
                    + (count.isEmpty() ? "" : ", осталось "+count));
            tools.setVisibility(enabled() ? View.VISIBLE : View.GONE);
            expiry = Math.max(nativeUntil,item == null ? 0 : item.until);
            timer = Toggles.on(Toggles.REWARD_STATUS);
            label.setContentDescription(item == null ? "Меню награды" : "Меню награды "+item.title);
            boolean exhausted = item != null && (item.sold || !item.enabled || !item.stock && expiry == 0);
            if (enabled() && (exhausted || queued || expiry > System.currentTimeMillis())) {
                if (exhausted) {
                    label.setText("❌");
                    label.setVisibility(View.VISIBLE);
                } else if (expiry > System.currentTimeMillis()) run();
                else {
                    label.setText("В очереди");
                    label.setVisibility(View.VISIBLE);
                }
            } else label.setVisibility(View.GONE);
            // Never mutate ancestors in the middle of an Android attach/layout traversal.
            tools.post(() -> { if (tools.isAttachedToWindow() && id != null) header(tools); });
        }

        @Override public void run() {
            long left = expiry - System.currentTimeMillis();
            if (left <= 0) {
                label.setVisibility(View.GONE);
                refreshed = 0;
                MAIN.removeCallbacks(LOAD);
                MAIN.postDelayed(LOAD,300);
                return;
            }
            label.setText(timer ? RewardStatus.format(left) : "◷");
            label.setVisibility(View.VISIBLE);
            label.postDelayed(this,timer ? (left-1)%1000+1 : left);
        }
    }
}
