package tv.retwitch.mod;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Objects;

/** The native binder supplies the current offer; only a matching, explicitly confirmed offer can be sent. */
public final class PredictionAllIn {
    private static final String TAG = "RTPredictionAllIn";
    private static final int TAG_KEY = 0x7e700db0;
    static final int CAP = 250000;
    private static final ThreadLocal<String> BUILDING_ID = new ThreadLocal<>();

    private PredictionAllIn() {
    }

    /** The native state builders are synchronous; capture before getOutcomes replaces the event register. */
    public static void noteEvent(Object event) {
        try {
            BUILDING_ID.remove();
            if (event != null && Toggles.on(Toggles.PREDICTION_ALL_IN)) {
                Object id = event.getClass().getMethod("getId").invoke(event);
                if (id instanceof String) BUILDING_ID.set((String) id);
            }
        } catch (Throwable t) {
            failed(null, "prediction id failed", t, false);
        }
    }

    /** Called immediately after the native active-state constructor, on the same thread. */
    public static void attachState(Object state) {
        try {
            String id = BUILDING_ID.get();
            if (state != null && id != null) state.getClass().getField("retwitchPredictionId").set(state, id);
        } catch (Throwable t) {
            failed(null, "prediction state id failed", t, false);
        } finally {
            BUILDING_ID.remove();
        }
    }

