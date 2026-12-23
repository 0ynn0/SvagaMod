package tv.retwitch.mod;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager.LayoutParams;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/** Inline reward editor. The chat IME observer must not switch panels for this field. */
final class RewardInput extends EditText {
    private static final int GUARD = 0x7e706036;
    private Guard guard;

    RewardInput(Context context) {
        super(context);
        setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        setOnEditorActionListener((view,action,event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            hideKeyboard();
            return true;
        });
        setOnFocusChangeListener((view,focused) -> {
            if (focused) begin();
            else end();
        });
    }

    void hideKeyboard() {
        InputMethodManager keyboard = getContext().getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(getWindowToken(),0);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (hasFocus() && guard==null) begin();
    }

    @Override protected void onDetachedFromWindow() {
        end();
        super.onDetachedFromWindow();
    }

    private void begin() {
        Activity activity = SettingsBackup.activity(getContext());
        if (activity == null) activity = SettingsBackup.activity(getRootView().getContext());
        if (activity == null || activity.getWindow().getDecorView()!=getRootView()) return;
        Window window = activity.getWindow();
        Guard existing = (Guard)getRootView().getTag(GUARD);
        if (existing != null) {
            guard = existing;
            guard.claim(this);
            return;
        }
        OnApplyWindowInsetsListener listener = twitchListener(activity,getRootView());
        if (listener != null) protect(window,listener);
    }

    void protect(Window window,OnApplyWindowInsetsListener listener) {
        guard = new Guard(window,listener);
        guard.claim(this);
    }

    private void end() {
        if (guard == null) return;
        guard.release(this);
        guard = null;
    }

    // Twitch 31.9 registers the landing activity's windowInsetsHolder on the decor.
    // On R+ AndroidX no longer tags the delegate. Recreate the same public adapter
    // as mda0.b(View); leave other hosts and compat dispatchers untouched.
    private static OnApplyWindowInsetsListener twitchListener(Activity activity,View decor) {
        try {
            ClassLoader loader = activity.getClassLoader();
            Class<?> base = loader.loadClass("mm50");
            if (!base.isInstance(activity)) return null;
            Object holder = base.getField("e").get(activity);
            if (holder == null || !holder.getClass().getName().equals("mda0")
                    || holder.getClass().getField("b").get(holder)!=decor) return null;
            int compat = UiHider.id(activity,"tag_compat_insets_dispatch");
            if (compat!=0 && decor.getTag(compat)!=null) return null;
            if (Build.VERSION.SDK_INT < 30) {
                int key = UiHider.id(activity,"tag_on_apply_window_listener");
                return key==0 ? null : (OnApplyWindowInsetsListener)decor.getTag(key);
            }
            Object callback = loader.loadClass("d91").getConstructor(Object.class,int.class)
                    .newInstance(holder,4);
            return (OnApplyWindowInsetsListener)loader.loadClass("bv80")
                    .getConstructor(View.class,loader.loadClass("k1s")).newInstance(decor,callback);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static final class Guard implements OnApplyWindowInsetsListener,Runnable {
        private final Window window;
        private final View decor;
        private final OnApplyWindowInsetsListener original;
        private final int oldMode,panMode;
        private RewardInput owner;

        Guard(Window window,OnApplyWindowInsetsListener original) {
            this.window = window;
            this.decor = window.getDecorView();
            this.original = original;
            oldMode = window.getAttributes().softInputMode;
            panMode = (oldMode & ~LayoutParams.SOFT_INPUT_MASK_ADJUST) | LayoutParams.SOFT_INPUT_ADJUST_PAN;
            decor.setTag(GUARD,this);
            decor.setOnApplyWindowInsetsListener(this);
            setMode(panMode);
        }

        private void setMode(int mode) {
            LayoutParams params = window.getAttributes();
            if (params.softInputMode == mode) return;
            params.softInputMode = mode;
            window.setAttributes(params);
        }

        void claim(RewardInput input) {
            decor.removeCallbacks(this);
            owner = input;
        }

        void release(RewardInput input) {
            if (owner != input) return;
            owner = null;
            // A timer/catalog redraw can replace the editor in this same layout pass.
            if (decor.isAttachedToWindow()) decor.post(this);
            else run();
        }

        @Override public WindowInsets onApplyWindowInsets(View view,WindowInsets insets) {
            if (owner != null && (Build.VERSION.SDK_INT < 30 || insets.isVisible(WindowInsets.Type.ime()))) {
                // Preserve platform dispatch and panning without notifying chat of this IME.
                return view.onApplyWindowInsets(insets);
            }
            return original.onApplyWindowInsets(view,insets);
        }

        @Override public void run() {
            if (owner!=null || decor.getTag(GUARD)!=this) return;
            decor.setTag(GUARD,null);
            decor.setOnApplyWindowInsetsListener(original);
            if (window.getAttributes().softInputMode==panMode) setMode(oldMode);
            decor.requestApplyInsets();
        }
    }
}
