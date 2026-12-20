package tv.retwitch.mod;

import java.net.InetSocketAddress;
import java.net.Proxy;

/**
 * Third-party usher-playlist proxies. Selecting one swaps out Twitch's own
 * usher.ttvnw.net request for a request to the proxy's mirror of the same
 * live channel, which is how these community proxies strip/relocate ads
 * and/or unlock qualities Twitch's own edge would otherwise restrict.
 *
 * Providers differ in what they expect as input:
 * <ul>
 *   <li>{@link Kind#CHANNEL_PATH} (Luminous): build their own request from
 *       scratch, keyed by plain channel name --
 *       {@code https://host/playlist/<channel>?query...} with an ordinary
 *       query string. VOD uses the sibling {@code /vod/<videoId>?query...}
 *       endpoint.</li>
 *   <li>{@link Kind#TTV_LOL} (PerfProd / TTV-LOL-PRO): also keyed by plain
 *       channel name, but for <em>live</em> the whole {@code ?query} has to be
 *       percent-encoded <em>into the path</em> --
 *       {@code https://host/playlist/<channel>.m3u8%3Fallow_source%3Dtrue%26...}.
 *       These servers return HTTP 500 for a normal (unencoded) live query
 *       string; the encoded form is the "TTV.LOL API" convention (verified
 *       against {@code lb-*.cdn-perfprod.com}). VOD is simpler: a plain
 *       {@code /vod/<videoId>?query...} with an ordinary query string works.</li>
 *   <li>{@link Kind#URL_SUFFIX} (ReYohoho): expect Twitch's own,
 *       already-built usher URL appended verbatim right after their own
 *       domain. Only the direct ReYohoho entries may receive an account
 *       header, on the master request itself.</li>
 *   <li>{@link Kind#HTTP_PROXY} (TTV LOL PRO 2.x): a plain HTTP proxy
 *       ({@code host:port}) that only accepts {@code CONNECT} to Twitch hosts.
 *       Twitch's own usher request goes through it unchanged, token and all
 *       (TLS end to end, the proxy sees only the host); see
 *       {@link #httpProxy()}. Live only, like the extension itself.</li>
 * </ul>
 */
public enum ProxyBackend {
    DISABLED(Kind.DISABLED, null, null),
    AUTO(Kind.AUTO, null, null),
    // Quality 2.8.19. Prefer distinct networks. The DDG relay is always last in Auto.
    RTE_PROXY4("proxy4"),
    RTE_PROXY7("proxy7"),
    RTE_PROXY5("proxy5"),
    RTE_BACKUP_RO("proxy-backup-ro"),
    RTE_PROXY6("proxy6"),
    RTE_PROXY9("proxy9"),
    RTE_PROXY13("proxy13"),
    RTE_PROXY8("proxy8"),
    RTE_PROXY10("proxy10"),
    RTE_PROXY14("proxy14"),
    RTE_PROXY18("proxy18"),
    RTE_PROXY15("proxy15"),
    RTE_PROXY11("proxy11"),
    RTE_PROXY20("proxy20"),
    RTE_PROXY19("proxy19"),
    RTE_PROXY17("proxy17"),
    RTE_PROXY16(Kind.RELAY, null, "https://proxy16.eventlab.dev/"),
    LUMINOUS_EU(Kind.CHANNEL_PATH, "Luminous (EU)", "https://eu.luminous.dev"),
    LUMINOUS_EU2(Kind.CHANNEL_PATH, "Luminous (EU2)", "https://eu2.luminous.dev"),
    LUMINOUS_AS(Kind.CHANNEL_PATH, "Luminous (AS)", "https://as.luminous.dev"),
    // The rest of lb-* (EU, EU2-5, NA, SA) died by 2026-11: 403 or no answer from every country tried.
    PERFPROD_AS(Kind.TTV_LOL, "PerfProd (AS)", "https://lb-as.cdn-perfprod.com"),
    TTV_LOL_PRO(Kind.HTTP_PROXY, "TTV LOL PRO", "chromium.api.cdn-perfprod.com:2023"),
    CUSTOM(Kind.CUSTOM, null, null);

    private enum Kind {
        DISABLED, AUTO, RELAY, CHANNEL_PATH, TTV_LOL, URL_SUFFIX, HTTP_PROXY, CUSTOM
    }

    /**
     * The {@code ?query} PerfProd/TTV-LOL-PRO servers expect, already
     * percent-encoded so it rides inside the URL path instead of as a real
     * query string (see {@link Kind#TTV_LOL}): {@code ?platform=web&
     * allow_source=true&allow_audio_only=true&fast_bread=true}. A plain,
     * unencoded query returns HTTP 500 from these hosts.
     */
    private static final String TTV_LOL_ENCODED_QUERY =
            "%3Fplatform%3Dweb%26allow_source%3Dtrue%26allow_audio_only%3Dtrue%26fast_bread%3Dtrue";

    /**
     * Fixed provider name (ReYohoho/Luminous/PerfProd hosts) that reads the
     * same in every language. {@code null} for {@link #DISABLED} and
     * {@link #CUSTOM}, whose labels are user-facing prose resolved per
     * device language via {@link #label()}.
     */
    private final String fixedLabel;
    private final Kind kind;
    private final String baseUrl;

