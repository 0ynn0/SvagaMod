package tv.retwitch.mod.emotes;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static tv.retwitch.mod.SvagaApi.media;
import static tv.retwitch.mod.SvagaApi.str;

/** Only the paint subset of Svaga+ CSS. Never evaluate CSS or HTML from a chat message. */
final class SvagaStyle {
    private static final String COLOR = "#[0-9a-f]{3,8}\\b|rgba?\\([\\d.,\\s]+\\)";
    private static final Pattern RGB = Pattern.compile(COLOR, Pattern.CASE_INSENSITIVE);
    private static final Pattern FILL = Pattern.compile("(?:^|;)\\s*color\\s*:\\s*(" + COLOR + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGE = Pattern.compile("url\\(\\s*['\"]?([^'\"\\s)]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRADIENT = Pattern.compile("(repeating-)?(linear|radial|conic)-gradient\\(([^;]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANGLE = Pattern.compile("(-?[\\d.]+)deg");
    private static final Pattern STOP = Pattern.compile("([\\d.]+)(%|em|px)?");
    private static final Pattern SHADOW = Pattern.compile("drop-shadow\\(((?:rgba?\\([^)]*\\)|[^()])*)\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("-?[\\d.]+");

    static int color(String raw) {
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            s = s.substring(1);
            if (s.length() <= 4) {
                StringBuilder hex = new StringBuilder();
                for (char c : s.toCharArray()) hex.append(c).append(c);
                s = hex.toString();
            }
            if (s.length() != 6 && s.length() != 8) return 0;
            long value = Long.parseLong(s, 16);
            return s.length() == 8 ? NickPaint.rgbaToArgb(value) : 0xff000000 | (int) value;
        }
        if (!s.startsWith("rgb")) return 0;
        String[] parts = s.substring(s.indexOf('(') + 1, s.indexOf(')')).split(",");
        int argb = parts.length > 3 ? component(parts[3], 255) : 255;
        for (int i = 0; i < 3; i++) argb = (argb << 8) | component(parts[i], 1);
        return argb;
    }

    private static int component(String raw, int factor) {
        return Math.max(0, Math.min(255, Math.round(Float.parseFloat(raw.trim()) * factor)));
    }

    static NickPaint parse(JSONObject user) {
        try {
            String css = str(user, "name_css");
            String grad = str(user, "name_gradient");
            if (grad.isEmpty()) grad = css;
            if (grad.length() > 16384 || css.length() > 16384) return null;
            Matcher fill = FILL.matcher(css);
            int base = color(fill.find() ? fill.group(1) : str(user, "name_color"));
            Matcher image = IMAGE.matcher(css);
            String url = image.find() ? media(image.group(1)) : null;
            Matcher g = GRADIENT.matcher(grad);
            NickPaint paint = null;
            while (g.find()) {
                // In layered presets prefer the opaque base to the translucent pattern.
                String content = g.group(3);
                int depth = 1, end = 0;
                for (; end < content.length(); end++) {
                    if (content.charAt(end) == '(') depth++;
                    if (content.charAt(end) == ')' && --depth == 0) break;
                }
                paint = gradient(content.substring(0, end), g.group(1) != null, g.group(2), base);
                if (paint == null || grad.indexOf("gradient(", g.start(3)) < 0) break;
                grad = grad.substring(g.start(3) + end);
                g = GRADIENT.matcher(grad);
            }
            if (paint == null) paint = new NickPaint(false, false, 0, base, null, null);
            paint.imageUrl = url;
            shadows(paint, css, user.optJSONObject("name_effects"));
            return paint.color == 0 && paint.colors == null && url == null && paint.shadows == null ? null : paint;
        } catch (RuntimeException badStyle) {
            return null;
        }
    }

    private static NickPaint gradient(String s, boolean repeat, String kind, int base) {
        Matcher m = RGB.matcher(s);
        ArrayList<Integer> colors = new ArrayList<>();
        ArrayList<Float> offsets = new ArrayList<>();
        float last = -1;
        while (m.find() && colors.size() < 128) {
            int value = color(m.group());
            int comma = s.indexOf(',', m.end());
            Matcher stops = STOP.matcher(s.substring(m.end(), comma == -1 ? s.length() : comma));
            int count = 0;
            while (count < 2 && stops.find()) {
                float n = Float.parseFloat(stops.group(1));
                // Absolute lengths in the presets use a nominal six-em nickname.
                float pos = n / ("em".equals(stops.group(2)) ? 6 : "px".equals(stops.group(2)) ? 96 : 100);
                colors.add(value);
                last = Math.min(1, Math.max(last, pos));
                offsets.add(last);
                count++;
            }
            if (count == 0) { colors.add(value); offsets.add(-1f); }
        }
        int n = colors.size();
        if (n < 2) return null;
        int[] argb = new int[n];
        float[] pos = new float[n];
        int prev = 0;
        for (int i = 0; i < n; i++) {
            argb[i] = colors.get(i);
            float at = offsets.get(i);
            if (at < 0 && i < n - 1) continue;
            pos[i] = at < 0 ? 1 : at;
            for (int j = prev + 1; j < i; j++) pos[j] = pos[prev] + (pos[i] - pos[prev]) * (j - prev) / (i - prev);
            prev = i;
        }
        Matcher angle = ANGLE.matcher(s);
        boolean cone = "conic".equalsIgnoreCase(kind);
        float degrees = angle.find() ? Float.parseFloat(angle.group(1)) % 360 : cone ? 0 : 180;
        NickPaint paint = new NickPaint("radial".equalsIgnoreCase(kind), repeat, degrees, base, argb, pos);
        paint.conic = cone;
        return paint;
    }

    private static void shadows(NickPaint p, String css, JSONObject effects) {
        ArrayList<float[]> layers = new ArrayList<>();
        ArrayList<Integer> colors = new ArrayList<>();
        Matcher m = SHADOW.matcher(css);
        while (m.find() && layers.size() < 10) {
            Matcher rgb = RGB.matcher(m.group(1));
            if (!rgb.find()) continue;
            int color = color(rgb.group());
            Matcher numbers = NUMBER.matcher(rgb.replaceFirst(""));
            float[] values = new float[3];
            for (int i = 0; i < 3 && numbers.find(); i++)
                values[i] = Math.max(-12, Math.min(12, Float.parseFloat(numbers.group())));
            layers.add(values);
            colors.add(color);
        }
        if (effects != null) {
            // CSS can supply just one of the two effects.
            boolean hasStroke = false, hasGlow = false;
            for (float[] layer : layers) {
                if (NickPaint.outline(layer)) hasStroke = true;
                else hasGlow = true;
            }
            float w = (float) Math.min(2, effects.optDouble("stroke_width", 0));
            int stroke = color(str(effects, "stroke_color"));
            if (!hasStroke && w > 0 && stroke != 0) {
                for (float[] sh : new float[][]{{w,0,0},{-w,0,0},{0,w,0},{0,-w,0}}) {
                    layers.add(sh);
                    colors.add(stroke);
                }
            }
            int glow = color(str(effects, "glow_color"));
            if (!hasGlow && glow != 0) {
                layers.add(new float[]{0,0,(float) Math.min(6, effects.optDouble("glow_blur", 6))});
                colors.add(glow);
            }
        }
        if (layers.isEmpty()) return;
        p.shadows = layers.toArray(new float[0][]);
        p.shadowColors = new int[colors.size()];
        for (int i = 0; i < colors.size(); i++) p.shadowColors[i] = colors.get(i);
    }
}
