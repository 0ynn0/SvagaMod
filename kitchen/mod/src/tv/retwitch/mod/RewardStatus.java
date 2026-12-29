package tv.retwitch.mod;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * A cooldown timer or a cross over a channel points reward's icon. Twitch's card ignores both, its reward
 * model ({@code CommunityPointsReward$Custom}) is read on tap only. The model's stock is right, but its
 * cooldown comes from PubSub alone. The model also lacks the viewer's per-stream redemption count.
 * Fetch both for the whole grid, including rewards that are still in stock for other viewers.
 */
public final class RewardStatus {

    private static final String TAG = "RTRewards";
    private static final int OVERLAY_KEY = 0x7e700d69;
    private static final String GQL = "https://gql.twitch.tv/gql";
    private static final String CLIENT_ID = "kd1unb4b3q4t58fwlpcbzcbnm76a8fp";
    private static final String REWARDS = "communityPointsSettings{customRewards{id isInStock cooldownExpiresAt}}";
    private static final String VIEWER = " self{communityPoints{userRedemptions{userRedemptionsCurrentStream"
            + " reward{id maxPerUserPerStreamSetting{isEnabled maxPerUserPerStream}}}}}";
    private static final long REFRESH_MS = 30_000;

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Open cards, to repaint when the answer comes. Main thread. */
    private static final Set<Tick> TICKS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Runnable REFRESH = RewardStatus::load;
    private static RewardAvailability rewards = RewardAvailability.EMPTY;
    private static int generation;
    private static boolean loading;
    private static long loadedAt;
    private static String channel;
    private static String viewer;

    private RewardStatus() {
    }

    /** Injected at the entry of the reward card's bind (31.9.0 {@code tn9.u}). Never throws. */
    public static void onBind(Object holder, Object row) {
        try {
            RelativeLayout card = (RelativeLayout) value(holder, RelativeLayout.class);
            if (card == null) {
                return;
            }
            if (SvagaRewards.bind(card, row)) {
                Tick previous = (Tick) card.getTag(OVERLAY_KEY);
                if (previous != null) { previous.rewardId = null; previous.cooldown = 0; previous.show(); }
                return;
            }
            Tick tick = (Tick) card.getTag(OVERLAY_KEY);
            Object reward = Toggles.on(Toggles.REWARD_STATUS) ? customReward(row) : null;
            boolean inStock = reward != null && (boolean) reward.getClass().getMethod("isInStock").invoke(reward);
            if (inStock && TwitchAuth.getAuthToken().isEmpty()) reward = null;
            if (tick == null) {
                if (reward == null) {
                    return;
                }
                tick = new Tick(overlay(card));
                card.setTag(OVERLAY_KEY, tick);
                tick.label.addOnAttachStateChangeListener(tick);
            }
            tick.rewardId = reward == null ? null : (String) reward.getClass().getMethod("getId").invoke(reward);
            tick.inStock = inStock;
            String expiry = reward == null || inStock ? null
                    : (String) reward.getClass().getMethod("getCoolDownExpiration").invoke(reward);
            tick.cooldown = expiry == null ? 0 : Instant.parse(expiry).toEpochMilli();
            tick.bind();
        } catch (Throwable t) {
            Log.w(TAG, "onBind failed", t);
            CrashReporter.report(TAG, "onBind failed", t);
        }
    }

    private static Object customReward(Object row) throws Exception {
        Object reward = value(row, Object.class);
        return reward != null && reward.getClass().getName().endsWith("CommunityPointsReward$Custom") ? reward : null;
    }

    /** Do not carry a viewer's limits into another account, channel or opening of the sheet. */
    private static void reset() {
        MAIN.removeCallbacks(REFRESH);
        generation++;
        loading = false;
        loadedAt = 0;
        rewards = RewardAvailability.EMPTY;
        channel = null;
        viewer = null;
    }

    private static void load() {
        String current = ChannelTracker.getCurrentChannelId();
        String token = TwitchAuth.getAuthToken();
        String account = token.isEmpty() ? "" : TwitchAuth.getUserId();
        if (!Objects.equals(current, channel) || !account.equals(viewer)) {
            reset();
            channel = current;
            viewer = account;
            for (Tick tick : new ArrayList<>(TICKS)) tick.show();
        }
        if (current == null || loading || (loadedAt != 0 && SystemClock.elapsedRealtime() - loadedAt < REFRESH_MS)) {
            return;
        }
        loading = true;
        int request = generation;
        new Thread(() -> {
            RewardAvailability loaded = null;
            try {
                loaded = fetch(current, token);
            } catch (Exception e) {
                Log.w(TAG, "rewards not loaded: " + e);
            }
            final RewardAvailability result = loaded;
            MAIN.post(() -> {
                if (request != generation) return;
                loading = false;
                if (!current.equals(ChannelTracker.getCurrentChannelId()) || !token.equals(TwitchAuth.getAuthToken())) {
                    reset();
                } else {
                    loadedAt = SystemClock.elapsedRealtime();
                    if (result != null) rewards = result;
                }
                for (Tick tick : new ArrayList<>(TICKS)) tick.show();
            });
        }, TAG).start();
    }

