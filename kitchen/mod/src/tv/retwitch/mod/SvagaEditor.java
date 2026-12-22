package tv.retwitch.mod;

import android.app.AlertDialog;
import android.view.View;
import android.widget.TextView;
import android.widget.ArrayAdapter;
import android.view.ViewGroup;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.function.IntConsumer;
import tv.retwitch.mod.emotes.SvagaChat;
import static tv.retwitch.mod.SvagaApi.str;

final class SvagaEditor extends SvagaUi {
    private static final String PATH = "/api/viewer/channel/olesha/color";
    private final SvagaHub hub;
    private final SvagaSession account;
    private final ArrayList<JSONObject> presets = new ArrayList<>(), fonts = new ArrayList<>();
    private final ArrayList<String> modes = new ArrayList<>(), faces = new ArrayList<>();
    private final boolean enabled;
    private boolean missing;
    private int mode, font, color, glow, stroke, blur, width;
    private String gradient;
    private TextView preview;
    private String notice;


    // Data only: constructed on the worker, views are created by show().
    SvagaEditor(SvagaHub hub, SvagaSession account, JSONObject channel, JSONArray colors, JSONArray fontList) {
        super(hub.s);
        this.hub = hub;
        this.account = account;
        enabled = channel.optBoolean("viewer_colors_enabled",true);
        JSONObject current = channel.optJSONObject("current_color");
        if (current == null) current = new JSONObject();
        readEffects(current);
        modes.add("Цвет Twitch");
        modes.add("Свой цвет");
        modes.add("Градиент");
        faces.add("Стандартный");
        mode = options(colors, presets, modes, str(current,"preset_id"));
        font = options(fontList, fonts, faces, str(current,"font_preset_id"));
        missing = mode == 0 && !str(current,"preset_id").isEmpty();
        gradient = str(current,"name_gradient");
        if (mode == 0 && !gradient.isEmpty()) mode = 2;
        if (mode == 0 && !str(current,"name_color").isEmpty()) mode = 1;
        if (gradient.isEmpty()) gradient = SvagaGradient.DEFAULT;
        color = readColor(current,"name_color",0xff9146ff);
    }

    private void readEffects(JSONObject current) {
        JSONObject effects = current.optJSONObject("name_effects");
        if (effects == null) effects = new JSONObject();
        stroke = readColor(effects,"stroke_color",0xff111111);
        glow = readColor(effects,"glow_color",0xff9146ff);
        width = Math.max(0, Math.min(8, (int)Math.round(effects.optDouble("stroke_width",0)*4)));
        blur = Math.max(0, Math.min(12, (int)Math.round(effects.optDouble("glow_blur",0)*2)));
    }

    private static int readColor(JSONObject obj, String key, int fallback) {
        try { return SvagaGradient.color(str(obj,key)) | 0xff000000; }
        catch (IllegalArgumentException ex) { return fallback; }
    }

