package tv.retwitch.mod;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

import tv.retwitch.mod.emotes.SvagaChat;

import static tv.retwitch.mod.SvagaApi.str;

final class SvagaEditor {
    private static final String PATH = "/api/viewer/channel/olesha/color";
    private final SvagaHub hub;
    private final SvagaSession account;
    private final JSONObject channel;
    private final ArrayList<JSONObject> presets = new ArrayList<>(), fonts = new ArrayList<>();
    private Spinner mode, font;
    private LinearLayout palette;
    private View gradientChoice;
    private EditText color, gradient, glow, stroke;
    private SeekBar blur, width;
    private TextView preview, glowLabel, strokeLabel;
    private boolean ready;
    private int revision;

    SvagaEditor(SvagaHub hub, SvagaSession account, JSONObject channel, JSONArray colors, JSONArray fontList) {
        this.hub = hub;
        this.account = account;
        this.channel = channel;
        options(colors, presets);
        options(fontList, fonts);
    }

    private static void options(JSONArray list, ArrayList<JSONObject> output) {
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && item.optBoolean("is_active", true) && item.optInt("id") > 0) output.add(item);
        }
    }

    private Spinner select(ArrayList<JSONObject> choices, String id, String... defaults) {
        ArrayList<String> labels = new ArrayList<>();
        java.util.Collections.addAll(labels, defaults);
        int selected = 0;
        for (JSONObject item : choices) {
            if (str(item, "id").equals(id)) selected = labels.size();
            labels.add(str(item, "name").isEmpty() ? str(item, "font_family") : str(item, "name"));
        }
        Spinner picker = new Spinner(hub.c);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(hub.c, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(adapter);
        picker.setSelection(selected);
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> v, View row, int pos, long id) { update(); }
            public void onNothingSelected(AdapterView<?> v) {}
        });
        hub.list.addView(picker, new LinearLayout.LayoutParams(-1, hub.dp(48)));
        return picker;
    }

    private EditText field(String initial, String fallback) {
        EditText text = new EditText(hub.c);
        text.setText(initial.isEmpty() ? fallback : initial);
        text.setTextSize(15);
        text.setMaxLines(5);
        text.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { update(); }
        });
        hub.list.addView(text);
        return text;
    }

    private SeekBar slider(int value, int max) {
        SeekBar slider = new SeekBar(hub.c);
        slider.setMax(max);
        slider.setProgress(value);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { update(); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        hub.list.addView(slider, new LinearLayout.LayoutParams(-1, hub.dp(40)));
        return slider;
    }

    void show(Runnable done) {
        if (!channel.optBoolean("viewer_colors_enabled", true)) {
            hub.label("Настройка ника отключена на канале");
            return;
        }
        JSONObject current = channel.optJSONObject("current_color");
        if (current == null) current = new JSONObject();
        JSONObject effects = current.optJSONObject("name_effects");
        if (effects == null) effects = new JSONObject();
        preview = hub.label(account.login);
        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(23);
        preview.setTextColor(0xffefeff1);
        preview.setBackgroundColor(0xff18181b);
        preview.setMinHeight(hub.dp(64));
        hub.label("Цвет или пресет");
        mode = select(presets, str(current, "preset_id"), "Цвет Twitch", "Свой цвет · #RRGGBB", "Градиент CSS");
        if (!str(current, "preset_id").isEmpty() && mode.getSelectedItemPosition() == 0) {
            hub.label("Текущий пресет больше не доступен. При сохранении он будет заменён.");
        }
        if (mode.getSelectedItemPosition() == 0) {
            if (!str(current, "name_gradient").isEmpty()) mode.setSelection(2);
            else if (!str(current, "name_color").isEmpty()) mode.setSelection(1);
        }
        color = field(str(current, "name_color"), "#9146ff");
        palette = new LinearLayout(hub.c);
        for (String hex : new String[]{"#ff5353", "#ff9f45", "#ffd75b", "#37dd93", "#00c8ff", "#9146ff", "#ff66c4"}) {
            View swatch = new View(hub.c);
            android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dot.setColor(android.graphics.Color.parseColor(hex));
            swatch.setBackground(dot);
            swatch.setContentDescription(hex);
            swatch.setOnClickListener(v -> color.setText(hex));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, hub.dp(32), 1);
            lp.setMargins(hub.dp(3), hub.dp(4), hub.dp(3), hub.dp(4));
            palette.addView(swatch, lp);
        }
        hub.list.addView(palette);
        gradient = field(str(current, "name_gradient"), "linear-gradient(90deg, #9146ff 0%, #00c8ff 100%)");
        gradientChoice = hub.action("Выбрать градиент", () -> {
            String[] samples = {"#9146ff, #00c8ff", "#ff5353, #ffd75b", "#00c8ff, #37dd93", "#ff66c4, #9146ff, #00c8ff"};
            new AlertDialog.Builder(hub.c).setTitle("Градиент")
                    .setItems(new String[]{"Фиолетовый и голубой", "Красный и золотой", "Голубой и мятный", "Розовый, фиолетовый и голубой"},
                            (d, i) -> gradient.setText("linear-gradient(90deg, " + samples[i] + ")")).show();
        });
        hub.label("Шрифт");
        font = select(fonts, str(current, "font_preset_id"), "Стандартный");
        strokeLabel = hub.label("");
        width = slider((int) Math.round(effects.optDouble("stroke_width", 0) * 4), 8);
        stroke = field(str(effects, "stroke_color"), "#111111");
        glowLabel = hub.label("");
        blur = slider((int) Math.round(effects.optDouble("glow_blur", 0) * 2), 12);
        glow = field(str(effects, "glow_color"), "#9146ff");
        ready = true;
        update();
        hub.action("Сохранить на канале Olesha", () -> {
            try {
                JSONObject body = draft();
                hub.save("Сохранение", () -> account.call("PUT", PATH, body), done);
            } catch (Exception e) { preview.setText("Проверьте цвет и градиент"); }
        });
        hub.action("Сбросить оформление", () -> new AlertDialog.Builder(hub.c)
                .setMessage("Сбросить стиль ника на канале Olesha?")
                .setPositiveButton("Сбросить", (d, w) -> hub.save("Сброс", () -> account.call("DELETE", PATH, null), done))
                .setNegativeButton("Отмена", null).show());
    }

    private static String hex(EditText input) {
        String s = input.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (!s.matches("#[0-9a-f]{6}")) {
            input.setError("Укажите цвет в формате #RRGGBB");
            throw new IllegalArgumentException();
        }
        return s;
    }

    private JSONObject draft() throws Exception {
        JSONObject body = new JSONObject(), effects = new JSONObject();
        int index = mode.getSelectedItemPosition();
        if (index == 0) body.put("clear_color", true);
        else if (index == 1) body.put("name_color", hex(color));
        else if (index == 2) {
            String css = gradient.getText().toString().trim();
            if (!css.matches("(?is)(repeating-)?(linear|radial|conic)-gradient\\([a-z0-9#.,%()\\s+-]+\\)"))
                throw new IllegalArgumentException();
            body.put("name_gradient", css);
        } else body.put("preset_id", presets.get(index - 3).getInt("id"));
        int face = font.getSelectedItemPosition();
        body.put("font_preset_id", face == 0 ? JSONObject.NULL : fonts.get(face - 1).getInt("id"));
        if (index < 3 && width.getProgress() > 0)
            effects.put("stroke_color", hex(stroke)).put("stroke_width", width.getProgress() / 4.0);
        if (index < 3 && blur.getProgress() > 0)
            effects.put("glow_color", hex(glow)).put("glow_blur", blur.getProgress() / 2.0);
        return body.put("name_effects", effects.length() == 0 ? JSONObject.NULL : effects);
    }

    private void update() {
        if (!ready) return;
        int idx = mode.getSelectedItemPosition();
        color.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        palette.setVisibility(color.getVisibility());
        gradientChoice.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        gradient.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        for (View v : new View[]{glowLabel, blur, strokeLabel, width}) v.setVisibility(idx < 3 ? View.VISIBLE : View.GONE);
        strokeLabel.setText("Обводка · " + width.getProgress() / 4f + " px");
        glowLabel.setText("Свечение · " + blur.getProgress() / 2f + " px");
        stroke.setVisibility(idx < 3 && width.getProgress() > 0 ? View.VISIBLE : View.GONE);
        glow.setVisibility(idx < 3 && blur.getProgress() > 0 ? View.VISIBLE : View.GONE);
        int id = ++revision;
        try {
            JSONObject style = draft();
            if (idx >= 3) style.put("name_css", str(presets.get(idx - 3), "css_value"));
            int face = font.getSelectedItemPosition();
            render(id, style, face == 0 ? null : fonts.get(face - 1), 0);
        } catch (Exception e) { preview.setText("Проверьте цвет и градиент"); }
    }

    private void render(int id, JSONObject style, JSONObject type, int attempt) {
        if (revision != id || attempt > 0 && !preview.isAttachedToWindow()) return;
        SvagaChat.preview(preview, account.login, style, type);
        if (attempt < 12 && (type != null || style.has("name_css")))
            preview.postDelayed(() -> render(id, style, type, attempt + 1), 500);
    }
}
