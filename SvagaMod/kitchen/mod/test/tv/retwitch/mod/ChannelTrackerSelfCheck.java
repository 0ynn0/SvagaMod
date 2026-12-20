package tv.retwitch.mod;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Android self-check: invoke main() on the target process's main thread from local instrumentation.
 * No network: global and synthetic channel loads are marked as pending for the duration of the check.
 */
public final class ChannelTrackerSelfCheck {
    public static void main(String[] args) throws Exception {
        Field current = ChannelTracker.class.getDeclaredField("currentChannelId");
        current.setAccessible(true);
        Field loading = tv.retwitch.mod.emotes.EmoteCache.class.getDeclaredField("channelLoading");
        loading.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Boolean> pending = (Map<String, Boolean>) loading.get(null);
        Field global = tv.retwitch.mod.emotes.EmoteCache.class.getDeclaredField("globalLoading");
        global.setAccessible(true);
        AtomicBoolean globalLoading = (AtomicBoolean) global.get(null);
        String key = "2147483646";
        Object previous = current.get(null);
        Boolean wasLoading = pending.put(key, Boolean.TRUE);
        boolean wasGlobalLoading = globalLoading.getAndSet(true);
        try {
            current.set(null, "487510275");
            ChannelTracker.noteChannelTuid(key);
            if (!"487510275".equals(ChannelTracker.getCurrentChannelId())) {
                throw new AssertionError("A background connection key replaced the foreground channel");
            }
            current.set(null, null);
            ChannelTracker.noteChannelTuid(key);
            if (ChannelTracker.getCurrentChannelId() != null) {
                throw new AssertionError("A connection key claimed the foreground before a channel opened");
            }
        } finally {
            globalLoading.set(wasGlobalLoading);
            current.set(null, previous);
            if (wasLoading == null) pending.remove(key); else pending.put(key, wasLoading);
        }
        System.out.println("ChannelTrackerSelfCheck OK");
    }
}
