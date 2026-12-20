package tv.retwitch.mod;

/** JVM self-check; run like RnFollowingSelfCheck with assertions enabled. */
public final class VodStartSelfCheck {
    public static final class Model {
        public boolean retwitchOngoingBroadcast;
        public String status;
        public long getBroadcastId() { return 123; }
        public String getStatus() { return status; }
    }

    public static void main(String[] args) throws Exception {
        String current = "VideoFragment(broadcast=Broadcast(id=123), owner=Owner(channelModelFragment="
                + "ChannelModelFragment(__typename=User, stream=Stream(id=123, game=null))))";
        assert VodStart.sameBroadcast(123, current);
        assert !VodStart.sameBroadcast(124, current); // an old VOD while the owner is live
        assert !VodStart.sameBroadcast(0, current);
        assert !VodStart.sameBroadcast(123, "VideoFragment(broadcast=Broadcast(id=123), stream=null)");
        assert !VodStart.sameBroadcast(123, null);
        assert !VodStart.sameBroadcast(123, "Stream(id=1234, game=null)");
        Model model = new Model();
        VodStart.noteModel(model, current); // Mapping must work independently of the option's current state.
        assert model.retwitchOngoingBroadcast;
        java.lang.reflect.Method ongoing = VodStart.class.getDeclaredMethod("ongoing", Object.class);
        ongoing.setAccessible(true);
        assert (Boolean) ongoing.invoke(null, model); // current stream, null status
        VodStart.noteModel(model, "Stream(id=124, game=null)");
        assert !model.retwitchOngoingBroadcast;
        assert !(Boolean) ongoing.invoke(null, model); // old VOD of a live owner
        model.status = "ReCoRdInG";
        assert (Boolean) ongoing.invoke(null, model); // recording status fallback
        model.status = "recorded";
        assert !(Boolean) ongoing.invoke(null, model);
        assert VodStart.initialMillis(true, true, null, 0) == 1; // milliseconds, not one second
        assert VodStart.initialMillis(false, true, null, 0) == 0;
        assert VodStart.initialMillis(true, false, null, 0) == 0;
        assert VodStart.initialMillis(true, true, 0, 0) == 0; // even a saved zero is history
        assert VodStart.initialMillis(true, true, 30, 0) == 0;
        assert VodStart.initialMillis(true, true, -1, 0) == 0;
        assert VodStart.initialMillis(true, true, null, 120000) == 120000; // explicit link time
        assert VodStart.initialMillis(true, true, 45, 45000) == 45000; // local resume
        assert VodStart.initialMillis(true, true, null, -1) == -1; // unknown position
        for (String trigger : new String[]{"SEEKBAR", "SEEK_MODAL"}) {
            assert VodStart.manualMillis(true, true, 0, trigger) == 1;
            assert VodStart.manualMillis(false, true, 0, trigger) == 0;
            assert VodStart.manualMillis(true, false, 0, trigger) == 0;
            for (int position : new int[]{-1, 1, 1000, 45000, Integer.MAX_VALUE})
                assert VodStart.manualMillis(true, true, position, trigger) == position;
            for (Integer history : new Integer[]{null, 0, -1, 45}) {
                assert VodStart.manualMillis(true, true, 0, trigger) == 1; // an explicit seek ignores history
                assert VodStart.initialMillis(true, true, history, 0) == (history == null ? 1 : 0);
            }
        }
        for (String trigger : new String[]{null, "", "UNKNOWN", "UNSPECIFIED", "BACK_BUTTON", "FORWARD_BUTTON"})
            assert VodStart.manualMillis(true, true, 0, trigger) == 0;
        System.out.println("VodStartSelfCheck OK");
    }
}
