package tv.retwitch.mod.emotes;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import tv.retwitch.mod.SvagaApi;

/** Run with -ea and org.json before android.jar. Optional arguments: snapshot and preset JSON. */
public final class SvagaSelfCheck {
    public static void main(String[] args) throws Exception {
        assert SvagaChat.login("Ник (Some_Name)").equals("some_name");
        assert SvagaChat.login("Bad: user").isEmpty();
        assert SvagaApi.media("https://svagaplus.com.example.org/x") == null;
        assert SvagaApi.media("http://svagaplus.com/x") == null;
        assert SvagaApi.media("/cdn/img.png").equals("https://svagaplus.com/cdn/img.png");
        assert SvagaApi.nextVote(new JSONObject().put("next_vote_at", "2026-01-01T00:00:00Z")) == 1767225600000L;
        assert SvagaApi.nextVote(new JSONObject().put("next_vote_at", 1767225600)) == 1767225600000L;
        assert SvagaStyle.color("#abc") == 0xffaabbcc;
        assert SvagaStyle.color("rgba(10,20,30,.5)") == 0x800a141e;
        assert SvagaStyle.color("#f00c") == 0xccff0000;
        JSONObject user = new JSONObject().put("badge_ids", new JSONArray("[1,2,3]"))
                .put("tsr_badges", new JSONArray("[{url:'/rating.png'}]"))
                .put("font_preset_id", 9)
                .put("name_css", "background: repeating-linear-gradient(-30deg, #123456 0 25%, rgb(10,20,30) 50%, #fff);"
                        + "filter: drop-shadow(1px 0 0 #111111) drop-shadow(rgb(1,2,3) 0px 0px 4px);");
        JSONObject data = new JSONObject().put("viewers", new JSONObject().put("AbC", user))
                .put("font_presets", new JSONObject("{9:{font_family:'Tiny5'}}"))
                .put("badges", new JSONObject("{1:{url:'/a.png'},2:{active:false,url:'/b.png'},3:{image_url:'/c.gif'}}"));
        SvagaChat.Viewer v = SvagaChat.parse(data).get("abc");
        assert v.badges.size() == 3 && v.badges.contains(SvagaApi.SITE + "/rating.png");
        assert v.font.getString("font_family").equals("Tiny5");
        assert v.paint.repeat && v.paint.angle == -30;
        assert v.paint.colors.length == 4 && v.paint.colors[2] == 0xff0a141e;
        assert v.paint.positions[1] == .25f && v.paint.positions[3] == 1;
        assert v.paint.shadows.length == 2 && v.paint.shadows[1][2] == 4;
        assert SvagaStyle.parse(new JSONObject().put("name_css","background:url(javascript:test)")) == null;
        assert SvagaStyle.parse(new JSONObject().put("name_color","#fff000")).color == 0xfffff000;
        assert SvagaStyle.parse(new JSONObject().put("name_effects",
                new JSONObject("{stroke_width:1,stroke_color:'#ffee33',glow_color:'#333333'}"))).shadows.length == 5;
        if (args.length > 0) {
            JSONObject snapshot = new JSONObject(Files.readString(Paths.get(args[0]))).getJSONObject("data");
            Map<String, SvagaChat.Viewer> users = SvagaChat.parse(snapshot);
            int styled = 0, badges = 0, fonts = 0, lost = 0;
            for (Map.Entry<String, SvagaChat.Viewer> entry : users.entrySet()) {
                SvagaChat.Viewer viewer = entry.getValue();
                if (viewer.paint != null) styled++;
                if (viewer.font != null) fonts++;
                badges += viewer.badges.size();
                JSONObject source = snapshot.getJSONObject("viewers").getJSONObject(entry.getKey());
                if (viewer.paint == null && viewer.font == null && !SvagaApi.str(source, "name_css").isEmpty()) lost++;
            }
            System.out.printf("%d viewers, %d paints, %d badges, %d fonts, %d missing styles%n",
                    users.size(), styled, badges, fonts, lost);
            assert lost == 0;
            JSONArray presets = new JSONObject(Files.readString(Paths.get(args[1]))).getJSONArray("presets");
            for (int i = 0; i < presets.length(); i++) {
                String css = presets.getJSONObject(i).getString("css_value");
                NickPaint p = SvagaStyle.parse(new JSONObject().put("name_css", css));
                assert p != null && (p.colors != null || p.imageUrl != null || p.color != 0) : css;
            }
            System.out.println("Parsed presets: " + presets.length());
        }
        System.out.println("SvagaSelfCheck OK");
    }
}
