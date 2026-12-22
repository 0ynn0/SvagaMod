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
        if (old != null && old.bar == bar && old.id.equals(id)) {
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
        float scale = (right - left) / (float) timeline.duration;
        boolean rtl = bar.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int save = canvas.save();
        canvas.clipRect(left, 0, right, bar.getHeight());
        if (bar.getThumb() != null) {
            android.graphics.Rect thumb = bar.getThumb().copyBounds();
            thumb.offset(left - bar.getThumbOffset(), bar.getPaddingTop());
            canvas.clipRect(thumb, android.graphics.Region.Op.DIFFERENCE);
        }
        // Adjacent ten-second parts often share a pixel. Paint the confirmed ones last.
        for (int pass = 0; pass < 2; pass++) {
            paint.setColor(pass == 0 ? MUTED : AVAILABLE);
            for (VodTimeline.Part part : timeline.marked.values()) {
                if (part.restored != (pass == 1)) continue;
                float x = rtl ? right - part.end * scale : left + part.start * scale;
                float end = rtl ? right - part.start * scale : left + part.end * scale;
                canvas.drawRect(x, center - half, Math.max(x + 1, end), center + half, paint);
            }
        }
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
