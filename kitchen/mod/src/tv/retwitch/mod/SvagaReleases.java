package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URL;
import java.util.regex.Pattern;

/** Only the fork publishes updates for this package and signing identity. */
final class SvagaReleases {
    static final String REPO = "0ynn0/SvagaMod";
    static final String HOME = "https://github.com/" + REPO;
    static final String LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String PREFIX = "svaga-";
    private static final String NUMBER = "(0|[1-9][0-9]{0,8})";
    private static final Pattern VERSION = Pattern.compile(NUMBER + "\\." + NUMBER + "\\." + NUMBER);

    private SvagaReleases() {}

    static boolean newer(String candidate, String installed) {
        if (candidate == null || installed == null || !VERSION.matcher(candidate).matches()
                || !VERSION.matcher(installed).matches()) return false;
        return BuildInfo.isNewer(candidate, installed);
    }

    static String apkName(String version) {
        // The archived builds kept their original APK names when we retagged them.
        if (version.matches("0\\.([3-9]|10)\\.0")) return "SvagaMod.apk";
        return "SvagaMod-" + version + ".apk";
    }

    static String download(String version) throws IOException {
        if (!VERSION.matcher(version).matches()) throw new IOException("Invalid SvagaMod version");
        return HOME + "/releases/download/" + PREFIX + version + "/" + apkName(version);
    }

    static boolean assetRedirect(URL url) {
        String host = url.getHost();
        return "https".equals(url.getProtocol()) && url.getUserInfo() == null
                && (url.getPort() == -1 || url.getPort() == 443)
                && ("release-assets.githubusercontent.com".equals(host)
                || "objects.githubusercontent.com".equals(host)
                || "github-releases.githubusercontent.com".equals(host));
    }

    static ModUpdate.Release parse(String body) throws JSONException, IOException {
        JSONObject json = new JSONObject(body);
        String tag = json.getString("tag_name");
        if (!tag.startsWith(PREFIX) || json.getBoolean("draft") || json.getBoolean("prerelease"))
            throw new IOException("Invalid SvagaMod release");
        String version = tag.substring(PREFIX.length());
        String expected = download(version);
        String apk = apkName(version);
        JSONArray assets = json.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!apk.equals(asset.optString("name")) || !"uploaded".equals(asset.optString("state"))) continue;
            String digest = asset.optString("digest");
            long size = asset.getLong("size");
            if (!expected.equals(asset.optString("browser_download_url")) || size <= 0 || size >= (1L << 30)
                    || !digest.matches("sha256:[0-9a-f]{64}")) throw new IOException("Invalid GitHub APK metadata");
            ModUpdate.Release r = new ModUpdate.Release();
            r.version = version;
            r.apk = apk;
            r.sha256 = digest.substring(7);
            r.size = size;
            String notes = json.isNull("body") ? "" : json.optString("body");
            r.notes = notes.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
            return r;
        }
        throw new IOException("Missing " + apk);
    }
}
