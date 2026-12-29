package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;

import static tv.retwitch.mod.RewardAvailability.OUT_OF_STOCK;

/** Run with assertions enabled and Android's org.json or its JVM equivalent. */
public final class RewardAvailabilitySelfCheck {
    public static void main(String[] args) throws Exception {
        String expiry = "2030-01-01T00:00:00Z";
        long timer = Instant.parse(expiry).toEpochMilli();
        JSONArray rewards = new JSONArray()
                .put(new JSONObject().put("id", "available").put("isInStock", true))
                .put(new JSONObject().put("id", "sold").put("isInStock", false).put("cooldownExpiresAt", JSONObject.NULL))
                .put(new JSONObject().put("id", "timed").put("isInStock", false).put("cooldownExpiresAt", expiry));
        JSONObject channel = new JSONObject().put("communityPointsSettings", new JSONObject().put("customRewards", rewards));
        JSONObject response = new JSONObject().put("data", new JSONObject().put("user", new JSONObject().put("channel", channel)));

        RewardAvailability guest = RewardAvailability.parse(response.toString());
        assert guest.status("available", true, 0) == 0;
        assert guest.status("sold", false, 0) == OUT_OF_STOCK;
        assert guest.status("timed", false, 0) == timer;
        assert guest.status("timed", false, timer + 1) == timer + 1;
        assert guest.status("timed", true, 0) == 0;

        JSONArray uses = new JSONArray().put(use("available", 2, 2, true)).put(use("timed", 3, 2, true))
                .put(use("below", 1, 2, true)).put(use("disabled", 2, 2, false)).put(use("zero", 1, 0, true))
                .put(JSONObject.NULL).put(new JSONObject().put("reward", JSONObject.NULL));
        JSONObject points = new JSONObject().put("userRedemptions", uses);
        channel.put("self", new JSONObject().put("communityPoints", points));
        RewardAvailability viewer = RewardAvailability.parse(response.toString());
        assert viewer.status("available", true, 0) == OUT_OF_STOCK;
        assert viewer.status("timed", false, timer) == OUT_OF_STOCK;
        assert viewer.status("timed", false, 0) == OUT_OF_STOCK;
        assert viewer.status("below", true, 0) == 0;
        assert viewer.status("disabled", true, 0) == 0;
        assert viewer.status("zero", true, 0) == 0;
        assert viewer.status("other", true, 0) == 0;

        points.put("userRedemptions", new JSONArray().put(use("available", 0, 2, true)));
        RewardAvailability nextStream = RewardAvailability.parse(response.toString());
        assert nextStream.status("available", true, 0) == 0;
        assert nextStream.status("timed", false, 0) == timer;
        channel.put("self", JSONObject.NULL);
        assert RewardAvailability.parse(response.toString()).status("sold", false, 0) == OUT_OF_STOCK;
    }

    private static JSONObject use(String id, int count, int limit, boolean enabled) throws Exception {
        JSONObject setting = new JSONObject().put("isEnabled", enabled).put("maxPerUserPerStream", limit);
        JSONObject reward = new JSONObject().put("id", id).put("maxPerUserPerStreamSetting", setting);
        return new JSONObject().put("reward", reward).put("userRedemptionsCurrentStream", count);
    }
}
