package tv.retwitch.mod;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import tv.retwitch.mod.SvagaGradient.Stop;

final class SvagaGradientPage extends SvagaUi {
    private static final String[] TYPES = {"Линейный","Радиальный","Конический"};
    private static final String[] KIND = {"linear","radial","conic"};
    private static final String[] SAMPLES = {"Фиолетовый и голубой","Красный и золотой","Голубой и мятный","Розовый, фиолетовый и голубой"};
    private static final String[] COLORS = {"#9146ff, #00c8ff","#ff5353, #ffd75b","#00c8ff, #37dd93","#ff66c4, #9146ff, #00c8ff"};
    private final SvagaEditor editor;
    private final Consumer<String> apply;
    private String css;
    private SvagaGradient g;
    private Stop selected;
    private TextView preview, index;
    private SeekBar position;
    private Rail rail;
    private View chip;
    private boolean oldRepeat;

    static void open(SvagaEditor owner, String original, Consumer<String> apply) {
        SvagaGradientPage[] current = new SvagaGradientPage[1];
        SettingsScreen.show(owner.c,"Градиент",screen -> {
            if (current[0] == null) current[0] = new SvagaGradientPage(screen,owner,original,apply);
            current[0].show();
        },false,null);
    }

    private SvagaGradientPage(SettingsScreen screen, SvagaEditor owner, String original, Consumer<String> apply) {
        super(screen);
        editor = owner;
        this.apply = apply;
        load(original);
    }

    private void load(String value) {
        css = value;
        g = SvagaGradient.parse(css);
        selected = g == null ? null : g.points.get(0);
        oldRepeat = false;
    }

    private void changed() {
        css = g.css();
        editor.gradientPreview(preview,css);
        index.setText("Точка " + (g.points.indexOf(selected)+1) + " из " + g.points.size());
        rail.invalidate();
    }

    private void rebuild() {
        css = g.css();
        s.render(true);
    }

    private void show() {
        s.keepDraft();
        preview = chat(editor.login());
        editor.gradientPreview(preview,css);
        if (g != null) controls();
        else {
            s.hint("Этот CSS сохранён без преобразования. Можно отредактировать его вручную или начать новый градиент.");
            s.action("Открыть конструктор", "Создать новый градиент с двумя точками", () -> {
                load(SvagaGradient.DEFAULT);
                s.render(false);
            });
        }
        s.section("Другие варианты");
        s.action("Готовые градиенты",null,() -> new AlertDialog.Builder(c).setTitle("Готовые градиенты")
                .setItems(SAMPLES,(d,i) -> {
                    load("linear-gradient(90deg, " + COLORS[i] + ")");
                    s.render(false);
                }).setNegativeButton("Отмена",null).show());
        s.action("Изменить CSS",null,this::raw);
        primary("Применить градиент", () -> {
            apply.accept(css);
            s.back();
        });
        s.hint("Изменения появятся в чате после сохранения оформления ника.");
    }

