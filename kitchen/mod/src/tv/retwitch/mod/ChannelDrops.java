package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.lang.reflect.Proxy;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** The native sheet's read-only equivalent of Twitch's Drops & More panel. */
public final class ChannelDrops extends TextView {
    private static final String INVENTORY = "https://www.twitch.tv/drops/inventory";

    public ChannelDrops(Context c, AttributeSet attrs) {
        super(c, attrs);
        setVisibility(Toggles.on(Toggles.CHANNEL_DROPS) ? VISIBLE : GONE);
        setText(Toggles.CHANNEL_DROPS.label());
        setTextSize(16);
        setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        setMinHeight(Math.round(52 * getResources().getDisplayMetrics().density));
        // Older XML sheets inherit their background and text colours from the host.
        TypedArray theme = c.obtainStyledAttributes(new int[]{
                android.R.attr.textColorPrimary, android.R.attr.selectableItemBackground});
        try {
            ColorStateList text = theme.getColorStateList(0);
            if (text != null) setTextColor(text);
            if (theme.hasValue(1)) setBackground(theme.getDrawable(1));
        } finally {
            theme.recycle();
        }
        setOnClickListener(v -> open(c));
    }

    /** Retain the ReTwitch fragment hook. The Compose sheet now renders its own Drops row. */
    public static View wrap(View view) {
        return view;
    }

    public static String nativeTitle() {
        return Toggles.on(Toggles.CHANNEL_DROPS) ? Toggles.CHANNEL_DROPS.label() : null;
    }

    /** The host supplies its Kotlin Function0 interface and Unit instance. */
    public static Object nativeAction(Context c, Class<?> type, Object unit) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "equals": return proxy == args[0];
                case "hashCode": return System.identityHashCode(proxy);
                case "toString": return "ChannelDrops";
                case "invoke":
                    open(c);
                    return unit;
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private static void open(Context c) {
        if (!Toggles.on(Toggles.CHANNEL_DROPS)) return;
        try { show(c); } catch (Throwable t) { CrashReporter.report("RTDrops", "open channel Drops", t); }
    }

