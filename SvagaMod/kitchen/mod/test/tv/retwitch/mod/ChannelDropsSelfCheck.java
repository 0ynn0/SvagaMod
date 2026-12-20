package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONObject;

/** Run with Android's org.json or its JVM equivalent. */
public final class ChannelDropsSelfCheck {
    public static void main(String[] args) throws Exception {
        JSONObject watch = new JSONObject().put("name", "Watch reward")
                .put("rewards", new JSONArray().put(new JSONObject().put("name", "Channel badge")))
                .put("progressCriteria", new JSONObject().put("requirementType", "WATCH")
                        .put("requirements", new JSONObject().put("minutesWatched", 120))
                        .put("repeatableConfig", new JSONObject().put("repeatableTimes", 4).put("resetIntervalSeconds", 86400)))
                .put("self", new JSONObject().put("grantCount", 1).put("currentMinutesWatched", 35));
        JSONObject sub = new JSONObject().put("name", "Sub reward")
                .put("progressCriteria", new JSONObject().put("requirementType", "SUB")
                        .put("requirements", new JSONObject().put("subs", 2)));
        JSONArray campaigns = new JSONArray().put(new JSONObject().put("name", "Season").put("rewardGroups",
                new JSONArray().put(watch).put(sub)));
        String result = ChannelDrops.describe(campaigns);
        assert result.contains("Season") && result.contains("Channel badge") && result.contains("2 of 4 (35/120") && result.contains("Sub reward (2 ");
        assert !result.contains("0/2") && !result.contains("null");
        String empty = ChannelDrops.describe(new JSONArray());
        assert !empty.isEmpty();
        JSONObject none = new JSONObject("{\"data\":{\"channelDropCampaigns\":null}}");
        assert ChannelDrops.fromResponse(none).equals(empty);
        none.put("errors", new JSONArray().put(new JSONObject().put("message", "unavailable")));
        try {
            ChannelDrops.fromResponse(none);
            throw new AssertionError("A failed query must not look like an empty campaign list");
        } catch (org.json.JSONException expected) { }
    }
}
