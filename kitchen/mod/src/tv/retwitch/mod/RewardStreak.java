package tv.retwitch.mod;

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

    static void bind(View decor,View theatre,String channel) {
        RewardStreak visit = (RewardStreak)decor.getTag(VISIT);
        if (theatre == null) {
            if (visit != null) decor.setTag(VISIT,null);
            return;
        }
        if (visit == null || visit.theatre != theatre || !Objects.equals(visit.channel,channel)) {
            visit = new RewardStreak(theatre,channel);
            decor.setTag(VISIT,visit);
        }
        for (View view : UiHider.findAll(decor.getContext(),decor,"copo_milestone_streak_tracker")) {
            if (view instanceof FrameLayout) visit.update((FrameLayout)view);
        }
    }

    private void update(FrameLayout tracker) {
        int id = UiHider.id(tracker.getContext(),"milestone_item_container");
        View content = id == 0 ? null : tracker.findViewById(id);
        if (content == null) return;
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
        int size = Math.round(40*tracker.getResources().getDisplayMetrics().density);
        if (content.getTag(PADDED)==null) {
            content.setPadding(content.getPaddingLeft(),content.getPaddingTop(),
                    content.getPaddingRight()+size,content.getPaddingBottom());
            content.setTag(PADDED,Boolean.TRUE);
        }
        // Twitch may replace the footer contents while keeping the parent FrameLayout.
        RewardIcon close = null;
        for (int i=0;i<tracker.getChildCount();i++) {
            View child = tracker.getChildAt(i);
            if (child instanceof RewardIcon) close = (RewardIcon)child;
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
        close.setVisibility(content.getVisibility());
    }
}
