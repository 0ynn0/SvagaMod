package tv.retwitch.mod;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the fork publishes updates for this package and signing identity. */
final class SvagaReleases {
    static final String REPO = "0ynn0/SvagaMod";
    static final String HOME = "https://github.com/" + REPO;
    static final String LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final String APK = "SvagaMod.apk";
    private static final String PREFIX = "svagamod-";
    private static final Pattern VERSION = Pattern.compile(
            "([0-9]+)\\.([0-9]+)\\.([0-9]+)(?:-(alpha|beta|rc)(?:[.-]?([0-9]+))?)?-svaga([0-9]+)");

    private SvagaReleases() {}

    private static long[] parts(String version) {
        // The first published APK used an unnumbered tag for svaga3.
        if ("0.5.66-beta-svaga".equals(version)) version += "3";
        Matcher m = VERSION.matcher(version);
        if (!m.matches()) return null;
        String suffix = m.group(4);
        int rank = suffix == null ? 3 : "rc".equals(suffix) ? 2 : "beta".equals(suffix) ? 1 : 0;
        try {
            return new long[]{Long.parseLong(m.group(1)), Long.parseLong(m.group(2)),
                    Long.parseLong(m.group(3)), rank, m.group(5) == null ? 0 : Long.parseLong(m.group(5)),
                    Long.parseLong(m.group(6))};
        } catch (NumberFormatException e) { return null; }
    }

    static boolean newer(String candidate, String installed) {
        long[] a = parts(candidate), b = parts(installed);
        if (a == null || b == null) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) return a[i] > b[i];
        }
        return false;
    }

    static String download(String version) throws IOException {
        if (parts(version) == null) throw new IOException("Invalid SvagaMod version");
        return HOME + "/releases/download/" + PREFIX + version + "/" + APK;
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
        JSONArray assets = json.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!APK.equals(asset.optString("name")) || !"uploaded".equals(asset.optString("state"))) continue;
            String digest = asset.optString("digest");
            long size = asset.getLong("size");
            if (!expected.equals(asset.optString("browser_download_url")) || size <= 0 || size >= (1L << 30)
                    || !digest.matches("sha256:[0-9a-f]{64}")) throw new IOException("Invalid GitHub APK metadata");
            ModUpdate.Release r = new ModUpdate.Release();
            r.version = version;
            r.apk = APK;
            r.sha256 = digest.substring(7);
            r.size = size;
            String notes = json.isNull("body") ? "" : json.optString("body");
            r.notes = notes.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
            return r;
        }
        throw new IOException("Missing SvagaMod.apk");
    }
}
