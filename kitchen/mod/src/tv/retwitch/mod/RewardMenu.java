package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;

final class RewardMenu {
    private static boolean current(Context c, RewardCatalog source) {
        if (SvagaRewards.enabled() && !source.account.isEmpty() && source.account.equals(TwitchAuth.getUserId())
                && source.channel.equals(ChannelTracker.getCurrentChannelId())) return true;
        Toast.makeText(c,"Обновите список наград на канале",Toast.LENGTH_SHORT).show();
        return false;
    }

    private static String summary(RewardCatalog.Item item) {
        long left = item.until-System.currentTimeMillis();
        String state = item.sold || !item.enabled ? "   ❌" : left > 0 ? "   ◷ "+RewardStatus.format(left) : "";
        return item.cost+" балл." + (item.remaining < 0 ? "" : "   ·   Осталось "+item.count()) + state;
    }

    static void list(Context c, RewardCatalog source) {
        if (!current(c,source)) return;
        SharedPreferences pins = SvagaRewards.pins(c);
        SettingsScreen.show(c,"Награды канала",s -> {
            s.action("Отложенные отправки", "В очереди · "+RewardOrders.list(source.account,source.channel,null).size(),
                    () -> queue(c,source.channel,null));
            for (boolean pinned : new boolean[]{true,false}) {
                s.section(pinned ? "★ Закреплённые" : "Остальные награды");
                int shown = 0;
                for (RewardCatalog.Item item : source.items.values()) {
                    if (pins.getBoolean(SvagaRewards.key(source,item.id),false) != pinned) continue;
                    s.action(item.title,summary(item),() -> details(c,source,item));
                    shown++;
                }
                if (shown == 0 && pinned) s.hint("Нажмите ☆ на награде и выберите «Закрепить».");
            }
        },false,null);
    }

    static void details(Context c, RewardCatalog source, RewardCatalog.Item item) {
        if (!current(c,source)) return;
        String key = SvagaRewards.key(source,item.id);
        SharedPreferences pins = SvagaRewards.pins(c);
        boolean pinned = pins.getBoolean(key,false);
        boolean waiting = item.until > System.currentTimeMillis();
        int n = RewardOrders.list(source.account,source.channel,item.id).size();
        ArrayList<String> actions = new ArrayList<>();
        actions.add(pinned ? "★  Открепить" : "☆  Закрепить");
        actions.add("Отложенные отправки · "+n);
        actions.add("Все награды и избранное");
        if (!source.stream.isEmpty() && item.enabled && !item.sold && item.cost > 0 && (waiting || item.stock)) {
            actions.add(waiting ? "Отложить до конца кулдауна" : "Получить сейчас");
        }
        new AlertDialog.Builder(c).setTitle(item.title+"\n"+summary(item))
                .setItems(actions.toArray(new String[0]),(dialog,index) -> {
                    if (!current(c,source)) return;
                    if (index == 0) {
                        pins.edit().putBoolean(key,!pinned).apply();
                        SvagaRewards.changed(false);
                        Toast.makeText(c,pinned ? "Откреплено" : "Закреплено в меню ★",Toast.LENGTH_SHORT).show();
                    } else if (index == 1) queue(c,source.channel,item.id);
                    else if (index == 2) list(c,source);
                    else confirm(c,source,item,waiting);
                }).setNegativeButton("Закрыть",null).show();
    }

    private static void confirm(Context c, RewardCatalog source, RewardCatalog.Item item, boolean deferred) {
        String channel = ChannelTracker.loginOf(source.channel);
        String info = (channel == null ? "Канал "+source.channel : channel)+" · "+item.cost+" балл.";
        if (item.prompt != null && !item.prompt.isEmpty()) info += "\n\n"+item.prompt;
        if (deferred) info += "\n\nМод сам потратит баллы один раз после кулдауна. Если вас опередят, "
                +"он дождётся следующего окончания. Только на этом стриме, пока приложение работает. "
                +"В фоне Android может задержать отправку.";
        AlertDialog.Builder builder = new AlertDialog.Builder(c).setTitle(item.title).setMessage(info);
        EditText text = new EditText(c);
        if (item.input) {
            text.setHint("Текст для награды");
            text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
            builder.setView(text);
        }
        AlertDialog dialog = builder.setNegativeButton("Отмена",null)
                .setPositiveButton(deferred ? "Отложить" : "Потратить "+item.cost,null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String message = text.getText().toString().trim();
            if (item.input && message.isEmpty()) { text.setError("Введите текст"); return; }
            if (!current(c,source)) return;
            v.setEnabled(false);
            dialog.dismiss();
            RewardOrders.add(new RewardOrders.Order(source,item,message,deferred));
        });
    }

    static void queue(Context c, String channel, String id) {
        String owner = TwitchAuth.getUserId();
        SettingsScreen.show(c,"Отложенные отправки",s -> {
            ArrayList<RewardOrders.Order> jobs = RewardOrders.list(owner,channel,id);
            if (jobs.isEmpty()) s.hint("Нет отложенных отправок.");
            for (RewardOrders.Order o : jobs) {
                String room = ChannelTracker.loginOf(o.channel);
                long left = o.due-System.currentTimeMillis();
                String time = o.sending ? "Отправляется" : o.waitingForTimer>0 || left<=0
                        ? "Проверка кулдауна" : "Через "+RewardStatus.format(left);
                String desc = (room == null ? o.channel : room)+" · "+o.item.cost+" балл. · "+time
                        +(o.text.isEmpty() ? "" : "\n"+o.text);
                s.action(o.item.title,desc,() -> new AlertDialog.Builder(c).setTitle("Отменить отправку?")
                        .setMessage(o.item.title+"\n"+desc).setNegativeButton("Назад",null)
                        .setPositiveButton("Отменить отправку",(d,w) -> {
                            if (!RewardOrders.cancel(o)) Toast.makeText(c,"Заявка уже отправлена или завершена",
                                    Toast.LENGTH_SHORT).show();
                            s.render(true);
                        }).show());
            }
            s.hint("Нажмите на заявку для отмены. При завершении процесса очередь очищается.");
            s.action("Обновить",null,() -> s.render(true));
        },false,null);
    }
}
