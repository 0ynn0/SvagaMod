package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** HSV, quick colors and an exact CSS hex value share a single draft. */
final class SvagaColor {
    private final float[] hsv = new float[3];
    private final SeekBar[] bars = new SeekBar[3];
    private final TextView[] labels = new TextView[3];
    private final String[] names = {"Оттенок", "Насыщенность", "Яркость"};
    private final View sample;
    private final EditText hex;
    private final SvagaUi ui;
    private boolean syncing;

    SvagaColor(SvagaUi ui, String title, int initial, IntConsumer done) {
        this.ui = ui;
        Context c = ui.c;
        LinearLayout form = ui.box(true);
        form.setPadding(ui.dp(22),ui.dp(8),ui.dp(22),ui.dp(8));
        LinearLayout head = ui.box(false);
        sample = new View(c);
        head.addView(sample,ui.dp(44),ui.dp(36));
        hex = new EditText(c);
        hex.setHint("#RRGGBB");
        hex.setSingleLine();
        hex.setGravity(Gravity.CENTER);
        ui.fill(head,hex);
        form.addView(head);
        LinearLayout palette = ui.box(false);
        for (int color : new int[]{0xffff5353,0xffff9f45,0xffffd75b,0xff37dd93,0xff00c8ff,0xff9146ff,0xffff66c4}) {
            View dot = new View(c);
            dot.setBackground(SettingsScreen.rounded(color,ui.dp(16)));
            dot.setContentDescription(SvagaGradient.hex(color));
            dot.setOnClickListener(v -> hex.setText(SvagaGradient.hex(color)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,ui.dp(30),1);
            lp.setMargins(ui.dp(2),ui.dp(8),ui.dp(2),ui.dp(12));
            palette.addView(dot,lp);
        }
        form.addView(palette);
        for (int i=0; i<3; i++) {
            labels[i] = new TextView(c);
            form.addView(labels[i]);
            SeekBar b = bars[i] = new SeekBar(c);
            form.addView(b,-1,ui.dp(40));
            b.setMax(i==0 ? 359 : 100);
            b.setContentDescription(names[i]);
            final int slot = i;
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
                public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                    if (syncing) return;
                    hsv[slot] = slot == 0 ? progress : progress/100f;
                    sync(Color.HSVToColor(hsv),false);
                }
            });
        }
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence t,int a,int b,int d) {}
            public void onTextChanged(CharSequence t,int a,int b,int d) {}
            public void afterTextChanged(Editable text) {
                if (!syncing && valid()) sync(SvagaGradient.color(text.toString()),true);
            }
        });
        hex.setText(SvagaGradient.hex(initial | 0xff000000));
        android.widget.ScrollView scroll = new android.widget.ScrollView(c);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(c).setTitle(title).setView(scroll)
                .setPositiveButton("Готово",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!valid()) { hex.setError("Укажите #RGB или #RRGGBB"); return; }
            done.accept(SvagaGradient.color(hex.getText().toString()));
            dialog.dismiss();
        });
    }

    private boolean valid() { return hex.getText().toString().trim().matches("#?(?:[a-fA-F0-9]{3}){1,2}"); }

    private void sync(int color, boolean typed) {
        syncing = true;
        if (typed) {
            Color.colorToHSV(color,hsv);
            for (int i=0; i<3; i++) bars[i].setProgress(Math.round(hsv[i]*(i==0?1:100)));
        } else hex.setText(SvagaGradient.hex(color));
        sample.setBackground(SettingsScreen.rounded(color,ui.dp(9)));
        for (int i=0; i<3; i++) labels[i].setText(names[i]+"   "+bars[i].getProgress()+(i==0?"°":"%"));
        syncing = false;
    }
}
