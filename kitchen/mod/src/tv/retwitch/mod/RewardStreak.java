package tv.retwitch.mod;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import java.util.Objects;

/** The theatre outlives the points sheet. Forget the dismissal when this visit ends. */
final class RewardStreak {
    private static final int VISIT = 0x7e706033, HIDDEN = 0x7e706034, PADDED = 0x7e706035;
    private final View theatre;
    private final String channel;
    private boolean dismissed;

    private RewardStreak(View theatre,String channel) {
        this.theatre = theatre;
        this.channel = channel;
    }

    private static RewardStreak visit(View decor,View theatre,String channel) {
        RewardStreak visit = (RewardStreak)decor.getTag(VISIT);
        if (visit == null || visit.theatre != theatre || !Objects.equals(visit.channel,channel)) {
            visit = new RewardStreak(theatre,channel);
            decor.setTag(VISIT,visit);
        }
        return visit;
    }

    // The rewards window can have its own view tree. Its footer is a sibling of
    // the list, while dismissal belongs to the activity across sheet recreations.
    static void fromSheet(View list) {
        if (!(list.getParent() instanceof View)) return;
        int id = UiHider.id(list.getContext(),"copo_milestone_streak_tracker");
        if (id==0) return;
        View tracker = ((View)list.getParent()).findViewById(id);
        if (!(tracker instanceof FrameLayout)) return;
        Activity activity = SettingsBackup.activity(list.getContext());
        View decor = activity==null ? list.getRootView() : activity.getWindow().getDecorView();
        RewardStreak current = (RewardStreak)decor.getTag(VISIT);
        visit(decor,current==null ? null : current.theatre,ChannelTracker.getCurrentChannelId())
                .update((FrameLayout)tracker);
    }

    static void bind(View decor,View theatre,String channel) {
        RewardStreak visit = visit(decor,theatre,channel);
        for (View view : UiHider.findAll(decor.getContext(),decor,"copo_milestone_streak_tracker")) {
            if (view instanceof FrameLayout) visit.update((FrameLayout)view);
        }
    }

    private void update(FrameLayout tracker) {
        if (dismissed) {
            if (tracker.getVisibility()==View.VISIBLE) {
                tracker.setTag(HIDDEN,Boolean.TRUE);
                tracker.setVisibility(View.GONE);
            }
            return;
        }
        if (tracker.getTag(HIDDEN)!=null) {
            tracker.setTag(HIDDEN,null);
            tracker.setVisibility(View.VISIBLE);
        }
        // The delegate may replace its root, clear its XML id, or attach after the list.
        RewardIcon close = null;
        View content = null;
        for (int i=0;i<tracker.getChildCount();i++) {
            View child = tracker.getChildAt(i);
            if (child instanceof RewardIcon) close = (RewardIcon)child;
            else if (child.getVisibility()==View.VISIBLE) content = child;
        }
        if (content==null) {
            if (close!=null) close.setVisibility(View.GONE);
            return;
        }
        int size = Math.round(40*tracker.getResources().getDisplayMetrics().density);
        if (content.getTag(PADDED)==null) {
            content.setPadding(content.getPaddingLeft(),content.getPaddingTop(),
                    content.getPaddingRight()+size,content.getPaddingBottom());
            content.setTag(PADDED,Boolean.TRUE);
        }
        if (close==null) {
            close = new RewardIcon(tracker.getContext(),true);
            close.setContentDescription("Скрыть серию просмотров до следующего открытия стрима");
            tracker.addView(close,new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.RIGHT));
        }
        if (close.getTag(VISIT)!=this) {
            close.setTag(VISIT,this);
            close.setOnClickListener(v -> {
                dismissed = true;
                update(tracker);
            });
        }
        close.setVisibility(View.VISIBLE);
        close.setElevation(content.getZ()+size/5f);
        if (tracker.getChildAt(tracker.getChildCount()-1)!=close) close.bringToFront();
    }
}
