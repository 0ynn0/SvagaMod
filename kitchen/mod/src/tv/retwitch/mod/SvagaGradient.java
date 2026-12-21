package tv.retwitch.mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lossless raw CSS until an explicit edit. Positions use hundredths of a percent. */
final class SvagaGradient {
    static final int LIMIT = 128;
    static final int END = 10000;
    static final String DEFAULT = "linear-gradient(90deg, #9146ff 0%, #00c8ff 100%)";
    static final class Stop {
        int color, at;
        Stop(int argb, int position) { color = argb; at = position; }
    }

    private static final Pattern HEAD = Pattern.compile("(repeating-)?(linear|radial|conic)-gradient[(](.*)[)]");
    private static final Pattern STOP = Pattern.compile("(#[0-9a-f]{3,8}|rgba?[(][0-9., ]+[)])(?:\\s+([0-9]{1,3}(?:[.][0-9]{1,2})?)%)?");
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

    private static int stopColor(String value) {
        if (value.startsWith("#")) return color(value);
        String[] parts = value.substring(value.indexOf('(')+1,value.length()-1).split(",",-1);
        if (parts.length != (value.startsWith("rgba") ? 4 : 3)) throw new IllegalArgumentException();
        int rgb = 0;
        for (int i=0; i<3; i++) {
            int channel = Integer.parseInt(parts[i].trim());
            if (channel<0 || channel>255) throw new IllegalArgumentException();
            rgb = (rgb<<8) | channel;
        }
        float alpha = parts.length==4 ? Float.parseFloat(parts[3].trim()) : 1f;
        if (!(alpha>=0 && alpha<=1)) throw new IllegalArgumentException();
        return (Math.round(255*alpha)<<24) | rgb;
    }

    // Only top-level commas separate stops. rgb()/rgba() have their own commas.
    private static String[] split(String body) {
        ArrayList<String> parts = new ArrayList<>();
        int start=0, depth=0;
        for (int i=0; i<body.length(); i++) {
            char ch = body.charAt(i);
            if (ch=='(') depth++;
            if (ch==')') depth--;
            if (ch==',' && depth==0) {
                parts.add(body.substring(start,i));
                start=i+1;
            }
        }
        parts.add(body.substring(start));
        return parts.toArray(new String[0]);
    }

    static String hex(int color) {
        if ((color>>>24)==255) return "#"+Integer.toHexString(color).substring(2);
        String digits = Integer.toHexString(Integer.rotateLeft(color,8));
        return "#"+"00000000".substring(digits.length())+digits;
    }

    static String number(int hundredths) {
        if (hundredths % 100 == 0) return Integer.toString(hundredths / 100);
        int decimals = hundredths%100;
        return hundredths/100+"."+(decimals<10 ? "0" : "")+(decimals%10==0 ? decimals/10 : decimals);
    }

    // Only the editable subset is imported. Preserve richer CSS in the text editor.
    static SvagaGradient parse(String css) {
        if (css == null || css.length() > 16384) return null;
        Matcher head = HEAD.matcher(css.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
        if (!head.matches()) return null;
        SvagaGradient g = new SvagaGradient();
        g.kind = head.group(2);
        g.repeat = head.group(1) != null;
        String[] parts = split(head.group(3));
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
            try { color = stopColor(m.group(1)); } catch (IllegalArgumentException ex) { return null; }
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

    Stop insert(int at) {
        if (points.size()>=LIMIT) return null;
        int i=0;
        while (i<points.size() && points.get(i).at<=at) i++;
        Stop left=points.get(Math.max(0,i-1)), right=points.get(Math.min(i,points.size()-1));
        float mix = left==right ? 0 : (at-left.at)/(float)(right.at-left.at);
        int color=0;
        for (int offset=0; offset<32; offset+=8) {
            int a=(left.color>>>offset)&255, b=(right.color>>>offset)&255;
            color |= ((int)(a+(b-a)*mix))<<offset;
        }
        Stop point = new Stop(color,at);
        points.add(i,point);
        return point;
    }

    Stop add() {
        if (points.size() >= LIMIT) return null;
        int gap = -1, pos = 0;
        for (int i=0; i<=points.size(); i++) {
            int left = i==0 ? 0 : points.get(i-1).at;
            int right = i==points.size() ? END : points.get(i).at;
            if (right-left > gap) {
                gap = right-left;
                pos = (right+left)/2;
            }
        }
        return insert(pos);
    }

    void reverse() {
        for (Stop p : points) p.at = END - p.at;
        Collections.reverse(points);
    }

    void distribute() {
        for (int i=0; i<points.size(); i++) points.get(i).at = Math.round(i*(float)END/(points.size()-1));
    }

    String css() { return css(null,0); }

    // Render a picker draft without changing a point until the user confirms.
    String css(Stop target, int rgb) {
        StringBuilder text = new StringBuilder(repeat ? "repeating-" : "");
        text.append(kind).append("-gradient(");
        if (kind.equals("radial")) text.append("circle");
        else text.append(kind.equals("conic") ? "from " : "").append(angle).append("deg");
        for (Stop p : points) {
            int color = p==target ? (p.color & 0xff000000) | (rgb & 0xffffff) : p.color;
            text.append(", ").append(hex(color)).append(' ').append(number(p.at)).append('%');
        }
        return text.append(')').toString();
    }
}
