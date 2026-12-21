package tv.retwitch.mod;

import android.app.AlertDialog;
import android.view.View;
import android.widget.TextView;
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
    private int revision;

    // Data only: constructed on the worker, views are created by show().
    SvagaEditor(SvagaHub hub, SvagaSession account, JSONObject channel, JSONArray colors, JSONArray fontList) {
        super(hub.s);
        this.hub = hub;
        this.account = account;
        enabled = channel.optBoolean("viewer_colors_enabled",true);
        JSONObject current = channel.optJSONObject("current_color");
        if (current == null) current = new JSONObject();
        JSONObject effects = current.optJSONObject("name_effects");
        if (effects == null) effects = new JSONObject();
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

    private void choose(String name, ArrayList<String> labels, int selected, IntConsumer change) {
        option(name, labels.get(selected), null, () -> new AlertDialog.Builder(c).setTitle(name)
                .setSingleChoiceItems(labels.toArray(new String[0]),selected,(d,i) -> {
                    d.dismiss();
                    change.accept(i);
                    s.render(true);
                }).setNegativeButton("Отмена",null).show());
    }

    void show(Runnable done) {
        s.keepDraft();
        if (!enabled) { s.hint("Настройка ника отключена на канале"); return; }
        preview = chat(account.login);
        s.section("Стиль ника");
        if (missing) s.hint("Текущий пресет больше не доступен. При сохранении он будет заменён.");
        choose("Цвет или пресет", modes, mode, n -> { mode = n; missing = false; });
        if (mode == 1) option("Цвет", SvagaGradient.hex(color), dot(color),
                () -> new SvagaColor(this,"Цвет ника",color, v -> { color = v; s.render(true); }));
        if (mode == 2) {
            SvagaGradient g = SvagaGradient.parse(gradient);
            View chip = g == null ? null : new SvagaGradientPage.Rail(this,g,null);
            if (chip != null) chip.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(92),dp(18)));
            option("Настроить градиент", g == null ? "CSS" : null, chip,
                    () -> SvagaGradientPage.open(this,gradient, css -> { gradient = css; s.render(true); }));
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

    private JSONObject draft() throws Exception {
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
            JSONObject style = draft().put("name_gradient",css);
            SvagaChat.preview(name,login(),style,font==0 ? null : fonts.get(font-1));
        } catch (Exception e) { name.setText("Проверьте градиент"); }
    }

    private void update() {
        int id = ++revision;
        try {
            JSONObject style = draft();
            if (mode >= 3) style.put("name_css",str(presets.get(mode-3),"css_value"));
            render(id,style,font==0 ? null : fonts.get(font-1),0);
        } catch (Exception e) { preview.setText("Проверьте цвет и градиент"); }
    }

    private void render(int id, JSONObject style, JSONObject type, int attempt) {
        if (revision != id || attempt > 0 && !preview.isAttachedToWindow()) return;
        SvagaChat.preview(preview, account.login, style, type);
        if (attempt < 12 && (type != null || style.has("name_css")))
            preview.postDelayed(() -> render(id,style,type,attempt+1),500);
    }
}