    private void controls() {
        int type = g.kind.equals("radial") ? 1 : g.kind.equals("conic") ? 2 : 0;
        s.strip("Тип градиента", null, TYPES, type, false, n -> {
            if (n == 2) { oldRepeat = g.repeat; g.repeat = false; }
            else if (type == 2) g.repeat = oldRepeat;
            g.kind = KIND[n];
            rebuild();
        });
        if (type != 1) slider("Угол",359,g.angle,n -> n+"°",n -> { g.angle=n; changed(); },
                null,() -> exact("Угол",g.angle,359,true,n -> { g.angle=n; rebuild(); }));
        s.section("Цветовые точки");
        LinearLayout panel = box(true);
        panel.setPadding(dp(6),dp(5),dp(6),0);
        rail = new Rail(this,g,this);
        panel.addView(rail,-1,dp(58));
        LinearLayout tools = box(false);
        index = value("Точка " + (g.points.indexOf(selected)+1) + " из " + g.points.size());
        index.setGravity(Gravity.CENTER);
        tools.addView(button("‹","Предыдущая точка",() -> cycle(-1)),dp(48),dp(48));
        fill(tools,index);
        tools.addView(button("›","Следующая точка",() -> cycle(1)),dp(48),dp(48));
        panel.addView(tools);
        LinearLayout actions = box(false);
        if (g.points.size()<SvagaGradient.LIMIT) {
            TextView add = button("+ Добавить точку","Добавить точку",() -> {
                selected = g.add();
                rebuild();
            });
            add.setTextSize(15);
            add.setTextColor(android.graphics.Color.WHITE);
            add.setBackground(SettingsScreen.rounded(s.accent,dp(12)));
            add.setMinHeight(dp(44));
            fill(actions,add);
        }
        if (g.points.size()>2) {
            TextView remove = button("Удалить","Удалить точку",() -> {
                int old = g.points.indexOf(selected);
                g.points.remove(selected);
                selected = g.points.get(Math.max(0,old-1));
                rebuild();
            });
            remove.setTextSize(15);
            remove.setTextColor(0xffeb5757);
            actions.addView(remove,dp(100),dp(44));
        }
        actions.setPadding(dp(8),dp(4),dp(8),dp(12));
        panel.addView(actions);
        index.setOnClickListener(v -> selectPoint());
        s.addToCard(panel);
        chip = dot(selected.color);
        option("Цвет точки",SvagaGradient.hex(selected.color | 0xff000000),chip,
                () -> new SvagaColor(this,"Цвет точки",selected.color,
                        (nick,rgb) -> editor.gradientPreview(nick,g.css(selected,rgb)), v -> {
                    selected.color = (v & 0xffffff) | (selected.color & 0xff000000);
                    rebuild();
                }));
        position = slider("Позиция",10000,selected.at,n -> SvagaGradient.number(n)+"%", n -> {
            g.move(selected,Math.round(n/100f)*100);
            position.setProgress(selected.at);
            changed();
        },null,() -> exact("Позиция, %",Math.round(selected.at/100f),100,false,n -> {g.move(selected,n*100); rebuild();}));
        slider("Непрозрачность",100,Math.round((selected.color>>>24)*100f/255),n -> n+"%",n -> {
            selected.color = (Math.round(n*255f/100)<<24) | (selected.color & 0xffffff);
            chip.setBackground(dot(selected.color).getBackground());
            changed();
        },null,null);
        s.hint("Коснитесь свободного места на шкале, чтобы добавить точку. Перетащите её или задайте позицию числом.");
        s.action("Все точки", "Выбрать цвет даже на совпадающих позициях", this::selectPoint);
        if (g.points.size()<SvagaGradient.LIMIT) s.action("Дублировать точку","Для резкой границы между цветами",() -> {
            Stop copy = new Stop(selected.color,selected.at);
            g.points.add(g.points.indexOf(selected)+1,copy);
            selected = copy;
            rebuild();
        });
        s.action("Распределить равномерно",null,() -> { g.distribute(); rebuild(); });
        s.action("Развернуть градиент",null,() -> { g.reverse(); rebuild(); });
        if (type != 2) s.toggle("Повторять градиент","Период задают крайние точки",g.repeat,false,on -> {
            g.repeat = on;
            changed();
        });
    }

    private void selectPoint() {
        String[] labels = new String[g.points.size()];
        for (int i=0;i<labels.length;i++) {
            Stop p = g.points.get(i);
            labels[i] = (i+1)+"   ·   "+SvagaGradient.number(p.at)+"%   ·   "+SvagaGradient.hex(p.color);
        }
        new AlertDialog.Builder(c).setTitle("Все точки")
                .setSingleChoiceItems(labels,g.points.indexOf(selected),(d,i) -> {
                    d.dismiss();
                    selected = g.points.get(i);
                    s.render(true);
                }).setNegativeButton("Отмена",null).show();
    }

    private TextView button(String text,String label,Runnable action) {
        TextView v = s.text(text,24,s.accentText);
        v.setContentDescription(label);
        v.setGravity(Gravity.CENTER);
        v.setBackground(s.ripple());
        v.setOnClickListener(t -> action.run());
        return v;
    }

    private void cycle(int delta) {
        int size = g.points.size();
        selected = g.points.get((g.points.indexOf(selected)+delta+size)%size);
        s.render(true);
    }

    private void exact(String name,int current,int max,boolean angle,IntConsumer change) {
        EditText field = new EditText(c);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(Integer.toString(current));
        field.selectAll();
        input(name,field,text -> {
            try {
                int n = Integer.parseInt(text);
                if (n>=0 && n<=max) {
                    SvagaGradient copy = SvagaGradient.parse(g.css());
                    if (copy == null) return css;
                    if (angle) copy.angle=n;
                    else copy.move(copy.points.get(g.points.indexOf(selected)),n*100);
                    return copy.css();
                }
            } catch (NumberFormatException ignored) {}
            return css;
        },() -> {
            try {
                int n = Integer.parseInt(field.getText().toString());
                if (n>=0 && n<=max) { change.accept(n); return true; }
            } catch (NumberFormatException ignored) {}
            field.setError("От 0 до "+max);
            return false;
        });
    }

