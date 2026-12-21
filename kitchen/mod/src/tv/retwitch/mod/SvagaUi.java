package tv.retwitch.mod;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Custom content inside the regular ReTwitch page, including its current palette. */
class SvagaUi {
    final SettingsScreen s;
    final Context c;

    SvagaUi(SettingsScreen screen) {
        s = screen;
        c = s.context;
    }

    static String scoreText(int value, boolean social) {
        return String.format(java.util.Locale.US, social && value > 0 ? "%+,d" : "%,d", value).replace(',', ' ');
    }

    int dp(int n) { return s.dp(n); }

    LinearLayout box(boolean vertical) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    LinearLayout row() {
        LinearLayout v = box(false);
        v.setMinimumHeight(dp(56));
        v.setPadding(dp(16), dp(10), dp(16), dp(10));
        return v;
    }

    void fill(LinearLayout row, View v) {
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
    }

    TextView value(String text) {
        TextView v = s.text(text, 14, s.accentText);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    void link(LinearLayout row, Runnable action) {
        row.setBackground(s.ripple());
        row.setOnClickListener(v -> action.run());
    }

    void primary(String title, Runnable action) {
        TextView save = s.text(title, 15.5f, Color.WHITE);
        save.setGravity(Gravity.CENTER);
        save.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        save.setMinHeight(dp(48));
        save.setBackground(SettingsScreen.rounded(s.accent, dp(14)));
        save.setOnClickListener(v -> action.run());
        s.block(save, 20);
    }

    void gap() { s.block(new View(c), 16); }

    TextView liveName() {
        TextView nick = s.text("",21,s.fg);
        nick.setTypeface(Typeface.DEFAULT_BOLD);
        nick.setGravity(Gravity.CENTER);
        nick.setBackgroundColor(s.surface);
        nick.setPadding(dp(8),dp(10),dp(8),dp(10));
        nick.setContentDescription("Предпросмотр ника");
        return nick;
    }

    TextView chat(String login) {
        LinearLayout card = box(true);
        card.setBackground(SettingsScreen.rounded(s.surface, dp(16)));
        card.setPadding(dp(16), dp(12), dp(16), dp(14));
        card.addView(s.text("В чате Olesha", 13, s.fgDim));
        LinearLayout msg = box(false);
        msg.setPadding(0, dp(6), 0, 0);
        android.widget.ImageView star = s.glyph("ic_sub_star", Color.WHITE, 16);
        star.setBackground(SettingsScreen.rounded(s.accent, dp(4)));
        star.setPadding(dp(2),dp(2),dp(2),dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(18), dp(18));
        lp.rightMargin = dp(5);
        msg.addView(star, lp);
        TextView nick = s.text(login, 17, s.fg);
        nick.setTypeface(Typeface.DEFAULT_BOLD);
        nick.setSingleLine();
        nick.setHorizontallyScrolling(false);
        msg.addView(nick);
        TextView tail = s.text(": Всем привет!", 15, s.fg);
        msg.addView(tail);
        msg.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int limit = Math.max(dp(50), r-l-dp(23)-(int) Math.ceil(tail.getPaint().measureText(tail.getText().toString())));
            if (nick.getMaxWidth()!=limit) nick.setMaxWidth(limit);
        });
        card.addView(msg);
        s.preview(card);
        return nick;
    }

    TextView option(String name, String label, View icon, Runnable click) {
        LinearLayout row = row();
        fill(row, s.text(name, 15.5f, s.fg));
        if (icon != null) row.addView(icon);
        TextView desc = null;
        if (label != null) {
            desc = value(label);
            desc.setMaxWidth(dp(145));
            desc.setPadding(dp(6),0,0,0);
            row.addView(desc);
        }
        row.addView(s.chevron(s.fgDim));
        link(row, click);
        s.addToCard(row);
        return desc;
    }

    View dot(int color) {
        View view = new View(c);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(22),dp(22)));
        android.graphics.drawable.GradientDrawable d = SettingsScreen.rounded(color, dp(11));
        d.setStroke(dp(1), s.fgDim);
        view.setBackground(d);
        return view;
    }

    android.widget.SeekBar slider(String name, int max, int pos, java.util.function.IntFunction<String> format,
            java.util.function.IntConsumer onChange, View icon, Runnable edit) {
        LinearLayout content = box(true);
        content.setPadding(dp(16),dp(8),dp(16),dp(5));
        LinearLayout head = box(false);
        head.setMinimumHeight(dp(36));
        fill(head,s.text(name,15.5f,s.fg));
        if (icon != null) head.addView(icon);
        TextView label = value(format.apply(pos));
        label.setPadding(dp(10),0,0,0);
        head.addView(label);
        if (edit != null) link(head,edit);
        content.addView(head);
        android.widget.SeekBar bar = new android.widget.SeekBar(c);
        bar.setContentDescription(name);
        bar.setMax(max);
        bar.setProgress(pos);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(s.accent));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(s.accent));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(s.fgDim));
        bar.setPadding(dp(8),0,dp(8),0);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
            public void onProgressChanged(android.widget.SeekBar bar, int n, boolean user) {
                label.setText(format.apply(n));
                if (user) onChange.accept(n);
            }
        });
        content.addView(bar,-1,dp(36));
        s.addToCard(content);
        return bar;
    }
}
