package tv.retwitch.mod;

import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the UUID is used. Chat text is never a network destination. */
final class TributeGiftLinks {
    private static final Pattern LINK = Pattern.compile(
            "(?:https?://|(?<![\\p{L}\\p{N}_/@.:-])t\\.me/)[^\\s<>\"'()\\[\\]{}]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern GIFT = Pattern.compile(
            "gift_([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})", Pattern.CASE_INSENSITIVE);

    private TributeGiftLinks() {}

    static List<String> extract(String text) {
        if (text == null || text.length() > 4096 || !text.toLowerCase(Locale.ROOT).contains("t.me")) {
            return Collections.emptyList();
        }
        List<String> gifts = new ArrayList<>();
        Matcher links = LINK.matcher(text.replace("&amp;", "&"));
        while (links.find()) {
            String link = links.group();
            int end = link.length();
            while (end > 0 && ".,;!?:»".indexOf(link.charAt(end - 1)) >= 0) end--;
            String code = parse(link.substring(0, end));
            if (code != null && !gifts.contains(code)) gifts.add(code);
        }
        return gifts;
    }

    private static String parse(String link) {
        try {
            if (link.regionMatches(true, 0, "t.me/", 0, 5)) link = "https://" + link;
            URI uri = new URI(link);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !("t.me".equalsIgnoreCase(uri.getRawAuthority()) || "t.me:443".equalsIgnoreCase(uri.getRawAuthority()))
                    || !("/tribute/app".equalsIgnoreCase(uri.getRawPath()) || "/tribute/app/".equalsIgnoreCase(uri.getRawPath()))
                    || uri.getRawQuery() == null) return null;
            String code = null;
            for (String item : uri.getRawQuery().split("&")) {
                int eq = item.indexOf('=');
                String name = URLDecoder.decode(eq < 0 ? item : item.substring(0, eq), "UTF-8");
                if (!"startapp".equals(name)) continue;
                if (code != null || eq == -1) return null;
                Matcher gift = GIFT.matcher(URLDecoder.decode(item.substring(eq + 1), "UTF-8"));
                if (!gift.matches()) return null;
                code = gift.group(1).toLowerCase(Locale.ROOT);
            }
            return code;
        } catch (Exception malformed) {
            return null;
        }
    }
}
