package tv.retwitch.mod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.SeekBar;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Draw on the native seekbar without replacing Twitch's drawable, thumb or touch handling. */
final class VodSeekMarks extends Drawable {
    static final int MUTED = 0xFFFF4655, AVAILABLE = 0xFF31D889;
    private static final Pattern MEDIA = Pattern.compile("/sound-([0-9]{1,20})[?]");
    private static volatile WeakReference<VodSeekMarks> active = new WeakReference<>(null);
    private final SeekBar bar;
    private final Paint paint = new Paint();
    private final float density;
    private final String id;
    private static final byte RED = 1, GREEN = 2;
    private byte[] columns = new byte[0];
    private int alpha = 255;

    private VodSeekMarks(SeekBar bar, String id) {
        this.bar = bar;
        this.id = id;
        density = bar.getResources().getDisplayMetrics().density;
    }

    static void bind(Context context, View decor) {
        String id = ChannelTracker.getCurrentVodId();
        SeekBar found = null;
        if (Toggles.on(Toggles.VOD_UNMUTE) || Toggles.on(Toggles.VOD_MUTED_MARKS)) {
            for (View view : UiHider.findAll(context, decor, "seekbar")) {
                if (view instanceof SeekBar) {
                    found = (SeekBar) view;
                    if (view.isShown()) break;
                }
            }
        }
        // The chat replay hook can be absent, e.g. for a recording without chat.
        if (found != null && id == null) id = playerId(PlayerHook.currentPlayer());
        attach(id == null ? null : found, id);
    }

    static String playerId(Object player) {
        if (player == null) return null;
        try {
            String path = (String) player.getClass().getMethod("getPath").invoke(player);
            if (path == null) return null;
            if (!path.startsWith("#EXTM3U")) return VodDownload.vodIdOf(path);
            Matcher media = MEDIA.matcher(path);
            return media.find() ? media.group(1) : null;
        } catch (Exception unavailable) {
            return null;
        }
    }

    static void attach(SeekBar bar, String id) {
        VodSeekMarks old = active.get();
        if (old == null && bar == null) return;
        if (old != null && old.bar == bar && (old.id == null ? id == null : old.id.equals(id))) {
            old.setBounds(0, 0, bar.getWidth(), bar.getHeight());
            return;
        }
        if (old != null) old.bar.getOverlay().remove(old);
        VodSeekMarks marks = bar == null ? null : new VodSeekMarks(bar, id);
        active = new WeakReference<>(marks);
        if (marks != null) {
            marks.setBounds(0, 0, bar.getWidth(), bar.getHeight());
            bar.getOverlay().add(marks);
        }
    }

    static void refresh() {
        VodSeekMarks marks = active.get();
        if (marks != null) marks.bar.post(marks::invalidateSelf);
    }

    @Override public void draw(Canvas canvas) {
        VodTimeline timeline = VodTimeline.get(id);
        if (timeline == null || timeline.duration <= 0 || timeline.marked.isEmpty()) return;
        int left = bar.getPaddingLeft(), right = bar.getWidth() - bar.getPaddingRight();
        if (right <= left) return;
        float center = (bar.getHeight() + bar.getPaddingTop() - bar.getPaddingBottom()) / 2f;
        float half = 2.5f * density;
        // Resolve subpixel segments before drawing. Never composite a column twice,
        // even when a restored part and a muted part share the same screen pixel.
        int width = right - left;
        if (columns.length != width) columns = new byte[width];
        else Arrays.fill(columns, (byte) 0);
        double scale = width / (double) timeline.duration;
        for (VodTimeline.Part part : timeline.marked.values()) {
            int from = (int) Math.round(part.start * scale);
            int to = (int) Math.round(part.end * scale);
            if (from == to) {
                // Place a subpixel part in its own column, not past the end of its run.
                from = Math.min(width - 1, (int) (part.start * scale));
                to = from + 1;
            }
            byte color = part.restored ? GREEN : RED;
            for (int i = from; i < to; i++) {
                if (columns[i] < color) columns[i] = color;
            }
        }
        boolean rtl = bar.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int save = canvas.save();
        canvas.clipRect(left, 0, right, bar.getHeight());
        if (bar.getThumb() != null) {
            android.graphics.Rect thumb = bar.getThumb().copyBounds();
            thumb.offset(left - bar.getThumbOffset(), bar.getPaddingTop());
            canvas.clipRect(thumb, android.graphics.Region.Op.DIFFERENCE);
        }
        for (int start = 0, end; start < width; start = end) {
            byte color = columns[start];
            end = start + 1;
            while (end < width && columns[end] == color) end++;
            if (color == 0) continue;
            int rgb = color == GREEN ? AVAILABLE : MUTED;
            paint.setColor((alpha << 24) | (rgb & 0x00FFFFFF));
            canvas.drawRect(rtl ? right - end : left + start, center - half,
                    rtl ? right - start : left + end, center + half, paint);
        }
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }
    @Override public int getAlpha() { return alpha; }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