    private static int options(JSONArray list, ArrayList<JSONObject> output, ArrayList<String> labels, String id) {
        int selected = 0;
        for (int i=0; i<list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null || !item.optBoolean("is_active",true) || item.optInt("id") <= 0) continue;
            if (str(item,"id").equals(id)) selected = labels.size();
            labels.add(str(item,"name").isEmpty() ? str(item,"font_family") : str(item,"name"));
            output.add(item);
        }
        return selected;
    }

    private JSONObject previewStyle(int choice) throws Exception {
        JSONObject style = draft(choice,gradient);
        if (choice>=3) style.put("name_css",str(presets.get(choice-3),"css_value"));
        return style;
    }

    private JSONObject faceAt(int choice) {
        return choice==0 ? null : fonts.get(choice-1);
    }

    private static final java.util.regex.Pattern FONT_FAMILY = java.util.regex.Pattern.compile(
            "(?:^|;)\\s*font-family\\s*:\\s*['\"]?([^,'\";!]+)", java.util.regex.Pattern.CASE_INSENSITIVE);

    private JSONObject presetFace(int choice) {
        if (choice<3) return faceAt(font);
        JSONObject preset = presets.get(choice-3);
        JSONObject embedded = preset.optJSONObject("font_preset");
        if (embedded!=null && !str(embedded,"font_family").isEmpty()) return embedded;
        String id = str(preset,"font_preset_id");
        if (id.isEmpty()) id = str(embedded,"id");
        for (JSONObject item : fonts) if (id.equals(str(item,"id"))) return item;
        String family = str(preset,"font_family");
        if (family.isEmpty()) {
            java.util.regex.Matcher m = FONT_FAMILY.matcher(str(preset,"css_value"));
            if (m.find()) family = m.group(1).trim();
        }
        for (JSONObject item : fonts) if (family.equalsIgnoreCase(str(item,"font_family"))) return item;
        // Color-only presets keep the nickname's independently selected font.
        return faceAt(font);
    }

    private void choose(String name, ArrayList<String> labels, int selected, IntConsumer change) {
        option(name, labels.get(selected), null, () -> {
            AlertDialog.Builder dialog = new AlertDialog.Builder(c).setTitle(name);
            ArrayAdapter<String> rows = new ArrayAdapter<String>(dialog.getContext(),
                    android.R.layout.simple_list_item_single_choice, labels) {
                @Override public View getView(int i, View recycled, ViewGroup parent) {
                    TextView row = (TextView) super.getView(i,recycled,parent);
                    JSONObject style;
                    try { style = previewStyle(labels==modes ? i : mode); }
                    catch (Exception invalid) { style = new JSONObject(); }
                    JSONObject face = labels==faces ? faceAt(i) : presetFace(i);
                    SvagaChat.preview(row,labels.get(i),style,face);
                    return row;
                }
            };
            dialog.setSingleChoiceItems(rows,selected,(d,i) -> {
                d.dismiss();
                change.accept(i);
                s.render(true);
            }).setNegativeButton("Отмена",null).show();
        });
    }

    void show(Runnable done) {
        s.keepDraft();
        if (!enabled) { s.hint("Настройка ника отключена на канале"); return; }
        if (notice != null && mode == -1) { s.hint(notice); return; }
        preview = chat(account.login);
        if (notice != null) s.hint(notice);
        s.tile("ic_refresh", s.accent).action("Случайный стиль", "Новый градиент, шрифт и эффекты", () -> {
            randomize(new java.util.Random());
            s.render(true);
        });
        s.section("Стиль ника");
        if (missing) s.hint("Текущий пресет больше не доступен. При сохранении он будет заменён.");
        choose("Цвет или пресет", modes, mode, n -> { mode = n; missing = false; });
        if (mode == 1) option("Цвет", SvagaGradient.hex(color), dot(color),
                () -> new SvagaColor(this,"Цвет ника",color, v -> { color = v; s.render(true); }));
        {
            SvagaGradient g = SvagaGradient.parse(gradient);
            View chip = g == null ? null : new SvagaGradientPage.Rail(this,g,null);
            if (chip != null) chip.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(92),dp(18)));
            option(mode == 2 ? "Настроить градиент" : "Конструктор градиента", g == null ? "CSS" : null, chip,
                    () -> SvagaGradientPage.open(this,gradient, css -> {
                        mode = 2;
                        missing = false;
                        gradient = css;
                        s.render(true);
                    }));
        }
        choose("Шрифт",faces,font,n -> font = n);
        if (mode < 3) {
            s.section("Эффекты");
            slider("Свечение",12,blur,n -> px(n*50),n -> { blur=n; update(); }, dot(glow),
                    () -> new SvagaColor(this,"Цвет свечения",glow,v -> { glow=v; s.render(true); }));
            slider("Обводка",8,width,n -> px(n*25),n -> { width=n; update(); }, dot(stroke),
                    () -> new SvagaColor(this,"Цвет обводки",stroke,v -> { stroke=v; s.render(true); }));
        }
        update();
        gap();
        s.tile("ic_sub_star", s.accent).action("Сохранённые оформления", "Загрузить или сохранить в слот",
                () -> SvagaSlots.open(this,account));
        primary("Сохранить на канале Olesha", () -> {
            try {
                JSONObject body = draft();
                hub.save("Сохранение", () -> account.call("PUT", PATH, body), done);
            } catch (Exception e) { Toast.makeText(c,"Проверьте цвет и градиент",Toast.LENGTH_SHORT).show(); }
        });
        gap();
        s.danger("Сбросить оформление", null, () -> new AlertDialog.Builder(c)
                .setMessage("Сбросить стиль ника на канале Olesha?")
                .setPositiveButton("Сбросить", (d,w) -> hub.save("Сброс", () -> account.call("DELETE", PATH, null), done))
                .setNegativeButton("Отмена", null).show());
    }

    private static String px(int value) { return SvagaGradient.number(value).replace('.',',') + " px"; }

    private JSONObject draft() throws Exception { return draft(mode,gradient); }

    private JSONObject draft(int mode, String gradient) throws Exception {
        JSONObject body = new JSONObject(), effects = new JSONObject();
        if (mode == 0) body.put("clear_color", true);
        else if (mode == 1) body.put("name_color", SvagaGradient.hex(color));
        else if (mode == 2) {
            if (!SvagaGradientPage.allowed(gradient)) throw new IllegalArgumentException();
            body.put("name_gradient", gradient);
        } else body.put("preset_id", presets.get(mode-3).getInt("id"));
        body.put("font_preset_id", font == 0 ? JSONObject.NULL : fonts.get(font-1).getInt("id"));
        if (mode < 3 && width > 0) effects.put("stroke_color", SvagaGradient.hex(stroke)).put("stroke_width", width/4.0);
        if (mode < 3 && blur > 0) effects.put("glow_color", SvagaGradient.hex(glow)).put("glow_blur", blur/2.0);
        return body.put("name_effects", effects.length()==0 ? JSONObject.NULL : effects);
    }

    String login() { return account.login; }

    void gradientPreview(TextView name, String css) {
        try {
            JSONObject style = draft(2,css);
            SvagaChat.preview(name,login(),style,font==0 ? null : fonts.get(font-1));
        } catch (Exception e) { name.setText("Проверьте градиент"); }
    }

    JSONObject slotDraft(boolean local) throws Exception {
        JSONObject style = draft();
        if (local) return style;
        if (mode != 1 && mode != 2) return null;
        return new JSONObject().put("kind", mode==1 ? "color" : "gradient")
                .put("value", mode==1 ? SvagaGradient.hex(color) : gradient)
                .put("name_effects",style.get("name_effects"));
    }

    private int findId(ArrayList<JSONObject> items, String id) {
        for (int i=0;i<items.size();i++) if (id.equals(str(items.get(i),"id"))) return i;
        throw new IllegalArgumentException("Недоступный пресет или шрифт");
    }

    private JSONObject slotFont(JSONObject style) {
        if (!style.has("font_preset_id")) return font==0 ? null : fonts.get(font-1);
        String id = str(style,"font_preset_id");
        return id.isEmpty() ? null : fonts.get(findId(fonts,id));
    }

    void slotPreview(TextView name,JSONObject style) throws Exception {
        String id = str(style,"preset_id");
        if (!id.isEmpty()) style.put("name_css",str(presets.get(findId(presets,id)),"css_value"));
        SvagaChat.preview(name,login(),style,slotFont(style));
    }

    void copyFrom(JSONObject source) {
        try {
            JSONObject draft = copiedStyle(source);
            if (draft == null) {
                mode = -1;
                notice = "У зрителя нет оформления Сваги+ для копирования.";
                return;
            }
            applyDraft(draft);
            notice = "Стиль загружен для примерки. В чате он появится только после сохранения.";
        } catch (Exception e) {
            mode = -1;
            notice = "Этот пресет, цвет или шрифт сейчас недоступен. Ваш стиль не изменён.";
        }
    }

    // Only copy editable fields. Do not copy badges, account identifiers or arbitrary CSS.
    static JSONObject copiedStyle(JSONObject source) throws Exception {
        if (source == null) return null;
        JSONObject draft = new JSONObject();
        String preset = str(source,"name_preset_id");
        if (preset.isEmpty()) preset = str(source,"preset_id");
        String css = str(source,"name_gradient"), plain = str(source,"name_color");
        if (!preset.isEmpty()) draft.put("preset_id", Integer.parseInt(preset));
        else if (!css.isEmpty()) {
            if (!SvagaGradientPage.allowed(css)) throw new IllegalArgumentException();
            draft.put("name_gradient",css);
        } else if (!plain.isEmpty()) draft.put("name_color", SvagaGradient.hex(SvagaGradient.color(plain)));
        else draft.put("clear_color",true);
        String font = str(source,"font_preset_id");
        draft.put("font_preset_id", font.isEmpty() ? JSONObject.NULL : Integer.parseInt(font));
        JSONObject effects = source.optJSONObject("name_effects");
        if (effects != null && preset.isEmpty()) draft.put("name_effects",effects);
        if (draft.has("clear_color") && font.isEmpty() && (effects == null || effects.length()==0)) return null;
        return draft;
    }

    void randomize(java.util.Random random) {
        SvagaGradient g = new SvagaGradient();
        g.kind = random.nextInt(4) == 0 ? "radial" : "linear";
        g.angle = random.nextInt(360);
        int hue = random.nextInt(360), step = 28 + random.nextInt(66);
        int size = 2 + random.nextInt(4);
        for (int i=0; i<size; i++) {
            int argb = android.graphics.Color.HSVToColor(new float[] {
                    (hue + i*step) % 360, .48f + random.nextFloat()*.44f, .87f + random.nextFloat()*.13f});
            g.points.add(new SvagaGradient.Stop(argb, i*SvagaGradient.END/(size-1)));
        }
        mode = 2;
        missing = false;
        notice = null;
        gradient = g.css();
        font = random.nextInt(faces.size());
        glow = g.points.get(random.nextInt(size)).color;
        blur = random.nextInt(10);
        stroke = 0xff16131e;
        width = 1 + random.nextInt(4);
    }

    void loadSlot(JSONObject style) {
        applyDraft(style);
        notice = null;
        s.render(false);
    }

    private void applyDraft(JSONObject style) {
        JSONObject face = slotFont(style);
        int nextFont = face==null ? 0 : fonts.indexOf(face)+1;
        String preset = str(style,"preset_id"), css = str(style,"name_gradient");
        String plain = str(style,"name_color");
        if (!preset.isEmpty()) mode = 3+findId(presets,preset);
        else if (!css.isEmpty() && SvagaGradientPage.allowed(css)) { mode=2; gradient=css; }
        else if (!plain.isEmpty()) { color=SvagaGradient.color(plain) | 0xff000000; mode=1; }
        else if (style.optBoolean("clear_color")) mode=0;
        else throw new IllegalArgumentException();
        missing = false;
        font = nextFont;
        readEffects(style);
    }

    private void update() {
        try {
            SvagaChat.preview(preview,login(),previewStyle(mode),faceAt(font));
        } catch (Exception e) { preview.setText("Проверьте цвет и градиент"); }
    }

}
