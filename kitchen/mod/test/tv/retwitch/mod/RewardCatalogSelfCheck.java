package tv.retwitch.mod;

import org.json.JSONObject;

public final class RewardCatalogSelfCheck {
    static JSONObject data() throws Exception {
        return new JSONObject("{data:{currentUser:{id:'42'},user:{stream:{id:'abc'},channel:{"
                + "self:{communityPoints:{balance:400,userRedemptions:[{reward:{id:'coin'},userRedemptionsCurrentStream:3}]}},"
                + "communityPointsSettings:{customRewards:[{id:'coin',title:'Song',cost:50,prompt:null,isEnabled:true,"
                + "isPaused:false,isUserInputRequired:true,isInStock:true,cooldownExpiresAt:null,"
                + "maxPerUserPerStreamSetting:{isEnabled:true,maxPerUserPerStream:5},"
                + "redemptionsRedeemedCurrentStream:20,maxPerStreamSetting:{isEnabled:true,maxPerStream:35}}]}}}}}");
    }

    static JSONObject reward(JSONObject data) throws Exception {
        return data.getJSONObject("data").getJSONObject("user").getJSONObject("channel")
                .getJSONObject("communityPointsSettings").getJSONArray("customRewards").getJSONObject(0);
    }

    static String response(String fields) throws Exception {
        return RewardCatalog.result(new JSONObject("{data:{redeemCommunityPointsCustomReward:{"+fields+"}}}"));
    }

    public static void main(String[] args) throws Exception {
        JSONObject data = data();
        RewardCatalog initial = new RewardCatalog("7",data);
        RewardCatalog.Item item = initial.items.get("coin");
        assert item.remaining == 2 && !item.sold && item.count().equals("2/5");
        JSONObject mutation = item.mutation("7","Song title").getJSONObject("variables").getJSONObject("input");
        assert mutation.getString("textInput").equals("Song title") && mutation.getInt("cost")==50;
        assert mutation.getString("channelID").equals("7") && mutation.getString("rewardID").equals("coin");
        assert !mutation.getString("transactionID").isEmpty();
        RewardOrders.Order pending = new RewardOrders.Order(initial,item,"Song title",true);
        assert pending.problem(initial)==null;
        reward(data).put("cost",100);
        assert pending.problem(new RewardCatalog("7",data))!=null;
        reward(data).put("cost",50).put("redemptionsRedeemedCurrentStream",35);
        assert new RewardCatalog("7",data).items.get("coin").sold;
        reward(data).put("redemptionsRedeemedCurrentStream",20);
        JSONObject user = data.getJSONObject("data").getJSONObject("user");
        user.getJSONObject("stream").put("id","another");
        assert pending.problem(new RewardCatalog("7",data))!=null;
        user.getJSONObject("stream").put("id","abc");
        JSONObject points = user.getJSONObject("channel").getJSONObject("self").getJSONObject("communityPoints");
        points.getJSONArray("userRedemptions").getJSONObject(0).put("userRedemptionsCurrentStream",5);
        RewardCatalog full = new RewardCatalog("7",data);
        assert full.items.get("coin").sold && full.items.get("coin").count().equals("0/5");
        assert pending.problem(full)!=null;
        points.put("userRedemptions",new org.json.JSONArray());
        assert new RewardCatalog("7",data).items.get("coin").remaining == 5;
        points.remove("userRedemptions");
        assert new RewardCatalog("7",data).items.get("coin").remaining == -1;
        assert pending.problem(new RewardCatalog("7",data))!=null;
        reward(data).getJSONObject("maxPerUserPerStreamSetting").put("isEnabled",false);
        assert pending.problem(new RewardCatalog("7",data))==null;
        points.put("balance",49);
        assert pending.problem(new RewardCatalog("7",data))!=null;
        assert response("error:null,redemption:{id:'done'}").equals("OK");
        assert response("error:null").equals("UNKNOWN");
        assert response("error:{code:'GLOBAL_COOLDOWN'},redemption:null").equals("GLOBAL_COOLDOWN");
        assert response("error:{code:'GLOBAL_COOLDOWN'},redemption:{id:'done'}").equals("UNKNOWN");
        assert RewardCatalog.result(new JSONObject("{}")).equals("UNKNOWN");
        assert RewardCatalog.result(new JSONObject("{errors:[{}],data:{redeemCommunityPointsCustomReward:{error:{code:'GLOBAL_COOLDOWN'}}}}")).equals("UNKNOWN");
        JSONObject style = SvagaEditor.copiedStyle(new JSONObject("{name_preset_id:7,font_preset_id:3,badge_ids:[1],name_css:'color:red'}"));
        assert style.length()==2 && style.getInt("preset_id")==7 && style.getInt("font_preset_id")==3;
        assert SvagaEditor.copiedStyle(new JSONObject("{badge_ids:[3]}")) == null;
    }
}
