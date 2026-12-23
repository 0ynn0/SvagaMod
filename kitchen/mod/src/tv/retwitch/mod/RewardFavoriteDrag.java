package tv.retwitch.mod;

import android.content.ClipData;
import android.view.DragEvent;
import android.view.View;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/** Local drag within the favorites grid. Keep the actual rows stable until drop. */
final class RewardFavoriteDrag implements View.OnDragListener {
    private final ScrollView scroll;
    private final RewardCatalog catalog;
    private final List<RewardCatalog.Item> items;
    private final ArrayList<View> tiles = new ArrayList<>();
    private final Runnable repaint;
    private final Runnable pan = this::scrollStep;
    private final int edge, step;
    private int from = -1, to, dy;
    private float x, y;

    RewardFavoriteDrag(ScrollView scroll, RewardCatalog catalog, List<RewardCatalog.Item> items, Runnable repaint) {
        this.scroll = scroll;
        this.catalog = catalog;
        this.items = items;
        this.repaint = repaint;
        float density = scroll.getResources().getDisplayMetrics().density;
        edge = Math.round(44*density);
        step = Math.round(6*density);
        scroll.setOnDragListener(this);
    }

    void add(View tile) {
        tiles.add(tile);
        tile.setOnLongClickListener(v -> v.startDragAndDrop(ClipData.newPlainText("reward",""),
                new View.DragShadowBuilder(v),v,0));
    }

    boolean active() { return from>=0; }

    @Override public boolean onDrag(View view, DragEvent event) {
        if (event.getAction()==DragEvent.ACTION_DRAG_STARTED) {
            from = tiles.indexOf(event.getLocalState());
            if (!active()) return false;
            to = from;
            tiles.get(from).setAlpha(0.25f);
            return true;
        }
        if (!active() || event.getLocalState()!=tiles.get(from)) return false;
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_LOCATION:
                x = event.getX();
                y = event.getY();
                preview(position());
                int band = Math.min(edge,scroll.getHeight()/4);
                int speed = y<band ? -step : y>scroll.getHeight()-band ? step : 0;
                if (dy!=speed) {
                    stopScroll();
                    dy = speed;
                    if (dy!=0) scroll.postOnAnimation(pan);
                }
                break;
            case DragEvent.ACTION_DRAG_EXITED:
                stopScroll();
                preview(from);
                break;
            case DragEvent.ACTION_DROP:
                stopScroll();
                x = event.getX();
                y = event.getY();
                if (x<0 || y<0 || x>=scroll.getWidth() || y>=scroll.getHeight()) return false;
                int target = position();
                if (target!=from) SvagaRewards.moveFavorite(scroll.getContext(),catalog,
                        items.get(from).id,items.get(target).id);
                break;
            case DragEvent.ACTION_DRAG_ENDED:
                cancel();
                // Apply any catalog or countdown changes deferred during the drag.
                repaint.run();
                break;
        }
        return true;
    }

    private void stopScroll() {
        scroll.removeCallbacks(pan);
        dy = 0;
    }

    private void scrollStep() {
        if (!active() || dy==0 || !scroll.isAttachedToWindow()) return;
        int old = scroll.getScrollY();
        scroll.scrollBy(0,dy);
        if (scroll.getScrollY()==old) return;
        preview(position());
        scroll.postOnAnimation(pan);
    }

    // Hit-test layout bounds, ignoring preview translations and allowing an incomplete final row.
    private int position() {
        float contentY = y + scroll.getScrollY() - scroll.getChildAt(0).getTop();
        int nearest = tiles.size()-1;
        View hitRow = null;
        float distance = Float.MAX_VALUE;
        for (int i=0;i<tiles.size();i++) {
            View cell = tiles.get(i);
            View row = (View)cell.getParent();
            if (contentY>=row.getBottom()) continue;
            if (hitRow!=null && hitRow!=row) break;
            hitRow = row;
            float dx = Math.abs(x-row.getLeft()-cell.getLeft()-cell.getWidth()/2f);
            if (dx<distance) {
                nearest = i;
                distance = dx;
            }
        }
        return nearest;
    }

    private void preview(int target) {
        if (target==to) return;
        int first = Math.min(from,Math.min(to,target));
        int last = Math.max(from,Math.max(to,target));
        to = target;
        for (int i=first;i<=last;i++) {
            int slot = i;
            if (i==from) slot = to;
            else if (from<i && i<=to) slot--;
            else if (to<=i && i<from) slot++;
            View cell = tiles.get(i), dest = tiles.get(slot);
            View row = (View)cell.getParent(), destRow = (View)dest.getParent();
            cell.animate().translationX(dest.getLeft()-cell.getLeft())
                    .translationY(destRow.getTop()-row.getTop()).setDuration(120).start();
        }
    }

    void cancel() {
        stopScroll();
        if (!active()) return;
        tiles.get(from).setAlpha(1f);
        from = -1;
        for (View cell : tiles) {
            cell.animate().cancel();
            cell.setTranslationX(0);
            cell.setTranslationY(0);
        }
    }
}
