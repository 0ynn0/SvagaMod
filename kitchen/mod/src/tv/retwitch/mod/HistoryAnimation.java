package tv.retwitch.mod;

import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Finish Robotty additions and the moves they cause before the first draw. RecyclerView queues
 * the animation after binding, during layout. Disabling the animator for the whole
 * list would also suppress live additions in the same layout pass.
 */
final class HistoryAnimation implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private static final int TAG = 0x7e700d88;
    private static Method getAnimator;
    private static Method endAnimation;
    private final View view;
    private final Object holder;

    private HistoryAnimation(View view, Object holder) {
        this.view = view;
        this.holder = holder;
    }

    static void bind(View view, Object holder, boolean historical) {
        Object previous = view.getTag(TAG);
        if (previous instanceof HistoryAnimation) ((HistoryAnimation) previous).clear();
        if (!historical) {
            // An existing row may slide out over the first history row, even with a zero move duration.
            view.setTag(TAG, holder);
            return;
        }
        HistoryAnimation pending = new HistoryAnimation(view, holder);
        view.setTag(TAG, pending);
        view.addOnAttachStateChangeListener(pending);
        // A prefetched row may not have a parent at bind time.
        if (view.isAttachedToWindow()) pending.onViewAttachedToWindow(view);
    }

    @Override public void onViewAttachedToWindow(View v) {
        v.getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override public void onViewDetachedFromWindow(View v) {
        clear();
    }

    private void clear() {
        view.removeOnAttachStateChangeListener(this);
        view.getViewTreeObserver().removeOnPreDrawListener(this);
        view.setTag(TAG, holder);
    }

    @Override public boolean onPreDraw() {
        if (view.getTag(TAG) != this) return true; // rebound during the same traversal
        try {
            if (!(view.getParent() instanceof ViewGroup)) return true;
            ViewGroup list = (ViewGroup) view.getParent();
            if (getAnimator == null || !getAnimator.getDeclaringClass().isInstance(list)) {
                Method getter = list.getClass().getMethod("getItemAnimator");
                endAnimation = findEndAnimation(getter.getReturnType(), holder);
                getAnimator = getter;
            }
            if (endAnimation == null) return true;
            Object animator = getAnimator.invoke(list);
            if (animator == null) return true;
            // One pass for all history binds in this frame. Finishing an outgoing
            // holder may remove its child. Live additions keep their normal fade.
            for (int i = list.getChildCount() - 1; i >= 0; i--) {
                View child = list.getChildAt(i);
                Object tag = child.getTag(TAG);
                if (tag instanceof HistoryAnimation) {
                    HistoryAnimation pending = (HistoryAnimation) tag;
                    pending.clear();
                    endAnimation.invoke(animator, pending.holder);
                } else if (tag != null && child.getTranslationY() != 0f) {
                    endAnimation.invoke(animator, tag);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w("RTRecentMessages", "Cannot finish history row animation", e);
        } finally {
            if (view.getTag(TAG) == this) clear();
        }
        return true;
    }

    // R8 renames RecyclerView.ItemAnimator.endAnimation(ViewHolder). It is the only
    // abstract void method taking a single holder. Leave unfamiliar animators alone.
    static Method findEndAnimation(Class<?> type, Object holder) {
        Method found = null;
        for (Method method : type.getMethods()) {
            if (!Modifier.isAbstract(method.getModifiers()) || method.getReturnType() != void.class) continue;
            Class<?>[] args = method.getParameterTypes();
            if (args.length != 1 || !args[0].isInstance(holder)) continue;
            if (found != null) return null;
            found = method;
        }
        return found;
    }
}
