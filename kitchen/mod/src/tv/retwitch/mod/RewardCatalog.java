package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Snapshot scoped to a single Twitch account, channel and broadcast. */
final class RewardCatalog {
    private static final String QUERY = "query($id:ID!){currentUser{id} user(id:$id){stream{id} channel{"
            + "communityPointsSettings{customRewards{id title cost prompt backgroundColor image{url} defaultImage{url} isEnabled isPaused isInStock "
            + "isUserInputRequired cooldownExpiresAt maxPerUserPerStreamSetting{isEnabled maxPerUserPerStream} "
            + "maxPerStreamSetting{isEnabled maxPerStream} redemptionsRedeemedCurrentStream}} "
            + "self{communityPoints{balance userRedemptions{reward{id} userRedemptionsCurrentStream}}}}}}";
    private static final String REDEEM = "RedeemCommunityPointsCustomReward";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder().retryOnConnectionFailure(false)
            .followRedirects(false).callTimeout(10, TimeUnit.SECONDS).build();

    final String account, channel, stream;
    final int balance;
    final Map<String, Item> items = new LinkedHashMap<>();

    static final class Item {
        final String id, title, prompt, color, image;
        final boolean input, stock, enabled, sold;
        final long until;
        final int cost, limit, remaining;

        Item(JSONObject reward, Integer used) throws Exception {
            id = reward.getString("id");
            title = reward.getString("title");
            prompt = reward.isNull("prompt") ? null : reward.getString("prompt");
            color = reward.optString("backgroundColor", "#9147FF");
            JSONObject art = reward.optJSONObject("image");
            if (art == null) art = reward.optJSONObject("defaultImage");
            image = art == null ? "" : art.optString("url","");
            cost = reward.getInt("cost");
            input = reward.getBoolean("isUserInputRequired");
            stock = reward.getBoolean("isInStock");
            enabled = reward.getBoolean("isEnabled") && !reward.getBoolean("isPaused");
            until = reward.isNull("cooldownExpiresAt") ? 0
                    : Instant.parse(reward.getString("cooldownExpiresAt")).toEpochMilli();
            limit = limit(reward,"maxPerUserPerStream");
            remaining = used == null || limit == 0 ? -1 : Math.max(0,limit-used);
            int global = limit(reward,"maxPerStream");
            sold = remaining == 0 || global > 0 && reward.optInt("redemptionsRedeemedCurrentStream") >= global;
        }

        private static int limit(JSONObject r, String field) {
            JSONObject setting = r.optJSONObject(field+"Setting");
            return setting != null && setting.optBoolean("isEnabled") ? Math.max(0,setting.optInt(field)) : 0;
        }

        boolean matches(Item other) {
            return other != null && id.equals(other.id) && cost == other.cost && input == other.input
                    && title.equals(other.title) && java.util.Objects.equals(prompt,other.prompt);
        }

        String count() { return remaining < 0 ? "" : remaining + "/" + limit; }

        JSONObject mutation(String channel, String message) throws Exception {
            JSONObject inputObject = new JSONObject().put("channelID",channel).put("rewardID",id)
                    .put("cost",cost).put("title",title).put("prompt",prompt == null ? JSONObject.NULL : prompt)
                    .put("textInput",input ? message : JSONObject.NULL).put("transactionID",UUID.randomUUID().toString());
            return new JSONObject().put("operationName",REDEEM)
                    .put("query","mutation "+REDEEM+"($input: RedeemCommunityPointsCustomRewardInput!)"
                            + "{redeemCommunityPointsCustomReward(input:$input){error{code} redemption{id}}}")
                    .put("variables",new JSONObject().put("input",inputObject));
        }
    }