    private static TextView buttonFor(TextView anchor) {
        if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) return null;
        String name = anchor.getResources().getResourceEntryName(anchor.getId());
        name = "outcome_left_spend".equals(name) ? "rt_prediction_all_in_left"
                : "outcome_right_spend".equals(name) ? "rt_prediction_all_in_right" : "rt_prediction_all_in";
        return ((ViewGroup) anchor.getParent()).findViewById(UiHider.id(anchor.getContext(), name));
    }

    public static void bindFailed(TextView anchor, Throwable error) {
        try {
            TextView button = buttonFor(anchor);
            if (button != null) {
                button.setEnabled(false);
                Binding binding = (Binding) button.getTag(TAG_KEY);
                if (binding != null) {
                    binding.current = null;
                    binding.dismiss();
                }
            }
        } catch (Throwable t) {
            failed(anchor, "binding cleanup failed", t, false);
        }
        failed(anchor, "native binding failed", error, false);
    }

    static int amount(int balance, int contributed) {
        return Math.min(Math.max(0, balance), Math.max(0, CAP - Math.max(0, contributed)));
    }

    static final class Offer {
        final String id, outcome;
        final int index, amount;
        final boolean eligible;
        final Object dispatcher, bridge;
        boolean consumed;

        Offer(String id, int index, String outcome, int balance, int contributed, boolean eligible,
                Object dispatcher, Object bridge) {
            this.id = id;
            this.index = index;
            this.outcome = outcome;
            this.amount = amount(balance, contributed);
            this.eligible = eligible && id != null && !id.isEmpty() && index >= 0 && outcome != null && this.amount > 0;
            this.dispatcher = dispatcher;
            this.bridge = bridge;
        }

        boolean matches(Offer current) {
            return eligible && current != null && current.eligible && index == current.index
                    && amount == current.amount && Objects.equals(id, current.id) && Objects.equals(outcome, current.outcome);
        }

        boolean claim(Offer current) {
            if (consumed || !matches(current)) return false;
            consumed = true;
            return true;
        }
    }

    private static final class Binding implements View.OnAttachStateChangeListener {
        final TextView button;
        Offer current, pending;
        AlertDialog dialog;

        Binding(TextView button) {
            this.button = button;
            button.addOnAttachStateChangeListener(this);
        }

        void dismiss() {
            AlertDialog old = dialog;
            dialog = null;
            pending = null;
            if (old != null) old.dismiss();
        }

        @Override public void onViewAttachedToWindow(View view) {
        }

        @Override public void onViewDetachedFromWindow(View view) {
            try {
                current = null;
                dismiss();
            } catch (Throwable t) {
                failed(view, "detach failed", t, false);
            }
        }
    }

    /** Injected wrapper always calls this, including inactive states, so a closed prediction loses its offer. */
    public static void bind(TextView anchor, String predictionId, int index, String outcome, int balance,
            int contributed, boolean eligible, Object dispatcher, Object bridge, int color) {
        try {
            TextView button = buttonFor(anchor);
            if (button == null) return;
            Binding binding = (Binding) button.getTag(TAG_KEY);
            if (binding == null) {
                binding = new Binding(button);
                button.setTag(TAG_KEY, binding);
            }
            boolean enabled = Toggles.on(Toggles.PREDICTION_ALL_IN);
            Offer next = new Offer(predictionId, index, outcome, balance, contributed, enabled && eligible, dispatcher, bridge);
            if (next.matches(binding.current) && binding.current.consumed) next.consumed = true;
            binding.current = next;
            if (binding.pending != null && !binding.pending.matches(next)) binding.dismiss();
            button.setVisibility(next.eligible ? View.VISIBLE : View.INVISIBLE);
            button.setEnabled(next.eligible && !next.consumed);
            button.setText(Strings.pickf("Ва-банк: %d", "All in: %d", next.amount));
            button.setContentDescription(Strings.pickf("Поставить %d на «%s»", "Place %d on \"%s\"", next.amount, outcome));
            button.setBackgroundTintList(ColorStateList.valueOf(anchor.getContext().getColor(color)));
            final Binding bound = binding;
            button.setOnClickListener(next.eligible ? v -> confirm(bound) : null);
            ViewGroup row = (ViewGroup) button.getParent();
            boolean any = false;
            for (int i = 0; i < row.getChildCount(); i++) any |= row.getChildAt(i).getVisibility() == View.VISIBLE;
            row.setVisibility(any ? View.VISIBLE : View.GONE);
        } catch (Throwable t) {
            bindFailed(anchor, t);
        }
    }

    private static void confirm(Binding binding) {
        try {
            Offer wanted = binding.current;
            if (binding.dialog != null || wanted == null || !wanted.eligible || wanted.consumed || !binding.button.isEnabled()
                    || !binding.button.isShown() || !Toggles.on(Toggles.PREDICTION_ALL_IN)) return;
            AlertDialog dialog = new AlertDialog.Builder(binding.button.getContext())
                    .setTitle(Strings.pick("Ва-банк", "All in"))
                    .setMessage(Strings.pickf("Поставить %d баллов на «%s»?", "Place %d points on \"%s\"?", wanted.amount, wanted.outcome))
                    .setPositiveButton(Strings.pick("Поставить", "Place"), (d, which) -> place(binding, wanted))
                    .setNegativeButton(Strings.cancel(), null).create();
            binding.pending = wanted;
            binding.dialog = dialog;
            dialog.setOnDismissListener(d -> {
                try {
                    if (binding.dialog == dialog) {
                        binding.dialog = null;
                        binding.pending = null;
                    }
                } catch (Throwable t) {
                    failed(binding.button, "dismiss failed", t, false);
                }
            });
            dialog.show();
        } catch (Throwable t) {
            failed(binding.button, "confirm failed", t, true);
        }
    }

    private static void place(Binding binding, Offer wanted) {
        try {
            Offer current = binding.current;
            if (binding.pending != wanted || !binding.button.isAttachedToWindow() || !binding.button.isShown()
                    || !binding.button.isEnabled() || !Toggles.on(Toggles.PREDICTION_ALL_IN) || !wanted.claim(current)) return;
            current.consumed = true;
            binding.button.setEnabled(false);
            // The generated native bridge keeps Twitch's own validation, conditions and request handling.
            current.bridge.getClass().getMethod("retwitchAllIn", Object.class, int.class, int.class)
                    .invoke(current.bridge, current.dispatcher, current.index, current.amount);
        } catch (Throwable t) {
            failed(binding.button, "place failed", t, true);
        }
    }

    private static void failed(View view, String where, Throwable t, boolean toast) {
        Log.w(TAG, where, t);
        CrashReporter.report(TAG, where, t);
        if (toast && view != null) {
            try {
                Toast.makeText(view.getContext(), Strings.pick("Не удалось сделать ставку", "Couldn't place the prediction"), Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
                // A closing window may no longer have a usable context.
            }
        }
    }
}
