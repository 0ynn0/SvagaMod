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
    private final TextView live;
    private final java.util.function.BiConsumer<TextView,Integer> render;
    private final Palette field, spectrum;


    SvagaColor(SvagaUi ui, String title, int initial, IntConsumer done) {
        this(ui,title,initial,null,done);
    }

    SvagaColor(SvagaUi ui, String title, int initial,
               java.util.function.BiConsumer<TextView,Integer> render, IntConsumer done) {
        this.ui = ui;
        this.render = render;
        live = ui.liveName();
        Context c = ui.c;
        LinearLayout form = ui.box(true);
        form.setPadding(ui.dp(22),ui.dp(8),ui.dp(22),ui.dp(8));
        LinearLayout head = ui.box(false);
        sample = new View(c);
        head.addView(sample,ui.dp(48),ui.dp(48));
        sample.setContentDescription("Открыть палитру");
        hex = new EditText(c);
        hex.setHint("#RRGGBB");
        hex.setSingleLine();
        hex.setGravity(Gravity.CENTER);
        ui.fill(head,hex);
        form.addView(head);
        LinearLayout picker = ui.box(true);
        field = new Palette(false);
        spectrum = new Palette(true);
        picker.addView(field,-1,ui.dp(185));
        picker.addView(spectrum,-1,ui.dp(44));
        picker.setVisibility(View.GONE);
        form.addView(picker);
        TextView reveal = new TextView(c);
        reveal.setGravity(Gravity.CENTER);
        reveal.setMinHeight(ui.dp(36));
        reveal.setText("Открыть палитру");
        View.OnClickListener toggle = v -> {
            boolean open = picker.getVisibility() != View.VISIBLE;
            picker.setVisibility(open ? View.VISIBLE : View.GONE);
            reveal.setText(open ? "Свернуть палитру" : "Открыть палитру");
            sample.setContentDescription(reveal.getText());
            hex.clearFocus();
        };
        reveal.setOnClickListener(toggle);
        sample.setOnClickListener(toggle);
        form.addView(reveal);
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
        LinearLayout content = ui.box(true);
        if (render != null) content.addView(live,-1,-2);
        content.addView(scroll,-1,-2);
        AlertDialog dialog = new AlertDialog.Builder(c).setTitle(title).setView(content)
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
        if (typed) Color.colorToHSV(color,hsv);
        else hex.setText(SvagaGradient.hex(color));
        for (int i=0; i<3; i++) bars[i].setProgress(Math.round(hsv[i]*(i==0?1:100)));
        field.invalidate();
        spectrum.invalidate();
        sample.setBackground(SettingsScreen.rounded(color,ui.dp(9)));
        for (int i=0; i<3; i++) labels[i].setText(names[i]+"   "+bars[i].getProgress()+(i==0?"°":"%"));
        syncing = false;
        if (render != null) render.accept(live,color);
    }
    private final class Palette extends View {
        private final boolean hue;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int inset = ui.dp(9);

        Palette(boolean hue) {
            super(ui.c);
            this.hue = hue;
            setContentDescription(hue ? "Спектр оттенков" : "Палитра насыщенности и яркости");
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float right = getWidth()-inset, bottom = getHeight()-inset;
            if (right<=inset || bottom<=inset) return;
            android.graphics.Shader.TileMode clamp = android.graphics.Shader.TileMode.CLAMP;
            float x, y;
            if (hue) {
                paint.setShader(new android.graphics.LinearGradient(inset,0,right,0,
                        new int[]{Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED},null,clamp));
                x = inset+(right-inset)*hsv[0]/359;
                y = getHeight()/2f;
            } else {
                int pure = Color.HSVToColor(new float[]{hsv[0],1,1});
                paint.setShader(new android.graphics.LinearGradient(inset,0,right,0,Color.WHITE,pure,clamp));
                canvas.drawRoundRect(inset,inset,right,bottom,ui.dp(6),ui.dp(6),paint);
                paint.setShader(new android.graphics.LinearGradient(0,inset,0,bottom,Color.TRANSPARENT,Color.BLACK,clamp));
                x = inset+(right-inset)*hsv[1];
                y = bottom-(bottom-inset)*hsv[2];
            }
            canvas.drawRoundRect(inset,inset,right,bottom,ui.dp(6),ui.dp(6),paint);
            paint.setShader(null);
            paint.setColor(Color.BLACK);
            canvas.drawCircle(x,y,ui.dp(9),paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x,y,ui.dp(8),paint);
            paint.setColor(Color.HSVToColor(hue ? new float[]{hsv[0],1,1} : hsv));
            canvas.drawCircle(x,y,ui.dp(6),paint);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            int action = e.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            boolean up = action == android.view.MotionEvent.ACTION_UP;
            getParent().requestDisallowInterceptTouchEvent(!up);
            float x = Math.max(0,Math.min(1,(e.getX()-inset)/Math.max(1,getWidth()-2*inset)));
            if (hue) hsv[0] = 359*x;
            else {
                hsv[1] = x;
                hsv[2] = 1-Math.max(0,Math.min(1,(e.getY()-inset)/Math.max(1,getHeight()-2*inset)));
            }
            sync(Color.HSVToColor(hsv),false);
            if (up) performClick();
            return true;
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