    static void show(Context c) {
        String id = ChannelTracker.getCurrentChannelId();
        AlertDialog dialog = new AlertDialog.Builder(c).setTitle(Toggles.CHANNEL_DROPS.label())
                .setMessage(Strings.pick("Загрузка...", "Loading...")).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(Strings.pick("Инвентарь Drops", "Drops inventory"), (d, which) -> {
                    try {
                        c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(INVENTORY)).setPackage(c.getPackageName()));
                    } catch (android.content.ActivityNotFoundException e) { SettingsHook.openLink(c, INVENTORY); }
                }).show();
        if (id == null || id.isEmpty()) {
            dialog.setMessage(Strings.pick("Откройте настройки чата на трансляции", "Open chat settings on a live channel"));
            return;
        }
        try {
            okhttp3.Call call = request(id);
            dialog.setOnDismissListener(d -> call.cancel());
            call.enqueue(new okhttp3.Callback() {
                public void onFailure(okhttp3.Call request, IOException error) {
                    if (!request.isCanceled()) showResult(dialog, null);
                }
                public void onResponse(okhttp3.Call request, Response response) {
                    String result = null;
                    try (Response received = response) {
                        if (received.isSuccessful() && received.body() != null) {
                            result = fromResponse(new JSONObject(received.body().string()));
                        }
                    } catch (Exception e) {
                        android.util.Log.w("RTDrops", "invalid channel rewards response", e);
                    }
                    if (!request.isCanceled()) showResult(dialog, result);
                }
            });
        } catch (Exception e) {
            showResult(dialog, null);
        }
    }

    private static void showResult(AlertDialog dialog, String result) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            if (dialog.isShowing()) dialog.setMessage(result != null ? result :
                    Strings.pick("Не удалось загрузить Drops канала", "Could not load this channel's Drops"));
        });
    }

    private static okhttp3.Call request(String channel) throws org.json.JSONException {
        String token = TwitchAuth.getAuthToken();
        boolean signedIn = token != null && !token.isEmpty();
        String field = signedIn ? "channelDropCampaignsProgress" : "channelDropCampaigns";
        String query = "query($channelID:ID!){" + field + "(channelID:$channelID){name rewardGroups{name rewards{name} leaderboardConfig{reward{name}}"
                + " progressCriteria{requirementType requirements{minutesWatched subs turboSubs} repeatableConfig{repeatableTimes resetIntervalSeconds}}"
                + (signedIn ? " self{status grantCount currentMinutesWatched currentSubs currentTurboSubs}" : "") + "}}}";
        String payload = new JSONObject().put("query", query).put("variables", new JSONObject().put("channelID", channel)).toString();
        Request.Builder request = new Request.Builder().url("https://gql.twitch.tv/gql")
                .header("Client-ID", "kd1unb4b3q4t58fwlpcbzcbnm76a8fp")
                .post(RequestBody.create(MediaType.parse("application/json"), payload));
        if (signedIn) request.header("Authorization", "OAuth " + token);
        return VodDownload.HTTP.newCall(request.build());
    }

    static String fromResponse(JSONObject payload) throws org.json.JSONException {
        JSONObject data = payload.getJSONObject("data");
        String field = data.has("channelDropCampaignsProgress") ? "channelDropCampaignsProgress" : "channelDropCampaigns";
        JSONArray errors = payload.optJSONArray("errors");
        if (data.has(field) && data.isNull(field) && (errors == null || errors.length() == 0)) return describe(new JSONArray());
        return describe(data.getJSONArray(field));
    }

    static String describe(JSONArray campaigns) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < campaigns.length(); i++) {
            JSONObject campaign = campaigns.optJSONObject(i);
            JSONArray groups = campaign == null ? null : campaign.optJSONArray("rewardGroups");
            if (groups == null || groups.length() == 0) continue;
            if (text.length() > 0) text.append("\n\n");
            text.append(campaign.optString("name"));
            for (int j = 0; j < groups.length(); j++) {
                JSONObject group = groups.optJSONObject(j);
                if (group == null) continue;
                JSONArray rewards = group.optJSONArray("rewards");
                StringBuilder names = new StringBuilder();
                for (int k = 0; rewards != null && k < rewards.length(); k++) {
                    JSONObject reward = rewards.optJSONObject(k);
                    if (reward == null || reward.optString("name").isEmpty()) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(reward.optString("name"));
                }
                JSONObject leaderboard = group.optJSONObject("leaderboardConfig");
                JSONObject prize = leaderboard == null ? null : leaderboard.optJSONObject("reward");
                if (names.length() == 0 && prize != null) names.append(prize.optString("name"));
                text.append("\n• ").append(names.length() > 0 ? names.toString() : group.optString("name"));
                JSONObject criteria = group.optJSONObject("progressCriteria");
                JSONObject limits = criteria == null ? null : criteria.optJSONObject("requirements");
                if (limits == null) continue;
                String type = criteria.optString("requirementType");
                String limit, current, unit;
                switch (type) {
                    case "WATCH": limit = "minutesWatched"; current = "currentMinutesWatched"; unit = Strings.pick("мин", "min"); break;
                    case "SUB": limit = "subs"; current = "currentSubs"; unit = Strings.pick("подп.", "subs"); break;
                    case "TURBO": limit = "turboSubs"; current = "currentTurboSubs"; unit = "Turbo"; break;
                    default: continue;
                }
                int goal = limits.optInt(limit);
                if (goal <= 0) continue;
                JSONObject self = group.optJSONObject("self");
                if (self != null) {
                    String status = self.optString("status");
                    if ("CLAIMED".equals(status) || "FULFILLED".equals(status) || "EXPIRED".equals(status)) {
                        String state = "CLAIMED".equals(status) ? Strings.pick("Получено", "Earned")
                                : "EXPIRED".equals(status) ? Strings.pick("Срок истёк", "Expired") : Strings.pick("Можно забрать", "Ready to claim");
                        text.append(" · ").append(state);
                        continue;
                    }
                    JSONObject repeat = criteria.optJSONObject("repeatableConfig");
                    if (repeat != null && repeat.optInt("repeatableTimes") > 1 && !self.isNull("grantCount")) {
                        int total = repeat.optInt("repeatableTimes");
                        int granted = Math.max(0, Math.min(total, self.optInt("grantCount")));
                        boolean daily = repeat.optInt("resetIntervalSeconds") == 86400 && granted < total;
                        text.append(" · ").append(daily ? Strings.pickf("День %d из %d", "Day %d of %d", granted + 1, total)
                                : Strings.pickf("Завершено %d из %d", "Completed %d of %d", granted, total));
                    }
                }
                text.append(" (");
                if (self != null && !self.isNull(current)) text.append(self.optInt(current)).append('/');
                text.append(goal).append(' ').append(unit).append(')');
            }
        }
        return text.length() == 0 ? Strings.pick("На канале сейчас нет активных Drops", "There are no active Drops on this channel") : text.toString();
    }
}