    private static RewardAvailability fetch(String current, String token) throws Exception {
        boolean signedIn = !token.isEmpty();
        String query = "query($id:ID!){user(id:$id){channel{" + REWARDS + (signedIn ? VIEWER : "") + "}}}";
        String body = new JSONObject().put("query", query)
                .put("variables", new JSONObject().put("id", current)).toString();
        Request.Builder request = new Request.Builder().url(GQL).header("Client-ID", CLIENT_ID)
                .post(RequestBody.create(MediaType.parse("application/json"), body));
        if (signedIn) request.header("Authorization", "OAuth " + token);
        try (Response response = CLIENT.newCall(request.build()).execute()) {
            if (response.isSuccessful()) {
                try {
                    return RewardAvailability.parse(response.body().string());
                } catch (JSONException e) {
                    if (!signedIn) throw e;
                }
            } else if (!signedIn || (response.code() != 401 && response.code() != 403)) {
                throw new IOException("HTTP " + response.code());
            }
        }
        // Keep public cooldowns working if Twitch rejects the session or the viewer fields.
        return fetch(current, "");
    }

    /** The field of exactly this type, the holder's own or an inherited one. */
    static Object value(Object owner, Class<?> type) throws Exception {
        for (Class<?> k = owner.getClass(); k != null; k = k.getSuperclass()) {
            for (Field field : k.getDeclaredFields()) {
                if (field.getType() == type) {
                    field.setAccessible(true);
                    return field.get(owner);
                }
            }
        }
        return null;
    }

    static TextView overlay(RelativeLayout card) {
        Context context = card.getContext();
        int icon = UiHider.id(context, "reward_icon");
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(0, 0);
        params.addRule(RelativeLayout.ALIGN_LEFT, icon);
        params.addRule(RelativeLayout.ALIGN_TOP, icon);
        params.addRule(RelativeLayout.ALIGN_RIGHT, icon);
        params.addRule(RelativeLayout.ALIGN_BOTTOM, icon);
        TextView label = overlayLabel(context);
        card.addView(label, params);
        return label;
    }

    static TextView overlayLabel(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xA6000000);
        background.setCornerRadius(6 * density);
        TextView label = new TextView(context);
        label.setBackground(background);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(0xFFFFFFFF);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(8, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        return label;
    }

    /** Whole seconds up: at 0:00 the reward is back. */
    static String format(long ms) {
        long seconds = (ms + 999) / 1000;
        long hours = seconds / 3600;
        if (hours >= 24) {
            return Strings.pickf("%d д", "%d d", hours / 24);
        }
        return hours > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static final class Tick implements Runnable, View.OnAttachStateChangeListener {
        final TextView label;
        String rewardId;
        boolean inStock;
        /** From the model, set when PubSub told about it. */
        long cooldown;
        long until;

        Tick(TextView label) {
            this.label = label;
        }

        void bind() {
            if (rewardId == null || !label.isAttachedToWindow()) {
                onViewDetachedFromWindow(label);
                label.setVisibility(View.GONE);
                return;
            }
            TICKS.add(this);
            show();
            // Coalesce all cards bound in this frame into one lookup.
            MAIN.removeCallbacks(REFRESH);
            MAIN.post(REFRESH);
        }

        @Override public void onViewAttachedToWindow(View view) {
            bind();
        }

        @Override public void onViewDetachedFromWindow(View view) {
            label.removeCallbacks(this);
            if (TICKS.remove(this) && TICKS.isEmpty()) reset();
        }

        /** Nothing until the answer: no cooldown in the model doesn't mean there is none. */
        void show() {
            label.removeCallbacks(this);
            until = rewards.status(rewardId, inStock, cooldown);
            if (until == RewardAvailability.OUT_OF_STOCK) {
                label.setText("❌");
                label.setVisibility(View.VISIBLE);
            } else {
                run();
            }
        }

        @Override
        public void run() {
            long left = until - System.currentTimeMillis();
            if (left <= 0) {
                label.setVisibility(View.GONE);
                return;
            }
            label.setText(format(left));
            label.setVisibility(View.VISIBLE);
            label.postDelayed(this, (left - 1) % 1000 + 1);
        }
    }
}
