package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * JVM self-check for {@link RnFollowingHook#strip} (hiding and sorting), {@link RnFollowingHook#withAllCategories}
 * and {@link FavoriteChannels#clean}. Build/run like ads/PlaylistSelfCheck, with a real
 * org.json jar first on the classpath (android.jar only has stubs), main class
 * tv.retwitch.mod.RnFollowingSelfCheck.
 */
public final class RnFollowingSelfCheck {

    private static final String SECTIONS = "{\"data\":{\"user\":{\"id\":\"1\","
            + "\"follows\":{\"edges\":[{\"cursor\":\"a\"}]},"
            + "\"followedGames\":{\"nodes\":[{\"id\":\"g\"}]},"
            + "\"viewedVideos\":{\"edges\":[{\"node\":{\"id\":\"v\"}}]},"
            + "\"followedLiveUsers\":{\"edges\":[{\"node\":{\"id\":\"s\"}}]}}}}";
    private static final String OFFLINE = "{\"data\":{\"user\":{\"id\":\"1\",\"follows\":{"
            + "\"pageInfo\":{\"hasNextPage\":true,\"endCursor\":\"c\"},\"edges\":[{\"cursor\":\"a\"}]}},"
            + "\"currentUser\":{\"id\":\"1\",\"followedVideos\":{\"edges\":[]}}}}";

    public static void main(String[] args) throws Exception {
        // #82: different PiP sizes, one stale axis, and legitimate insets/actual split-window dimensions.
        assert LandingTabHook.clippedFeed(1080, 2054, 598, 189, 8, 84);
        assert LandingTabHook.clippedFeed(1080, 2054, 996, 413, 8, 84); // enlarged Pixel PiP
        assert LandingTabHook.clippedFeed(1080, 2000, 1080, 1002, 8, 84); // height-only cut, like S22 screenshot
        assert LandingTabHook.clippedFeed(1080, 2000, 920, 2000, 8, 84);
        assert !LandingTabHook.clippedFeed(1080, 2000, 1078, 1940, 8, 84);
        assert !LandingTabHook.clippedFeed(590, 960, 590, 960, 8, 84);
        assert !LandingTabHook.clippedFeed(1080, 2000, 0, 0, 8, 84);
        // PiP's 598px pages left a 1794px content box; Live stopped at scrollX=714 instead of 1080.
        assert LandingTabHook.shortPager(1080, 1794, 3, 12);
        assert !LandingTabHook.shortPager(1080, 3240, 3, 12);
        assert !LandingTabHook.shortPager(1080, 3222, 3, 12); // rounding/insets, not the PiP viewport
        assert !LandingTabHook.shortPager(598, 1794, 3, 12); // inside PiP
        assert !LandingTabHook.shortPager(590, 1770, 3, 12); // split screen
        assert !LandingTabHook.shortPager(0, 1794, 3, 12);
        assert !LandingTabHook.shortPager(1080, 0, 3, 12);
        assert !LandingTabHook.shortPager(1080, 1080, 1, 12);
        // Nothing of ours: the same instance, not reparsed.
        String other = "{\"data\":{\"user\":{\"follows\":{\"edges\":[{\"cursor\":\"a\"}]}}}}";
        assert RnFollowingHook.strip(other, true, true, true, true) == other;

        JSONObject user = user(RnFollowingHook.strip(SECTIONS, true, false, false, true));
        assert user.getJSONObject("followedGames").getJSONArray("nodes").length() == 0;
        assert user.getJSONObject("viewedVideos").getJSONArray("edges").length() == 1;
        // The live list and hasAnyFollows come from this same answer.
        assert user.getJSONObject("followedLiveUsers").getJSONArray("edges").length() == 1;
        assert user.getJSONObject("follows").getJSONArray("edges").length() == 1;

        user = user(RnFollowingHook.strip(SECTIONS, false, true, true, false));
        assert user.getJSONObject("followedGames").getJSONArray("nodes").length() == 1;
        assert user.getJSONObject("viewedVideos").getJSONArray("edges").length() == 0;
        assert user.getJSONObject("follows").getJSONArray("edges").length() == 1;

        JSONObject follows = user(RnFollowingHook.strip(OFFLINE, false, false, true, false)).getJSONObject("follows");
        assert follows.getJSONArray("edges").length() == 0;
        assert !follows.getJSONObject("pageInfo").getBoolean("hasNextPage");
        assert RnFollowingHook.strip(OFFLINE, true, true, false, true) == OFFLINE;

        // A batch keeps its order and only touches the matching answers.
        String batch = "[" + other + "," + SECTIONS + ",{\"errors\":[]}," + OFFLINE + "]";
        JSONArray out = new JSONArray(RnFollowingHook.strip(batch, true, true, true, false));
        assert out.length() == 4;
        assert out.getJSONObject(0).getJSONObject("data").getJSONObject("user").getJSONObject("follows")
                .getJSONArray("edges").length() == 1;
        assert out.getJSONObject(1).getJSONObject("data").getJSONObject("user").getJSONObject("followedGames")
                .getJSONArray("nodes").length() == 0;
        assert out.getJSONObject(3).getJSONObject("data").getJSONObject("user").getJSONObject("follows")
                .getJSONArray("edges").length() == 0;

        // Null sections (a user with none) stay as they are.
        String nulls = "{\"data\":{\"user\":{\"followedLiveUsers\":{},\"followedGames\":null,\"viewedVideos\":null}}}";
        assert RnFollowingHook.strip(nulls, true, true, true, true) == nulls;

        // Sorted by the shown name, case and accents aside; hiding wins over sorting.
        String games = "{\"data\":{\"user\":{\"followedLiveUsers\":{},\"followedGames\":{\"nodes\":["
                + "{\"id\":\"1\",\"name\":\"zz\",\"displayName\":\"Dota 2\"},"
                + "{\"id\":\"2\",\"name\":\"aa\",\"displayName\":\"the Elder Scrolls\"},"
                + "{\"id\":\"3\",\"name\":\"Blade & Soul\",\"displayName\":\"\"},"
                + "{\"id\":\"4\",\"name\":\"x\",\"displayName\":\"Écran\"}]}}}}";
        JSONArray sorted = user(RnFollowingHook.strip(games, false, false, false, true))
                .getJSONObject("followedGames").getJSONArray("nodes");
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < sorted.length(); i++) {
            order.append(sorted.getJSONObject(i).getString("id"));
        }
        assert order.toString().equals("3142") : order;
        assert RnFollowingHook.strip(games, false, false, false, false) == games;
        assert user(RnFollowingHook.strip(games, true, false, false, true))
                .getJSONObject("followedGames").getJSONArray("nodes").length() == 0;

        // The limit goes into the tab's query only; a batched neighbour with the field stays.
        String request = "[{\"query\":\"query Other { user { followedGames {\\n id } } }\"},"
                + "{\"query\":\"query MwebFollowingTabSections($s: StreamSort) {\\n user {\\n followedGames {\\n nodes\"}]";
        String wide = RnFollowingHook.withAllCategories(request);
        assert wide.contains("query Other { user { followedGames {");
        assert wide.contains("user {\\n followedGames(first: 100) {\\n nodes");
        assert RnFollowingHook.withAllCategories(wide) == wide;
        String unrelated = "{\"query\":\"query Other { followedGames { id } }\"}";
        assert RnFollowingHook.withAllCategories(unrelated) == unrelated;
        assert RnFollowingHook.withAllCategories(null) == null;
        // Actual Following query in Twitch 31.9.0. The separate ContinueWatchingFeedVod requests one.
        String viewedQuery = new JSONObject().put("query", "query MwebFollowingTabSections { user { viewedVideos(first: 5) { edges { node { id } } } } }").toString();
        String otherQuery = new JSONObject().put("query", "query Other { viewedVideos(first: 5) { edges { node { id } } } }").toString();
        String more = RnFollowingHook.withMoreViewed("[" + viewedQuery + "," + otherQuery + "]");
        JSONArray widened = new JSONArray(more);
        assert widened.getJSONObject(0).getString("query").contains("viewedVideos(first: 10)");
        assert widened.getJSONObject(1).getString("query").contains("viewedVideos(first: 5)");
        assert RnFollowingHook.withMoreViewed(more) == more;
        // #167: at most 30 seconds, and never more than 1% of the VOD's length.
        assert RnFollowingHook.finished(7870, 7840);
        assert !RnFollowingHook.finished(7870, 7839);
        assert RnFollowingHook.finished(3600, 3599);
        assert RnFollowingHook.finished(1000, 990);
        assert !RnFollowingHook.finished(1000, 989);
        assert RnFollowingHook.finished(99, 99);
        assert !RnFollowingHook.finished(99, 98);
        assert !RnFollowingHook.finished(0, 0);
        assert !RnFollowingHook.finished(-1, 50);
        assert !RnFollowingHook.finished(7870, -1);
        assert !RnFollowingHook.finished(7870, 0);
        assert RnFollowingHook.finished(7870, 8000);
        String viewed = "{\"data\":{\"user\":{\"followedLiveUsers\":{\"edges\":[]},\"viewedVideos\":{\"edges\":["
                + "{\"node\":{\"id\":\"done\",\"lengthSeconds\":3600,\"self\":{\"viewingHistory\":{\"position\":3570}}}},"
                + "{\"node\":{\"id\":\"almost\",\"lengthSeconds\":3600,\"self\":{\"viewingHistory\":{\"position\":3569}}}},"
                + "{\"node\":{\"id\":\"next\",\"lengthSeconds\":3600,\"self\":{\"viewingHistory\":{\"position\":10}}}}]}}}}";
        JSONArray left = user(RnFollowingHook.strip(viewed, false, false, false, false, true))
                .getJSONObject("viewedVideos").getJSONArray("edges");
        assert left.length() == 2 && left.getJSONObject(0).getJSONObject("node").getString("id").equals("almost") : left;
        assert left.getJSONObject(1).getJSONObject("node").getString("id").equals("next");
        assert RnFollowingHook.strip(viewed, false, false, false, false, false) == viewed;
        JSONObject full = new JSONObject(viewed);
        JSONArray edges = full.getJSONObject("data").getJSONObject("user").getJSONObject("viewedVideos").getJSONArray("edges");
        for (int i = 0; i < 6; i++) edges.put(new JSONObject().put("node", new JSONObject().put("id", i)));
        JSONArray five = user(RnFollowingHook.strip(full.toString(), false, false, false, false, true))
                .getJSONObject("viewedVideos").getJSONArray("edges");
        assert five.length() == 5;
        assert five.getJSONObject(4).getJSONObject("node").getInt("id") == 2;
        String allDone = "{\"data\":{\"user\":{\"followedLiveUsers\":{\"edges\":[]},\"viewedVideos\":{\"edges\":["
                + "{\"node\":{\"id\":\"done\",\"lengthSeconds\":60,\"self\":{\"viewingHistory\":{\"position\":61}}}}]}}}}";
        assert user(RnFollowingHook.strip(allDone, false, false, false, false, true))
                .getJSONObject("viewedVideos").getJSONArray("edges").length() == 0;
        // Favorites from the script: well-formed entries once each, a missing or long name falls back to the login.
        JSONArray favorites = FavoriteChannels.clean(new JSONArray("[{\"id\":\"12\",\"login\":\"lasqa\",\"name\":\"Lasqa\"},"
                + "{\"id\":\"12\",\"login\":\"again\"},{\"id\":\"x1\",\"login\":\"bad\"},"
                + "{\"id\":\"13\",\"login\":\"no spaces\"},5,null,{\"id\":\"14\",\"login\":\"hiimsky\"}]"));
        assert favorites.length() == 2 : favorites;
        assert favorites.getJSONObject(0).getString("name").equals("Lasqa");
        assert favorites.getJSONObject(1).getString("name").equals("hiimsky");
        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i < 300; i++) {
            many.append(i == 0 ? "" : ",").append("{\"id\":\"").append(i).append("\",\"login\":\"c").append(i).append("\"}");
        }
        assert FavoriteChannels.clean(new JSONArray(many.append("]").toString())).length() == 200;
        System.out.println("RnFollowingSelfCheck OK");
    }

    private static JSONObject user(String json) throws Exception {
        return new JSONObject(json).getJSONObject("data").getJSONObject("user");
    }
}
