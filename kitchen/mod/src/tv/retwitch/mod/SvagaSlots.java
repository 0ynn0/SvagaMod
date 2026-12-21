package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;
import static tv.retwitch.mod.SvagaApi.str;

/** Only color/gradient and effects travel to the viewer API. Full drafts stay on this device. */
final class SvagaSlots extends SvagaUi {
    private static final String PATH = "/api/viewer/color-slots";
    private static final int COUNT = 10;
    private final SvagaEditor editor;
    private final SvagaSession account;
    private final SharedPreferences storage;
    private boolean local;

    static void open(SvagaEditor owner, SvagaSession account) {
        SvagaSlots[] page = new SvagaSlots[1];
        SettingsScreen.show(owner.c,"Сохранённые оформления", screen -> {
            if (page[0]==null) page[0] = new SvagaSlots(screen, owner, account);
            page[0].show();
        },false,null);
    }

    private SvagaSlots(SettingsScreen screen, SvagaEditor owner, SvagaSession session) {
        super(screen);
        editor = owner;
        account = session;
        storage = c.getSharedPreferences("svaga_local_styles", Context.MODE_PRIVATE);
    }

    private String key(int index) { return account.login.toLowerCase(Locale.ROOT)+"."+index; }

    private void show() {
        s.keepDraft();
        s.strip("Хранилище",null,new String[]{"Свага+","На устройстве"},local ? 1 : 0,false,i -> {
            local = i==1;
            s.render(false);
        });
        if (local) {
            s.hint("Сохраняются цвет или пресет, эффекты и шрифт. Слоты доступны этому аккаунту на этом устройстве.");
            for (int i=1;i<=COUNT;i++) {
                String saved = storage.getString(key(i),null);
                JSONObject item = null;
                if (saved != null) {
                    try { item = new JSONObject(saved); }
                    catch (org.json.JSONException corrupt) { item = new JSONObject(); }
                }
                slot(i,item);
            }
            return;
        }
        s.hint("На сайте и в приложении доступны одни и те же цвета, градиенты и эффекты. Шрифт при загрузке остаётся текущим.");
        TextView loading = s.text("Загрузка слотов…",14,s.fgDim);
        loading.setPadding(dp(16),dp(10),dp(16),dp(10));
        s.block(loading,0);
        loading.post(() -> SvagaHub.task(loading,() -> account.get(PATH).getJSONArray("slots"),items -> {
            ((ViewGroup)loading.getParent()).removeView(loading);
            JSONObject[] slots = new JSONObject[COUNT+1];
            for (int i=0;i<items.length();i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                int index = item.optInt("slot_index");
                if (index>0 && index<=COUNT && !item.optBoolean("is_empty") && !str(item,"value").isEmpty())
                    slots[index]=item;
            }
            for (int i=1;i<=COUNT;i++) slot(i,slots[i]);
        }, e -> {
            loading.setText(e instanceof SvagaApi.Error ? e.getMessage() : "Не удалось загрузить слоты");
            if (SvagaSession.read()==null) primary("Войти через Twitch", () -> {
                s.back();
                editor.s.back();
                SvagaSession.connect(c,() -> editor.s.render(false));
            });
            else primary("Повторить",() -> s.render(false));
        }));
    }

    private JSONObject style(JSONObject item) throws Exception {
        if (local) return new JSONObject(item.toString());
        String kind = str(item,"kind");
        if (!"gradient".equals(kind) && !"color".equals(kind)) throw new IllegalArgumentException();
        return new JSONObject().put("gradient".equals(kind) ? "name_gradient" : "name_color",item.getString("value"))
                .put("name_effects",item.optJSONObject("name_effects"));
    }

    private void slot(int index, JSONObject item) {
        String name = "Слот "+index;
        String label = str(item,"label");
        LinearLayout row = row();
        LinearLayout labels = box(true);
        labels.addView(s.text(label.isEmpty() ? name : name+" · "+label,15.5f,s.fg));
        labels.addView(s.text(item==null ? "Свободен" : local ? "На устройстве" :
                "gradient".equals(str(item,"kind")) ? "Градиент" : "Цвет",13,s.fgDim));
        fill(row,labels);
        if (item!=null) {
            TextView preview = s.text(account.login,16,s.fg);
            preview.setMaxWidth(dp(145));
            try { editor.slotPreview(preview,style(item)); }
            catch (Exception unknown) { preview.setText("Недоступно"); }
            row.addView(preview);
        } else row.addView(value("Сохранить"));
        row.addView(s.chevron(s.fgDim));
        link(row,() -> {
            if (item==null) confirm(index,false);
            else new AlertDialog.Builder(c).setTitle(name)
                    .setItems(new String[]{"Загрузить в редактор","Перезаписать"},(d,which) -> {
                        if (which==1) { confirm(index,true); return; }
                        try {
                            editor.loadSlot(style(item));
                            s.back();
                            message("Загружено в редактор. Для применения сохраните стиль на канале.");
                        } catch (Exception e) { message("Оформление или шрифт недоступны"); }
                    }).setNegativeButton("Отмена",null).show();
        });
        s.addToCard(row);
    }

    private void message(String text) { Toast.makeText(c,text,Toast.LENGTH_LONG).show(); }

    private void confirm(int index, boolean overwrite) {
        JSONObject body;
        try { body = editor.slotDraft(local); }
        catch (Exception e) { message("Проверьте оформление ника"); return; }
        if (body==null) {
            message("Для этого оформления выберите «На устройстве». Свага+ принимает свой цвет или градиент.");
            return;
        }
        new AlertDialog.Builder(c).setTitle((overwrite ? "Перезаписать слот " : "Сохранить в слот ")+index+"?")
                .setMessage(local ? "Сохранится полное оформление на этом устройстве." :
                        "Цвет или градиент и эффекты сохранятся в Сваге+. Ник в чате не изменится.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton(overwrite ? "Перезаписать" : "Сохранить",(d,w) -> save(index,body)).show();
    }

    private void save(int index, JSONObject body) {
        if (local) {
            storage.edit().putString(key(index),body.toString()).apply();
            message("Слот сохранён");
            s.render(true);
            return;
        }
        AlertDialog progress = new AlertDialog.Builder(c).setMessage("Сохранение слота…").setCancelable(false).show();
        SvagaHub.task(progress.getWindow().getDecorView(),() -> account.call("PUT",PATH+"/"+index,body),result -> {
            progress.dismiss();
            message("Слот сохранён");
            s.render(true);
        },e -> {
            progress.dismiss();
            SvagaHub.error(c,e);
            if (SvagaSession.read()==null) s.render(false);
        });
    }
}