    RewardCatalog(String channelId, JSONObject body) throws Exception {
        channel = channelId;
        JSONObject data = body.getJSONObject("data"), user = data.getJSONObject("user");
        account = SvagaApi.str(data.optJSONObject("currentUser"),"id");
        stream = SvagaApi.str(user.optJSONObject("stream"),"id");
        JSONObject room = user.getJSONObject("channel");
        JSONObject self = room.optJSONObject("self");
        JSONObject points = self == null ? null : self.optJSONObject("communityPoints");
        JSONArray redemptions = points == null ? null : points.optJSONArray("userRedemptions");
        balance = points == null ? -1 : points.optInt("balance",-1);
        Map<String,Integer> counts = new HashMap<>();
        boolean known = !account.isEmpty() && redemptions != null && !body.has("errors");
        for (int i=0; known && i<redemptions.length(); i++) {
            JSONObject row = redemptions.optJSONObject(i);
            String key = row == null ? "" : SvagaApi.str(row.optJSONObject("reward"),"id");
            if (key.isEmpty() || row.optInt("userRedemptionsCurrentStream",-1)<0) known = false;
            else counts.put(key,row.getInt("userRedemptionsCurrentStream"));
        }
        JSONArray list = room.getJSONObject("communityPointsSettings").getJSONArray("customRewards");
        for (int i=0; i<list.length(); i++) {
            JSONObject reward = list.getJSONObject(i);
            Item item = new Item(reward, known ? counts.getOrDefault(reward.getString("id"),0) : null);
            items.put(item.id,item);
        }
    }

    // Background refreshes should leave a focused editor and scroll position alone.
    boolean sameView(RewardCatalog previous) {
        if (previous == null || !account.equals(previous.account) || !channel.equals(previous.channel)
                || !stream.equals(previous.stream) || balance!=previous.balance || items.size()!=previous.items.size())
            return false;
        for (Item item : items.values()) {
            Item old = previous.items.get(item.id);
            if (!item.matches(old) || item.enabled!=old.enabled || item.stock!=old.stock || item.sold!=old.sold
                    || item.remaining!=old.remaining || item.limit!=old.limit || item.until!=old.until
                    || !item.image.equals(old.image) || !item.color.equals(old.color)) return false;
        }
        return true;
    }

    static RewardCatalog fetch(String channel, String token) throws Exception {
        JSONObject query = new JSONObject().put("query",QUERY).put("variables",new JSONObject().put("id",channel));
        return new RewardCatalog(channel,post(query,token));
    }

    static String redeem(Item item, String channel, String text, String token) throws Exception {
        return result(post(item.mutation(channel,text),token));
    }

    static String result(JSONObject body) {
        JSONObject data = body.optJSONObject("data");
        JSONObject payload = data == null ? null : data.optJSONObject("redeemCommunityPointsCustomReward");
        if (payload == null || body.has("errors") || !payload.has("error")) return "UNKNOWN";
        if (!payload.isNull("error")) {
            if (!payload.isNull("redemption")) return "UNKNOWN";
            String code = SvagaApi.str(payload.optJSONObject("error"), "code");
            return code.isEmpty() || "OK".equals(code) ? "UNKNOWN" : code;
        }
        return SvagaApi.str(payload.optJSONObject("redemption"),"id").isEmpty() ? "UNKNOWN" : "OK";
    }

    private static JSONObject post(JSONObject body, String token) throws Exception {
        Request.Builder request = new Request.Builder().url("https://gql.twitch.tv/gql")
                .header("Client-ID","kd1unb4b3q4t58fwlpcbzcbnm76a8fp");
        if (!token.isEmpty()) request.header("Authorization","OAuth "+token);
        byte[] bytes = body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        // Even a transport-level follow-up must not replay a redemption.
        request.post(new RequestBody() {
            @Override public boolean isOneShot() { return true; }
            @Override public MediaType contentType() { return MediaType.parse("application/json"); }
            @Override public long contentLength() { return bytes.length; }
            @Override public void writeTo(okio.BufferedSink out) throws IOException { out.write(bytes); }
        });
        try (Response response = HTTP.newCall(request.build()).execute()) {
            if (!response.isSuccessful()) throw new IOException("Twitch HTTP "+response.code());
            return new JSONObject(response.body().string());
        }
    }
}
