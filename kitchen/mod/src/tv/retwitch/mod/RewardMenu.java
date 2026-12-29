package tv.retwitch.mod;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

import tv.retwitch.mod.emotes.EmoteImages;

/** A sibling of the native grid in copo_rewards_list_container. Never change adapter positions. */
final class RewardMenu extends LinearLayout {
    private static final Set<RewardMenu> open = Collections.newSetFromMap(new WeakHashMap<>());
    private static final int ALL = 0, FAVORITES = 1, QUEUE = 2;
    private final View grid;
    private final int originalMargin, originalAccessibility;
    private final int fg, dim, accent, surface, bg, line, red;
    private final ArrayList<Runnable> clocks = new ArrayList<>();
    private final Runnable repaint = () -> render(true);
    private final Runnable pulse = this::tick;
    private final Runnable footerSync = this::syncFooter;
    private final ViewTreeObserver.OnGlobalLayoutListener footer = this::syncFooter;
    private final ViewTreeObserver.OnScrollChangedListener scrollFooter = this::syncEarnBalance;
    private View earnButton;
    private TextView earnBalance;
    private int earnMargin;
    private final ViewTreeObserver.OnPreDrawListener firstFrame = this::readyToDraw;
    private RewardCatalog source;
    private RewardOrders.Order confirming;
    private ScrollView scroll;
    private RewardFavoriteDrag drag;
    private RewardInput input;
    private String selected;
    private int tab;
    private boolean expired;
    private long nextTick;

