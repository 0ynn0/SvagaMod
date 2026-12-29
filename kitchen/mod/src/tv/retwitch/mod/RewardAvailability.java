package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** One channel-points response for the current viewer and stream. */
final class RewardAvailability {
    static final RewardAvailability EMPTY = new RewardAvailability();
    static final long OUT_OF_STOCK = -1;
    private final Map<String, Long> global = new HashMap<>();
    private final Set<String> exhausted = new HashSet<>();

    private RewardAvailability() {
    }

    /** Zero means no overlay, a positive value is a cooldown end in epoch milliseconds. */
    long status(String id, boolean inStock, long cooldown) {
        if (exhausted.contains(id)) return OUT_OF_STOCK;
        if (inStock) return 0;
        return cooldown != 0 ? cooldown : global.getOrDefault(id, 0L);
    }

    static RewardAvailability parse(String json) throws JSONException {
        JSONObject channel = new JSONObject(json).getJSONObject("data").getJSONObject("user").getJSONObject("channel");
        JSONArray list = channel.getJSONObject("communityPointsSettings").getJSONArray("customRewards");
        RewardAvailability result = new RewardAvailability();
        for (int i = 0; i < list.length(); i++) {
            JSONObject reward = list.getJSONObject(i);
            if (!reward.getBoolean("isInStock")) {
                result.global.put(reward.getString("id"), reward.isNull("cooldownExpiresAt") ? OUT_OF_STOCK
                        : Instant.parse(reward.getString("cooldownExpiresAt")).toEpochMilli());
            }
        }

        JSONObject self = channel.optJSONObject("self");
        JSONObject points = self == null ? null : self.optJSONObject("communityPoints");
        JSONArray uses = points == null ? null : points.optJSONArray("userRedemptions");
        for (int i = 0; uses != null && i < uses.length(); i++) {
            JSONObject use = uses.optJSONObject(i);
            JSONObject reward = use == null ? null : use.optJSONObject("reward");
            if (reward == null || reward.isNull("id")) continue;
            JSONObject setting = reward.optJSONObject("maxPerUserPerStreamSetting");
            if (setting == null || !setting.optBoolean("isEnabled")) continue;
            int limit = setting.optInt("maxPerUserPerStream");
            if (limit > 0 && use.optInt("userRedemptionsCurrentStream") >= limit) {
                result.exhausted.add(reward.optString("id"));
            }
        }
        return result;
    }
}
