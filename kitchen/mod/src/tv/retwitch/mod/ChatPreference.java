package tv.retwitch.mod;

import android.content.Context;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import kotlin.jvm.functions.Function1;

/** Arguments and callback for Twitch's own My Preferences switch, called by ChatPreferencesPatch. */
public final class ChatPreference implements Function1<Boolean, Object> {
    public final String title;
    public final boolean checked;
    private final String owner;
    private final Object unit;

    private ChatPreference(Context context, String owner, Object unit) {
        this.owner = owner;
        this.unit = unit;
        title = Strings.pick("Автоактивация подарков Tribute", "Auto-claim Tribute gifts");
        checked = TributeGifts.enabled(context, owner);
    }

    public static ChatPreference row(Object unit) {
        Context context = AppContext.get();
        String owner = TributeGifts.account(context);
        if (owner == null) return null;
        observe();
        return new ChatPreference(context, owner, unit);
    }

    @Override public Object invoke(Boolean value) {
        Context context = AppContext.get();
        if (owner.equals(TributeGifts.account(context))) {
            TributeGifts.setEnabled(context, owner, Boolean.TRUE.equals(value));
        }
        return unit;
    }

    // Reading a snapshot inside the native composition subscribes that scope to preference
    // changes, including a failed login or logout. No references to the sheet or activity.
    private static Object revision;
    private static Method read, write;
    private static int version;

    private static void observe() {
        try {
            if (revision == null) {
                Class<?> type = Class.forName("androidx.compose.runtime.ParcelableSnapshotMutableIntState");
                Constructor<?> constructor = type.getDeclaredConstructor(int.class);
                constructor.setAccessible(true);
                read = type.getMethod("getIntValue");
                write = type.getMethod("setIntValue", int.class);
                revision = constructor.newInstance(0);
            }
            read.invoke(revision);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            // Reopening the sheet still reads the stored setting on a different Compose runtime.
            revision = null;
        }
    }

    static void changed() {
        if (revision == null) return;
        try {
            write.invoke(revision, ++version);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            revision = null;
        }
    }
}