    RewardMenu(Context context, View grid, boolean dark) {
        super(context);
        this.grid = grid;
        originalMargin = grid == null ? 0 : ((FrameLayout.LayoutParams)grid.getLayoutParams()).topMargin;
        originalAccessibility = grid == null ? 0 : grid.getImportantForAccessibility();
        tab = grid == null ? QUEUE : SvagaRewards.defaultTab(context);
        fg = dark ? 0xFFEFEFF1 : 0xFF0E0E10;
        dim = dark ? 0xFFADADB8 : 0xFF53535F;
        accent = dark ? 0xFFBF94FF : 0xFF772CE8;
        bg = dark ? 0xFF0E0E10 : 0xFFFFFFFF;
        surface = dark ? 0xFF29292F : 0xFFF0F0F3;
        line = dark ? 0x25FFFFFF : 0x22000000;
        red = dark ? 0xFFFF747A : 0xFFB31523;
        setOrientation(VERTICAL);
        setBackgroundColor(bg);
        setClickable(true);
        if (grid != null) addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (nativeVisible()) adjustGrid(b-t);
        });
    }

    static boolean hasSheet() {
        for (RewardMenu menu : open) if (menu.grid != null) return true;
        return false;
    }

    static void changed() {
        for (RewardMenu menu : open) menu.requestRender();
    }

    boolean ownsGrid(View parent) { return grid != null && grid.getParent()==parent; }

    private void syncFooter() {
        if (grid.getParent() instanceof View) RewardStreak.fromSheet((View)grid.getParent());
        syncEarnBalance();
    }

    // The last RecyclerView item (community_points_earning_action) may only be
    // attached after scrolling. Leave the adapter and Twitch's click target intact.
    private void syncEarnBalance() {
        if (!nativeVisible() || source == null || source.balance < 0 || !isShown()) {
            clearEarnBalance();
            return;
        }
        int id = UiHider.id(context(),"earn_button");
        View button = id == 0 ? null : grid.findViewById(id);
        if (button == earnButton) return;
        clearEarnBalance();
        if (button == null || !(button.getParent() instanceof FrameLayout)
                || !(button.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout row = (FrameLayout)button.getParent();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)button.getLayoutParams();
        earnButton = button;
        earnMargin = lp.topMargin;
        earnBalance = balanceLabel();
        earnBalance.measure(MeasureSpec.UNSPECIFIED,MeasureSpec.UNSPECIFIED);
        lp.topMargin = earnMargin + earnBalance.getMeasuredHeight();
        button.setLayoutParams(lp);
        row.addView(earnBalance,0,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
    }

    private void clearEarnBalance() {
        if (earnButton == null) return;
        if (earnBalance.getParent() instanceof FrameLayout) {
            FrameLayout row = (FrameLayout)earnBalance.getParent();
            row.removeView(earnBalance);
            if (earnButton.getParent() == row && earnButton.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)earnButton.getLayoutParams();
                lp.topMargin = earnMargin;
                earnButton.setLayoutParams(lp);
            }
        }
        earnBalance = null;
        earnButton = null;
    }

    private boolean readyToDraw() {
        getViewTreeObserver().removeOnPreDrawListener(firstFrame);
        // Added during global layout: defer the old grid's frame once for the new
        // header to be measured. Drawing never waits on the network.
        return getVisibility()!=VISIBLE || isLaidOut();
    }

    void requestRender() {
        removeCallbacks(repaint);
        post(repaint);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        open.add(this);
        if (grid != null) {
            tab = SvagaRewards.defaultTab(context());
            selected = null;
            input = null;
            confirming = null;
            getViewTreeObserver().addOnGlobalLayoutListener(footer);
            getViewTreeObserver().addOnScrollChangedListener(scrollFooter);
            getViewTreeObserver().addOnPreDrawListener(firstFrame);
            post(footerSync);
            render(false);
        } else requestRender();
    }

    @Override protected void onDetachedFromWindow() {
        if (drag!=null) drag.cancel();
        open.remove(this);
        removeCallbacks(repaint);
        removeCallbacks(pulse);
        removeCallbacks(footerSync);
        getViewTreeObserver().removeOnGlobalLayoutListener(footer);
        getViewTreeObserver().removeOnScrollChangedListener(scrollFooter);
        clearEarnBalance();
        getViewTreeObserver().removeOnPreDrawListener(firstFrame);
        SvagaRewards.closed();
        super.onDetachedFromWindow();
    }

    private boolean nativeVisible() {
        return grid != null && tab == ALL && selected == null && (source != null || SvagaRewards.failed());
    }

    private void adjustGrid(int top) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)grid.getLayoutParams();
        if (lp.topMargin != originalMargin+top) {
            lp.topMargin = originalMargin+top;
            grid.setLayoutParams(lp);
        }
    }

    private void tick() {
        removeCallbacks(pulse);
        if (!isAttachedToWindow()) return;
        if (grid != null) {
            if (source != SvagaRewards.current()) { requestRender(); return; }
            if (isShown()) SvagaRewards.refresh();
        }
        expired = false;
        nextTick = 1000;
        for (Runnable clock : clocks) clock.run();
        if (expired) {
            SvagaRewards.changed(true);
            return;
        }
        postDelayed(pulse,nextTick);
    }

    // Use the deadline, not the number of handler callbacks (sleep, rotation, slow frames).
    private void countdown(TextView view, long end, String prefix, String suffix, String done) {
        boolean active = end > RewardOrders.now();
        clocks.add(() -> {
            long left = end - RewardOrders.now();
            if (left <= 0 && active) expired = true;
            if (left > 0) nextTick = Math.min(nextTick,(left-1)%1000+1);
            String value = left > 0 ? prefix + time(left) + suffix : done;
            if (!value.contentEquals(view.getText())) view.setText(value);
        });
    }

    static String time(long ms) {
        long seconds = (Math.max(0,ms)+999)/1000;
        return seconds<3600 ? String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
                : String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }

    static String remaining(RewardCatalog.Item item) {
        return item.remaining < 0 ? "" : "Осталось "+item.remaining+" из "+item.limit;
    }

    private int dp(int size) { return Math.round(size*getResources().getDisplayMetrics().density); }
    private Context context() { return getContext(); }

    private LinearLayout box(boolean vertical) {
        LinearLayout view = new LinearLayout(context());
        view.setOrientation(vertical ? VERTICAL : HORIZONTAL);
        view.setGravity(vertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        view.setBaselineAligned(false);
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(context());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return view;
    }

    private TextView action(String label,int color,int fill,Runnable onClick) {
        TextView view = text(label,14,color,true);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40888899),
                SettingsScreen.rounded(fill,dp(8)),null));
        view.setMinHeight(dp(42));
        view.setPadding(dp(9),dp(6),dp(9),dp(6));
        view.setOnClickListener(v -> onClick.run());
        return view;
    }

    private void divider(LinearLayout parent) {
        View v = new View(context());
        v.setBackgroundColor(line);
        parent.addView(v,-1,1);
    }

    private void note(LinearLayout parent,String value) {
        TextView v = text(value,14,dim,false);
        v.setGravity(Gravity.START);
        v.setLineSpacing(dp(2),1);
        v.setPadding(0,dp(14),0,dp(6));
        parent.addView(v,-1,-2);
    }

    private void navigate(int page,String id) {
        if (input != null && input.hasFocus()) {
            input.hideKeyboard();
        }
        selected = id;
        tab = page;
        confirming = null;
        input = null;
        render(false);
    }

    void details(String id) {
        if (current() && source.items.containsKey(id)) navigate(tab,id);
        else SvagaRewards.changed(true);
    }

    private boolean current() {
        return source != null && source == SvagaRewards.current();
    }

    private void render(boolean keep) {
        if (drag!=null && drag.active()) {
            RewardCatalog latest = SvagaRewards.current();
            if (keep && latest!=null && source.account.equals(latest.account)
                    && source.channel.equals(latest.channel) && source.stream.equals(latest.stream)) return;
            drag.cancel();
        }
        drag = null;
        removeCallbacks(repaint);
        removeCallbacks(pulse);
        if (!isAttachedToWindow()) return;
        int offset = keep && scroll != null ? scroll.getScrollY() : 0;
        boolean focused = input != null && input.hasFocus();
        RewardCatalog latest = SvagaRewards.current();
        if (grid != null && source != null && (latest == null || !source.channel.equals(latest.channel)
                || !source.account.equals(latest.account) || !source.stream.equals(latest.stream))) {
            selected = null;
            confirming = null;
            input = null;
            tab = SvagaRewards.defaultTab(context());
        }
        source = latest;
        clocks.clear();
        scroll = null;
        removeAllViews();
        if (grid == null) {
            queue(this,null);
        } else {
            if (!SvagaRewards.active()) {
                clearEarnBalance();
                setVisibility(GONE);
                adjustGrid(0);
                grid.setImportantForAccessibility(originalAccessibility);
                return;
            }
            setVisibility(VISIBLE);
            if (selected != null && (source == null || !source.items.containsKey(selected))) {
                selected = null;
                input = null;
            }
            boolean nativeList = nativeVisible();
            getLayoutParams().height = nativeList ? -2 : -1;
            grid.setImportantForAccessibility(nativeList ? originalAccessibility : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if (selected != null) detail(source.items.get(selected));
            else {
                tabs();
                if (tab == QUEUE && ChannelTracker.getCurrentChannelId()!=null) queue(body(),null);
                else if (source != null) favorites(tab!=FAVORITES);
                else if (SvagaRewards.failed()) {
                    // Keep the native list usable on All even if Twitch rejects the catalog.
                    addView(action("Не удалось загрузить награды · Повторить",accent,surface,
                            SvagaRewards::retry),-1,-2);
                } else {
                    addView(text("Загружаем награды…",14,dim,false),new LayoutParams(-1,0,1));
                }
            }
            syncEarnBalance();
            if (earnBalance != null) earnBalance.setText(balanceText());
            if (selected == null && !nativeList && source != null && source.balance >= 0)
                addView(balanceLabel(),-1,-2);
            if (scroll != null && offset > 0) {
                ScrollView target = scroll;
                target.post(() -> target.scrollTo(0,offset));
            }
            if (focused && input != null) input.requestFocus();
        }
        tick();
    }

    private LinearLayout body() {
        scroll = new ScrollView(context());
        LinearLayout content = box(true);
        content.setPadding(dp(16),0,dp(16),dp(14));
        scroll.addView(content,-1,-2);
        addView(scroll,new LayoutParams(-1,0,1));
        return content;
    }

    private void tabs() {
        LinearLayout row = box(false);
        String channel = ChannelTracker.getCurrentChannelId();
        int n = channel == null ? 0 : RewardOrders.list(TwitchAuth.getUserId(),channel,null).size();
        String[] labels = {"Все","Избранное","В очереди"+(n==0?"":"  "+n)};
        for (int i=0;i<labels.length;i++) {
            int index = i;
            LinearLayout cell = box(true);
            TextView button = action(labels[i],i == tab ? accent : dim,0,() -> navigate(index,null));
            button.setPadding(0,0,0,0);
            button.setSingleLine(true);
            button.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,TypedValue.COMPLEX_UNIT_SP);
            button.setSelected(tab==i);
            cell.addView(button,-1,dp(44));
            View bar = new View(context());
            if (i==tab) bar.setBackgroundColor(accent);
            cell.addView(bar,-1,dp(3));
            row.addView(cell,new LayoutParams(0,-2,1f));
        }
        addView(row,-1,-2);
        divider(this);
    }

    private void favorites(boolean compact) {
        ArrayList<RewardCatalog.Item> items = SvagaRewards.favorites(context(),source);
        if (compact) {
            if (items.isEmpty()) return;
            // Keep Twitch's own automatic, Bits and channel rewards intact underneath the shortcuts.
            HorizontalScrollView strip = new HorizontalScrollView(context());
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout row = box(false);
            row.setPadding(dp(10),dp(5),dp(10),dp(5));
            for (RewardCatalog.Item item : items) {
                LinearLayout shortcut = box(false);
                shortcut.setBackground(SettingsScreen.rounded(surface,dp(8)));
                shortcut.setPadding(dp(6),dp(6),dp(6),dp(6));
                shortcut.addView(art(item,40));
                LinearLayout info = box(true);
                info.setPadding(dp(8),0,0,0);
                TextView name = text(item.title,13,fg,true);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                info.addView(name,-1,-2);
                info.addView(status(item,true),-1,dp(20));
                shortcut.addView(info,dp(112),-2);
                shortcut.setOnClickListener(v -> details(item.id));
                LayoutParams lp = new LayoutParams(-2,-2);
                lp.rightMargin = dp(8);
                row.addView(shortcut,lp);
            }
            strip.addView(row);
            addView(strip,-1,-2);
            return;
        }
        LinearLayout body = body();
        if (items.isEmpty()) {
            note(body,"Нажмите ☆ на награде во вкладке «Все», чтобы добавить её в избранное.");
            body.addView(action("Все награды",accent,surface,() -> navigate(ALL,null)));
        }
        if (items.size()>1) drag = new RewardFavoriteDrag(scroll,source,items,this::requestRender);
        for (int i=0;i<items.size();i+=3) {
            LinearLayout row = box(false);
            row.setGravity(Gravity.TOP);
            row.setClipChildren(false);
            for (int j=i;j<i+3;j++) {
                View cell = j<items.size() ? tile(items.get(j)) : new View(context());
                if (drag!=null && j<items.size()) drag.add(cell);
                row.addView(cell,new LayoutParams(0,-2,1));
            }
            body.addView(row,-1,-2);
        }
    }

    private TextView status(RewardCatalog.Item item, boolean compact) {
        TextView v = text("",13,dim,false);
        v.setSingleLine(true);
        v.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,TypedValue.COMPLEX_UNIT_SP);
        long end = SvagaRewards.until(item);
        if (item.sold || !item.enabled || !item.stock && end == 0) {
            v.setTextColor(red);
            v.setText(item.remaining==0?"Лимит исчерпан":"Недоступно");
        } else if (end > RewardOrders.now()) {
            v.setTextColor(accent);
            countdown(v,end,"◷  ","",remaining(item));
        } else if (!RewardOrders.list(source.account,source.channel,item.id).isEmpty()) {
            v.setTextColor(accent);
            v.setText("В очереди");
        } else v.setText(compact ? cost(item) : remaining(item));
        return v;
    }

    private LinearLayout tile(RewardCatalog.Item item) {
        LinearLayout tile = box(true);
        tile.setPadding(dp(4),dp(14),dp(4),0);
        FrameLayout square = background(item);
        int side = dimension("icon_square_side_default",24);
        FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(side,side,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        bounds.topMargin = dimension("rewards_icon_top_margin",30);
        square.addView(image(item,16),bounds);
        if (item.sold || !item.enabled || !item.stock && SvagaRewards.until(item)==0) {
            TextView cross = RewardStatus.overlayLabel(context());
            cross.setText("❌");
            square.addView(cross,new FrameLayout.LayoutParams(bounds));
        }
        TextView cost = text(cost(item),13,Color.WHITE,true);
        cost.setBackground(SettingsScreen.rounded(0xBB0E0E10,dp(5)));
        cost.setPadding(dp(6),dp(2),dp(6),dp(2));
        FrameLayout.LayoutParams price = new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        price.bottomMargin = dimension("default_margin",8);
        square.addView(cost,price);
        RewardIcon star = new RewardIcon(context(),false);
        star.setSelected(true);
        star.setOnClickListener(v -> toggle(item));
        star.setContentDescription("Убрать из избранного "+item.title);
        square.addView(star,new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.END|Gravity.TOP));
        tile.addView(square,-1,dimension("reward_item_height",110));
        TextView name = text(item.title,14,fg,true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0,dp(6),0,0);
        tile.addView(name,-1,-2);
        tile.addView(status(item,false),-1,dp(21));
        tile.setOnClickListener(v -> details(item.id));
        return tile;
    }

    private void toggle(RewardCatalog.Item item) {
        if (current()) SvagaRewards.toggle(context(),item.id);
    }

    private static String points(int value) {
        return String.format(Locale.ROOT,"%,d",value).replace(',',' ');
    }

    private static String cost(RewardCatalog.Item item) {
        return "◈ "+points(item.cost);
    }

    private String balanceText() {
        return "Баланс: " + points(source.balance);
    }

    private TextView balanceLabel() {
        TextView value = text(balanceText(),14,fg,true);
        value.setSingleLine(true);
        value.setPadding(0,dp(6),0,dp(4));
        return value;
    }

    private int dimension(String name,int fallback) {
        int id = UiHider.res(context(),name,"dimen");
        return id==0 ? dp(fallback) : getResources().getDimensionPixelSize(id);
    }

    private FrameLayout background(RewardCatalog.Item item) {
        FrameLayout frame = new FrameLayout(context());
        int color = 0xFF9147FF;
        try { color = Color.parseColor(item.color); } catch (IllegalArgumentException ignored) {}
        frame.setBackground(SettingsScreen.rounded(color,dp(8)));
        return frame;
    }

    private View image(RewardCatalog.Item item,int fallbackSize) {
        if (!item.image.startsWith("https://static-cdn.jtvnw.net/"))
            return text("◈",fallbackSize,Color.WHITE,true);
        ImageView v = new ImageView(context());
        v.post(() -> load(v,item.image,0));
        return v;
    }

    private FrameLayout art(RewardCatalog.Item item,int size) {
        FrameLayout frame = background(item);
        frame.setLayoutParams(new LayoutParams(dp(size),dp(size)));
        int side = dp(size*3/5);
        frame.addView(image(item,size/3),new FrameLayout.LayoutParams(side,side,Gravity.CENTER));
        return frame;
    }

    private static void load(ImageView icon,String url,int attempt) {
        if (!icon.isAttachedToWindow()) return;
        Drawable image = EmoteImages.get(url);
        if (image != null) {
            Drawable.ConstantState state = image.getConstantState();
            icon.setImageDrawable(state == null ? image : state.newDrawable(icon.getResources()));
        } else if (attempt<12) icon.postDelayed(() -> load(icon,url,attempt+1),400);
    }

    private void detail(RewardCatalog.Item item) {
        LinearLayout row = box(false);
        row.addView(action("←  Назад",accent,0,() -> navigate(tab,null)));
        boolean pinned = SvagaRewards.pinned(context(),source,item.id);
        row.addView(new View(context()),new LayoutParams(0,1,1));
        row.addView(action(pinned ? "★  В избранном" : "☆  В избранное",accent,0,() -> toggle(item)));
        addView(row,-1,-2);
        LinearLayout body = body();
        body.addView(art(item,80));
        TextView title = text(item.title,20,fg,true);
        title.setPadding(0,dp(8),0,dp(4));
        body.addView(title,-1,-2);
        long end = SvagaRewards.until(item);
        boolean waiting = end > RewardOrders.now();
        String limit = remaining(item);
        TextView meta = text(limit,14,accent,false);
        if (waiting) countdown(meta,end,"◷  ",limit.isEmpty()?"":"   ·   "+limit,limit);
        body.addView(meta,-1,-2);
        int n = RewardOrders.list(source.account,source.channel,item.id).size();
        if (n>0) queue(body,item.id);
        if (item.prompt != null && !item.prompt.isEmpty()) note(body,item.prompt);
        String reason = item.remaining==0 ? "Лимит исчерпан"
                : item.sold || !item.enabled || item.cost<=0 || !item.stock && end==0 ? "Недоступно"
                : source.stream.isEmpty() ? "Нет трансляции"
                : n>=10 || n>0 && (!waiting || n>=item.remaining && item.remaining>=0) ? "Уже в очереди"
                : source.balance>=0 && source.balance<item.cost ? "Недостаточно баллов" : null;
        TextView send = action((reason!=null?reason:waiting?"Отложить за":"Получить за")+"  "+cost(item),
                Color.WHITE,0xFF9147FF,() -> submit(item,waiting));
        send.setTextSize(16);
        send.setMinHeight(dp(46));
        if (item.input && reason==null) {
            String draft = input == null ? "" : input.getText().toString();
            int cursor = input == null ? 0 : input.getSelectionStart();
            input = new RewardInput(context());
            input.setHint("Текст для награды");
            input.setTextColor(fg);
            input.setHintTextColor(dim);
            input.setBackground(SettingsScreen.rounded(surface,dp(8)));
            input.setPadding(dp(12),dp(10),dp(12),dp(10));
            input.setMinLines(2);
            input.setMaxLines(5);
            input.setTextSize(16);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
            TextView counter = text("",12,dim,false);
            counter.setGravity(Gravity.END);
            input.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
                public void onTextChanged(CharSequence s,int a,int b,int c) {}
                public void afterTextChanged(Editable s) {
                    counter.setText(s.length()+" / 500");
                    send.setEnabled(!s.toString().trim().isEmpty());
                    send.setAlpha(send.isEnabled()?1f:0.5f);
                }
            });
            input.setText(draft);
            input.setSelection(Math.max(0,Math.min(cursor,input.length())));
            body.addView(input,-1,-2);
            body.addView(counter,-1,-2);
        }
        if (reason != null) {
            send.setEnabled(false);
            send.setAlpha(0.55f);
        }
        LayoutParams lp = new LayoutParams(-1,-2);
        lp.setMargins(dp(16),dp(6),dp(16),dp(6));
        if (source.balance >= 0) addView(balanceLabel(),-1,-2);
        addView(send,lp);
        if (waiting && reason==null) {
            TextView hint = text("Баллы спишутся при получении награды.",13,dim,false);
            hint.setPadding(0,0,0,dp(8));
            addView(hint,-1,-2);
        }
    }

    private void submit(RewardCatalog.Item item,boolean deferred) {
        if (!current() || !item.id.equals(selected) || source.items.get(selected) != item) return;
        long end = SvagaRewards.until(item);
        // Never reinterpret a tap on "defer" as permission to redeem immediately.
        if (deferred != (end>RewardOrders.now())) { requestRender(); return; }
        String draft = input == null ? "" : input.getText().toString().trim();
        RewardOrders.Order order = new RewardOrders.Order(source,item,draft,deferred);
        if (deferred) order.due = end;
        if (RewardOrders.add(order)) navigate(deferred?QUEUE:tab,null);
    }

    private void queue(LinearLayout body,String filter) {
        boolean global = grid==null;
        String channel = global ? null : ChannelTracker.getCurrentChannelId();
        ArrayList<RewardOrders.Order> jobs = RewardOrders.list(TwitchAuth.getUserId(),channel,filter);
        if (global) body.setPadding(dp(14),0,dp(14),dp(12));
        if (jobs.isEmpty()) {
            note(body,"Нет отложенных отправок.");
            if (!global) body.addView(action("К наградам",accent,surface,() -> navigate(ALL,null)));
            return;
        }
        if (filter!=null) body.addView(action("В очереди · "+jobs.size()+"    Все заявки →",accent,0,
                () -> navigate(QUEUE,null)),-1,-2);
        for (RewardOrders.Order job : jobs) {
            RewardCatalog.Item item = job.item;
            LinearLayout row = box(false);
            row.setPadding(0,dp(12),0,dp(10));
            row.setGravity(Gravity.TOP);
            if (filter==null) row.addView(art(item,50));
            LinearLayout info = box(true);
            info.setPadding(filter==null?dp(12):0,0,0,0);
            LinearLayout header = box(false);
            TextView title = text(item.title,16,fg,true);
            title.setGravity(Gravity.START);
            header.addView(title,new LayoutParams(0,-2,1));
            header.addView(text(cost(item),14,dim,false));
            if (!global && filter==null) row.setOnClickListener(v -> details(item.id));
            info.addView(header,-1,-2);
            String login = global ? ChannelTracker.loginOf(job.channel) : null;
            String message = global ? (login==null?job.channel:login) + (job.text.isEmpty()?"":" · "+job.text)
                    : job.text;
            if (!message.isEmpty()) {
                TextView value = text(message,14,dim,false);
                value.setGravity(Gravity.START);
                value.setPadding(0,dp(4),0,dp(5));
                info.addView(value,-1,-2);
            }
            LinearLayout buttons = box(false);
            boolean head = RewardOrders.list(job.account,job.channel,item.id).get(0)==job;
            if (confirming == job) {
                buttons.addView(action("Да, отменить",red,surface,() -> {
                    confirming = null;
                    RewardOrders.cancel(job);
                    requestRender();
                }));
                buttons.addView(action("Назад",fg,0,() -> { confirming=null; requestRender(); }));
            } else {
                TextView when = text("Следующая",14,accent,true);
                when.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                if (head) countdown(when,job.due,"Через ","",job.stopRetries?"Ждём ответ":"Отправка…");
                buttons.addView(when,new LayoutParams(0,-2,1));
                if (!job.stopRetries && job.deferred)
                    buttons.addView(action("Отменить",accent,surface,() -> { confirming=job; requestRender(); }));
            }
            info.addView(buttons,-1,-2);
            row.addView(info,new LayoutParams(0,-2,1));
            body.addView(row,-1,-2);
            divider(body);
        }
        if (filter==null) {
            note(body,"Если тебя опередят, повторим попытку к концу следующего кулдауна. Очередь действует до конца стрима, пока приложение работает.");
            if (confirming!=null) note(body,"Отмена остановит следующие попытки. Уже отправленный запрос отозвать нельзя.");
        }
    }
}