    ProxyBackend(String name) {
        this(Kind.URL_SUFFIX, "ReYohoho (" + name + ")", "https://" + name + ".rte.net.ru"
                + ("proxy19".equals(name) ? ":9443/" : "/"));
    }

    static ProxyBackend saved(String name) {
        if (name != null) for (ProxyBackend backend : values()) if (backend.name().equals(name)) return backend;
        return DISABLED;
    }

    ProxyBackend(Kind kind, String fixedLabel, String baseUrl) {
        this.kind = kind;
        this.fixedLabel = fixedLabel;
        this.baseUrl = baseUrl;
    }

    /** Device-language-aware display label for this backend (see {@link Strings}). */
    public String label() {
        switch (kind) {
            case DISABLED:
                return Strings.proxyDisabled();
            case AUTO:
                return Strings.pick("Авто", "Auto");
            case RELAY:
                return Strings.pick("proxy16 · DDG · без OAuth", "proxy16 · DDG · no OAuth");
            case CUSTOM:
                return Strings.proxyCustom();
            default:
                return fixedLabel;
        }
    }

    String shortLabel() {
        return isReYohoho() ? baseUrl.substring("https://".length(), baseUrl.indexOf('.')) : label();
    }

    public boolean needsCustomUrl() {
        return kind == Kind.CUSTOM;
    }

    public boolean isActive() {
        return kind != Kind.DISABLED;
    }

    /**
     * The HTTP proxy usher is fetched through ({@link Kind#HTTP_PROXY}), else null.
     * Unresolved: OkHttp/HttpURLConnection look the host up when connecting, off the main thread.
     */
    public Proxy httpProxy() {
        if (kind != Kind.HTTP_PROXY) {
            return null;
        }
        int colon = baseUrl.lastIndexOf(':');
        return new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(
                baseUrl.substring(0, colon), Integer.parseInt(baseUrl.substring(colon + 1))));
    }

    /**
     * Every active backend but {@link Kind#HTTP_PROXY} supports VOD. Luminous/PerfProd expose a
     * dedicated {@code /vod/<videoId>} endpoint (verified live: it returns a
     * proper {@code #EXTM3U} VOD playlist -- the proxy fetches the VOD access
     * token itself, same as it does for live), and {@link Kind#URL_SUFFIX}
     * (ReYohoho) / {@link Kind#CUSTOM} simply relay whatever usher Uri they're
     * given, live or VOD alike. TTV LOL PRO leaves VODs direct.
     */
    public boolean supportsVod() {
        return isActive() && kind != Kind.HTTP_PROXY;
    }

    /** ReYohoho hosts tunnel arbitrary usher URLs (live + VOD) rather than being ad-proxies; used to group them separately in the picker. */
    public boolean isReYohoho() {
        return kind == Kind.URL_SUFFIX || kind == Kind.RELAY;
    }

    /**
     * Luminous / PerfProd build the master with their own anonymous token, so the playback session isn't the
     * viewer's and Drops don't count. The protected relay also receives no account header.
     */
    public boolean countsDrops() {
        return kind != Kind.CHANNEL_PATH && kind != Kind.TTV_LOL && kind != Kind.RELAY;
    }

    /** Public anti-ad playlist proxies (Luminous / PerfProd / TTV LOL PRO), grouped together in the picker. */
    public boolean isPublicAdProxy() {
        return kind == Kind.CHANNEL_PATH || kind == Kind.TTV_LOL || kind == Kind.HTTP_PROXY;
    }

    String base() {
        return isReYohoho() ? baseUrl : null;
    }

    boolean canAuthorize(String url, boolean privateViewing) {
        return !privateViewing && kind == Kind.URL_SUFFIX
                && url.startsWith(baseUrl + "https://usher.ttvnw.net/");
    }

    boolean validRelay(String marker) {
        return kind != Kind.RELAY || "eventlab-ddg".equals(marker);
    }

    /** Source already has allow_source=true. The slug is a validated Twitch login or numeric VOD id. */
    String masterUrl(String source, String slug, boolean vod, String custom) {
        if (vod && !supportsVod()) return null;
        switch (kind) {
            case CHANNEL_PATH:
                return baseUrl + (vod ? "/vod/" : "/playlist/") + slug
                        + "?allow_source=true&allow_audio_only=true&allow_spectre=false&fast_bread=true&type=any&player=twitchweb";
            case TTV_LOL:
                return vod ? baseUrl + "/vod/" + slug + "?allow_source=true&allow_audio_only=true"
                        : baseUrl + "/playlist/" + slug + ".m3u8" + TTV_LOL_ENCODED_QUERY;
            case URL_SUFFIX:
            case RELAY:
                return baseUrl + source;
            case HTTP_PROXY:
                return source;
            case CUSTOM:
                if (custom == null || custom.trim().isEmpty()) return null;
                String template = custom.trim();
                if (template.contains("{url}") || template.contains("{channel}")) {
                    return template.replace("{url}", source).replace("{channel}", slug);
                }
                return template + (template.endsWith("/") ? "" : "/") + source;
            default:
                return null;
        }
    }
}
