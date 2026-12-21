package tv.retwitch.mod;

import org.json.JSONObject;
import org.json.JSONArray;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class SvagaReleaseSelfCheck {
    private static void reject(JSONObject json) throws Exception {
        try {
            SvagaReleases.parse(json.toString());
            throw new AssertionError("Invalid asset was accepted");
        } catch (IOException expected) {}
    }

    public static void main(String[] args) throws Exception {
        assert SvagaReleases.LATEST.equals("https://api.github.com/repos/0ynn0/SvagaMod/releases/latest");
        String v = "0.5.66-beta-svaga4";
        assert SvagaReleases.newer("0.5.66-beta-svaga5", v);
        assert SvagaReleases.newer("0.5.66-beta-svaga6", "0.5.66-beta-svaga5");
        assert SvagaReleases.newer("0.5.66-beta-svaga7", "0.5.66-beta-svaga6");
        assert SvagaReleases.newer("0.5.66-beta-svaga8", "0.5.66-beta-svaga7");
        assert SvagaReleases.newer("0.5.66-beta-svaga9", "0.5.66-beta-svaga8");
        assert SvagaReleases.newer("0.5.66-beta-svaga10", "0.5.66-beta-svaga9");
        assert SvagaReleases.newer(v, "0.5.66-beta-svaga3");
        assert !SvagaReleases.newer("0.5.66-beta-svaga", v);
        assert !SvagaReleases.newer(v, v);
        assert SvagaReleases.newer("0.5.66-beta-svaga10", v);
        assert SvagaReleases.newer("0.5.66-svaga1", v);
        assert SvagaReleases.newer("0.5.67-beta-svaga1", v);
        assert !SvagaReleases.newer("0.5.67-beta", v);
        assert SvagaReleases.assetRedirect(new URL("https://release-assets.githubusercontent.com/foo"));
        assert !SvagaReleases.assetRedirect(new URL("https://release-assets.githubusercontent.com.example.org/foo"));
        assert !SvagaReleases.assetRedirect(new URL("http://release-assets.githubusercontent.com/foo"));
        String url = "https://github.com/0ynn0/SvagaMod/releases/download/svagamod-" + v + "/SvagaMod.apk";
        String hash = "abc12345".repeat(8);
        JSONObject apk = new JSONObject().put("name","SvagaMod.apk").put("state","uploaded")
                .put("digest","sha256:" + hash).put("size",123).put("browser_download_url",url);
        JSONObject release = new JSONObject().put("tag_name","svagamod-" + v).put("body","<b>notes")
                .put("draft",false).put("prerelease",false).put("assets",new JSONArray().put(apk));
        ModUpdate.Release parsed = SvagaReleases.parse(release.toString());
        assert parsed.version.equals(v) && parsed.sha256.equals(hash) && parsed.size == 123;
        assert parsed.notes.equals("&lt;b&gt;notes") && SvagaReleases.download(parsed.version).equals(url);
        reject(release.put("draft",true));
        reject(release.put("draft",false).put("prerelease",true));
        reject(release.put("prerelease",false).put("tag_name","v0.5.67-beta"));
        release.put("tag_name","svagamod-" + v);
        apk.put("browser_download_url","https://example.org/SvagaMod.apk");
        reject(release);
        apk.put("browser_download_url",url).put("digest","missing");
        reject(release);
        if (args.length > 0) {
            ModUpdate.Release actual = SvagaReleases.parse(Files.readString(Paths.get(args[0])));
            System.out.println(SvagaReleases.download(actual.version) + " " + actual.sha256);
        }
        System.out.println("SvagaMod GitHub updates OK");
    }
}
