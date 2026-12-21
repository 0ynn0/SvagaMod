package tv.retwitch.mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lossless raw CSS until an explicit edit. Positions use hundredths of a percent. */
final class SvagaGradient {
    static final int LIMIT = 12;
    static final int END = 10000;
    static final String DEFAULT = "linear-gradient(90deg, #9146ff 0%, #00c8ff 100%)";
    static final class Stop {
        int color, at;
        Stop(int argb, int position) { color = argb; at = position; }
    }

    private static final Pattern HEAD = Pattern.compile("(repeating-)?(linear|radial|conic)-gradient[(](.*)[)]");
    private static final Pattern STOP = Pattern.compile("(#[0-9a-f]{3,8})(?:\\s+([0-9]{1,3}(?:[.][0-9]{1,2})?)%)?");
    final ArrayList<Stop> points = new ArrayList<>();
    String kind;
    int angle;
    boolean repeat;

    static int color(String hex) {
        String h = hex.trim().replaceFirst("^#", "");
        if (!h.matches("[a-fA-F0-9]{3,4}|[a-fA-F0-9]{6}|[a-fA-F0-9]{8}")) throw new IllegalArgumentException();
        if (h.length() <= 4) h = h.replaceAll("(.)", "$1$1");
        if (h.length() == 6) h += "ff";
        return Integer.rotateRight((int) Long.parseLong(h,16),8);
    }

    static String hex(int color) {
        return (color >>> 24) == 255 ? String.format(Locale.US,"#%06x",color & 0xffffff)
                : String.format(Locale.US,"#%08x",Integer.rotateLeft(color,8));
    }

    static String number(int hundredths) {
        if (hundredths % 100 == 0) return Integer.toString(hundredths / 100);
        return String.format(Locale.US,"%.2f",hundredths / 100.0).replaceFirst("0$","");
    }

    // Only the editable subset is imported. Preserve richer CSS in the text editor.
    static SvagaGradient parse(String css) {
        if (css == null || css.length() > 16384) return null;
        Matcher head = HEAD.matcher(css.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
        if (!head.matches()) return null;
        SvagaGradient g = new SvagaGradient();
        g.kind = head.group(2);
        g.repeat = head.group(1) != null;
        String[] parts = head.group(3).split(",", -1);
        int start = 0;
        String first = parts[0].trim();
        boolean cone = g.kind.equals("conic");
        g.angle = cone ? 0 : 180;
        if (g.kind.equals("radial")) {
            if (first.equals("circle")) start++;
        } else if (first.matches((cone ? "from " : "") + "-?[0-9]{1,5}deg")) {
            g.angle = Math.floorMod(Integer.parseInt(first.replace("from ","").replace("deg","")),360);
            start++;
        }
        int count = parts.length - start;
        if (count < 2 || count > LIMIT || cone && g.repeat) return null;
        int previous = 0;
        for (int i=0; i<count; i++) {
            Matcher m = STOP.matcher(parts[i+start].trim());
            if (!m.matches()) return null;
            int color;
            try { color = color(m.group(1)); } catch (IllegalArgumentException ex) { return null; }
            int at = m.group(2) != null ? Math.round(Float.parseFloat(m.group(2))*100)
                    : i == 0 ? 0 : i == count-1 ? END : -1;
            g.points.add(new Stop(color, at));
            if (at < 0) continue;
            int from = g.points.get(previous).at;
            if (at < from || at > END) return null;
            for (int j=previous+1; j<i; j++)
                g.points.get(j).at = from + Math.round((at-from)*(j-previous)/(float)(i-previous));
            previous = i;
        }
        return g;
    }

    void move(Stop point, int at) {
        point.at = Math.max(0, Math.min(END, at));
        Collections.sort(points,(a,b) -> a.at - b.at);
    }

    Stop add() {
        if (points.size() >= LIMIT) return null;
        int gap = -1, index = 0, pos = 0;
        for (int i=0; i<=points.size(); i++) {
            int left = i==0 ? 0 : points.get(i-1).at;
            int right = i==points.size() ? END : points.get(i).at;
            if (right-left > gap) {
                gap = right-left;
                pos = (right+left)/2;
                index = i;
            }
        }
        int a = points.get(Math.max(0,index-1)).color;
        int b = points.get(Math.min(index,points.size()-1)).color;
        Stop added = new Stop((a & b) + (((a ^ b) >>> 1) & 0x7f7f7f7f), pos);
        points.add(index, added);
        return added;
    }

    void reverse() {
        for (Stop p : points) p.at = END - p.at;
        Collections.reverse(points);
    }

    void distribute() {
        for (int i=0; i<points.size(); i++) points.get(i).at = Math.round(i*(float)END/(points.size()-1));
    }

    String css() {
        StringBuilder text = new StringBuilder(repeat ? "repeating-" : "");
        text.append(kind).append("-gradient(");
        if (kind.equals("radial")) text.append("circle");
        else text.append(kind.equals("conic") ? "from " : "").append(angle).append("deg");
        for (Stop p : points) text.append(", ").append(hex(p.color)).append(' ').append(number(p.at)).append('%');
        return text.append(')').toString();
    }
}
