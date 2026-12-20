package tv.retwitch.mod.emotes;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

import tv.retwitch.mod.ChatSettings;
import tv.retwitch.mod.CrashReporter;

/**
 * An immutable slot at the end of Twitch's badge run. The sender survives even when both lists
 * are still loading. Bind and refresh resolve it against the current lists and image cache.
 * Keeping the same text offsets preserves Twitch's name, click and message spans.
 */
final class RteBadgeSpan extends ReplacementSpan {
    private final String sender;
    private final String login;
    private final Drawable[] images;
    private final int size;

    private RteBadgeSpan(String sender, String login, Drawable[] images, int size) {
        this.sender = sender;
        this.login = login;
        this.images = images;
        this.size = size;
    }

    private static RteBadgeSpan resolve(String sender, String login, RteBadgeSpan previous) {
        java.util.List<Drawable> ready = new java.util.ArrayList<>();
        if (login != null) {
            for (String url : SvagaChat.badges(login)) {
                Drawable image = EmoteImageCache.getBadgeIfReady(url);
                if (image != null) ready.add(image);
            }
        } else if (previous == null || ChatSettings.isRteBadgesEnabled()) {
            Drawable staff = EmoteImageCache.getBadgeIfReady(RteBadgeStore.getStaffBadgeUrl(sender));
            Drawable main = EmoteImageCache.getBadgeIfReady(RteBadgeStore.getBadgeUrl(sender));
            if (staff != null) ready.add(staff);
            if (main != null) ready.add(main);
        }
        int size = ready.isEmpty() ? 0 : EmoteChatHook.badgePixels();
        if (previous != null && previous.size == size && ready.equals(java.util.Arrays.asList(previous.images))) {
            return previous;
        }
        return new RteBadgeSpan(sender, login, ready.toArray(new Drawable[0]), size);
    }

    static CharSequence beforeName(CharSequence name, String login) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        out.append("\u200B", resolve(null, login, null), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return new SpannedString(out.append(name));
    }

    static CharSequence append(CharSequence badges, String sender) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (badges != null) out.append(badges);
        out.append("\u200B", resolve(sender, null, null), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return new SpannedString(out);
    }

    static SpannableStringBuilder refresh(Spanned line, SpannableStringBuilder builder) {
        for (RteBadgeSpan slot : line.getSpans(0, line.length(), RteBadgeSpan.class)) {
            RteBadgeSpan updated = resolve(slot.sender, slot.login, slot);
            if (updated == slot) continue;
            if (builder == null) builder = new SpannableStringBuilder(line);
            int start = builder.getSpanStart(slot);
            int end = builder.getSpanEnd(slot);
            if (start < 0 || end <= start) continue;
            builder.removeSpan(slot);
            builder.setSpan(updated, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    void attach(TextView view) {
        for (Drawable image : images) {
            if (image instanceof AnimatedEmoteDrawable) ((AnimatedEmoteDrawable) image).attachBadge(view, this);
        }
    }

    @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        if (size == 0) return 0;
        if (fm != null) {
            Paint.FontMetricsInt font = paint.getFontMetricsInt();
            fm.top = fm.ascent = (font.ascent + font.descent - size) / 2;
            fm.bottom = fm.descent = fm.ascent + size;
        }
        return (size + Math.round(paint.measureText(" "))) * images.length;
    }

    @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
            int top, int baseline, int bottom, Paint paint) {
        if (size == 0) return;
        try {
            // Centre on the font box like Twitch, even on a line with a tall emote.
            float y = baseline + (paint.ascent() + paint.descent() - size) / 2;
            for (Drawable image : images) {
                drawImage(canvas, image, x, y);
                x += size + Math.round(paint.measureText(" "));
            }
        } catch (Throwable t) {
            CrashReporter.report("RTEBadges", "draw badge", t);
        }
    }

    private void drawImage(Canvas canvas, Drawable image, float x, float y) {
        Rect bounds = image.getBounds();
        if (bounds.isEmpty()) return;
        float scale = (float) size / Math.max(bounds.width(), bounds.height());
        int save = canvas.save();
        try {
            canvas.translate(x + (size - bounds.width() * scale) / 2, y + (size - bounds.height() * scale) / 2);
            canvas.scale(scale, scale);
            image.draw(canvas);
        } finally {
            canvas.restoreToCount(save);
        }
    }
}