    static boolean allowed(String value) {
        return value.length()<=16384 && value.matches("(?is)(repeating-)?(linear|radial|conic)-gradient\\([a-z0-9#.,%()\\s+-]+\\)");
    }

    private void raw() {
        EditText field = new EditText(c);
        field.setText(css);
        field.setMaxLines(8);
        input("Градиент CSS",field,text -> text,() -> {
            String text = field.getText().toString().trim();
            if (!allowed(text)) { field.setError("Проверьте градиент CSS"); return false; }
            load(text);
            s.render(false);
            return true;
        });
    }

    private void input(String name, EditText field, java.util.function.Function<String,String> asCss,
                       java.util.function.BooleanSupplier save) {
        LinearLayout content = box(true);
        TextView nick = liveName();
        content.addView(nick,-1,-2);
        editor.gradientPreview(nick,css);
        field.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence t,int a,int b,int d) {}
            public void onTextChanged(CharSequence t,int a,int b,int d) {}
            public void afterTextChanged(android.text.Editable editable) {
                String candidate = asCss.apply(editable.toString().trim());
                if (allowed(candidate)) editor.gradientPreview(nick,candidate);
            }
        });
        content.addView(field);
        AlertDialog dialog = new AlertDialog.Builder(c).setTitle(name).setView(content)
                .setPositiveButton("Применить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (save.getAsBoolean()) dialog.dismiss();
        });
    }

    /** The rail represents stop positions even for radial and conic gradients. */
    static final class Rail extends View {
        private final SvagaGradient gradient;
        private final SvagaGradientPage page;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int inset;
        private boolean moved;
        private float start;

        Rail(SvagaUi ui, SvagaGradient gradient, SvagaGradientPage page) {
            super(ui.c);
            this.gradient = gradient;
            this.page = page;
            inset = page==null ? 0 : ui.dp(16);
            if (page != null) setContentDescription("Шкала градиента");
        }

        private float x(Stop p) { return inset + (getWidth()-2*inset)*p.at/10000f; }

        @Override protected void onDraw(Canvas canvas) {
            int size = gradient.points.size();
            int[] colors = new int[size];
            float[] positions = new float[size];
            for (int i=0; i<size; i++) {
                colors[i] = gradient.points.get(i).color;
                positions[i] = gradient.points.get(i).at/10000f;
            }
            float cy = getHeight()/2f, half = page==null ? cy : page.dp(10);
            paint.setShader(new LinearGradient(inset,0,getWidth()-inset,0,colors,positions,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(inset,cy-half,getWidth()-inset,cy+half,half,half,paint);
            paint.setShader(null);
            if (page==null) return;
            for (Stop p : gradient.points) if (p!=page.selected) marker(canvas,p,cy,page.dp(10));
            marker(canvas,page.selected,cy,page.dp(14));
        }

        private void marker(Canvas canvas, Stop p, float y, int r) {
            paint.setColor(page.s.fg);
            canvas.drawCircle(x(p),y,r,paint);
            paint.setColor(page.s.surface);
            canvas.drawCircle(x(p),y,r-page.dp(2),paint);
            paint.setColor(p.color);
            canvas.drawCircle(x(p),y,r-page.dp(3),paint);
            paint.setAlpha(255);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (page==null || getWidth()<=2*inset) return false;
            float px = event.getX();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start = px;
                    moved = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    for (Stop p : gradient.points)
                        if (Math.abs(px-x(p))<Math.abs(px-x(page.selected))) page.selected = p;
                    if (Math.abs(px-x(page.selected))>page.dp(15) && gradient.points.size()<SvagaGradient.LIMIT) {
                        int at = Math.round(100*(px-inset)/(getWidth()-2*inset))*100;
                        page.selected = gradient.insert(Math.max(0,Math.min(SvagaGradient.END,at)));
                        page.changed();
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(px-start)>page.dp(2)) moved = true;
                    if (moved) {
                        gradient.move(page.selected,Math.round(100*(px-inset)/(getWidth()-2*inset))*100);
                        page.position.setProgress(page.selected.at);
                        page.changed();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (!moved) performClick();
                    page.s.render(true);
                    return true;
                default: return true;
            }
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
