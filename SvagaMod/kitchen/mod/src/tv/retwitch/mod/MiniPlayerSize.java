package tv.retwitch.mod;

import android.content.Context;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Saves accepted native pinch sizes; never resizes the video surface or the system PiP window. */
final class MiniPlayerSize {
    private static final String TAG = "RTMiniSize";
    private static final int OWNER = 0x7e700d87;
    private static final String SIZE = "tv.twitch.android.util.Size";
    private static boolean touching, pinching;

    private MiniPlayerSize() { }

    static void onTouch(MotionEvent event) {
        int action = event.getActionMasked();
        touching = action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        pinching = event.getPointerCount() > 1 && action != MotionEvent.ACTION_CANCEL;
    }

    static void apply(View theatre) {
        if (!Toggles.on(Toggles.REMEMBER_MINI_SIZE)) {
            Object old = theatre.getTag(OWNER);
            if (old instanceof State) ((State) old).applied = Integer.MIN_VALUE;
            return;
        }
        if (!theatre.getClass().getName().equals("tv.twitch.android.shared.ui.elements.draggable.ConstraintTheatreContainerView")) return;
        Object tag = theatre.getTag(OWNER);
        if (tag == Boolean.FALSE) return;
        State state = (State) tag;
        try {
            if (state == null) {
                state = new State(theatre);
                theatre.setTag(OWNER, state);
            }
            if (state.failed) return;
            state.wrap();
            View child = (View) state.child.invoke(theatre);
            int width = theatre.getWidth(), height = theatre.getHeight();
            boolean mini = child != null && child.isShown() && child.getWidth() > 0
                    && child.getHeight() > 0 && child.getWidth() < width - 2;
            if (!mini) { state.applied = Integer.MIN_VALUE; return; }
            if (touching || theatre.isLayoutRequested() || child.isLayoutRequested()) return;
            int preferred = PlayerSettings.miniWidthPermille();
            if (preferred == 0) return; // No ReTwitch selection: leave Twitch's own saved size alone.
            if (preferred == state.applied && width == state.width && height == state.height) return;
            Context c = theatre.getContext();
            int shortSide = Math.min(width, height);
            int nativeDefault = Math.max(dimension(c, "overlay_thumbnail_min_width", 0),
                    (int) (dimension(c, "overlay_thumbnail_height", 90) * 16f / 9f));
            int min = Math.min(nativeDefault, shortSide / 3);
            int max = shortSide - 2 * dimension(c, "default_margin_half", 4);
            int maxHeight = height - dimension(c, "mini_player_bottom_margin", 61) - 1;
            int desired = preferred == -1 ? nativeDefault : Math.round(shortSide * preferred / 1000f);
            int[] size = fit(desired, child.getWidth(), child.getHeight(), min, max, maxHeight);
            if (size == null) return;
            state.applied = preferred;
            state.width = width;
            state.height = height;
            if (size[0] == child.getWidth() && size[1] == child.getHeight()) return;
            state.applying = true;
            try { state.resize.invoke(theatre, state.size.newInstance(size[0], size[1])); }
            finally { state.applying = false; }
            Log.d(TAG, "restored " + size[0] + "x" + size[1]);
        } catch (Throwable t) {
            if (state != null) state.failed = true;
            theatre.setTag(OWNER, Boolean.FALSE);
            Log.w(TAG, "mini player size unavailable", t);
            CrashReporter.report(TAG, "mini player size unavailable", t);
        }
    }

    private static int dimension(Context c, String name, int fallbackDp) {
        int id = UiHider.res(c, name, "dimen");
        return id != 0 ? c.getResources().getDimensionPixelSize(id)
                : Math.round(fallbackDp * c.getResources().getDisplayMetrics().density);
    }

    static int savedWidth(int width, int shortSide) {
        if (width <= 0 || shortSide <= 0 || width > shortSide) return 0;
        return Math.max(1, Math.min(1000, Math.round(width * 1000f / shortSide)));
    }

    /** Keeps the current native aspect ratio and the same strict height bound as Twitch's pinch. */
    static int[] fit(int desired, int width, int height, int min, int max, int maxHeight) {
        if (desired <= 0 || width <= 0 || height <= 0 || min <= 0 || max < min || maxHeight <= 0) return null;
        double ratio = (double) height / width;
        int allowed = Math.min(max, (int) Math.floor(maxHeight / ratio));
        if (allowed < min) return null;
        int out = Math.max(min, Math.min(allowed, desired));
        return new int[]{out, Math.min(maxHeight, Math.max(1, (int) Math.round(out * ratio)))};
    }

    private static final class State {
        final View theatre;
        final Method getter, setter, child, resize, getWidth;
        final Constructor<?> size;
        final Class<?> callbackType;
        Object wrapper;
        int applied = Integer.MIN_VALUE, width, height;
        boolean applying, failed;

        State(View view) throws Exception {
            theatre = view;
            Class<?> cls = view.getClass();
            getter = cls.getMethod("getOnMiniSizeUpdated");
            callbackType = getter.getReturnType();
            setter = cls.getMethod("setOnMiniSizeUpdated", callbackType);
            child = cls.getMethod("getDraggableChildView");
            Method found = null;
            for (Method m : cls.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == void.class && p.length == 1 && p[0].getName().equals(SIZE)) {
                    if (found != null) throw new IllegalStateException("Ambiguous mini size setter");
                    found = m;
                }
            }
            if (found == null) throw new NoSuchMethodException("Mini size setter");
            resize = found;
            Class<?> type = resize.getParameterTypes()[0];
            size = type.getConstructor(int.class, int.class);
            getWidth = type.getMethod("getWidth");
        }

        void wrap() throws Exception {
            Object original = getter.invoke(theatre);
            if (original == null || original == wrapper) return;
            wrapper = Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    if (method.getName().equals("equals")) return proxy == args[0];
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    return "ReTwitch mini size callback";
                }
                Object result;
                try { result = method.invoke(original, args); }
                catch (InvocationTargetException e) { throw e.getCause(); }
                try {
                    if (pinching && !applying && !failed && Toggles.on(Toggles.REMEMBER_MINI_SIZE)
                            && args != null && args.length == 1 && args[0] != null) {
                        int actual = ((Number) getWidth.invoke(args[0])).intValue();
                        int value = savedWidth(actual, Math.min(theatre.getWidth(), theatre.getHeight()));
                        if (value > 0) {
                            PlayerSettings.setMiniWidthPermille(theatre.getContext(), value);
                            applied = value;
                            width = theatre.getWidth();
                            height = theatre.getHeight();
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "save mini player size failed", t);
                    CrashReporter.report(TAG, "save mini player size failed", t);
                }
                return result;
            });
            setter.invoke(theatre, wrapper);
        }
    }
}
