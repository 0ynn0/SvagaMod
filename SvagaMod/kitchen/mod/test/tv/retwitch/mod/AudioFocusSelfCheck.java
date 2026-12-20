package tv.retwitch.mod;

public final class AudioFocusSelfCheck {
    public static void main(String[] args) {
        for (int code = -5; code <= 5; code++) {
            assert !AudioFocusPolicy.ignoreLoss(code, false);
            assert AudioFocusPolicy.ignoreLoss(code, true) == (code == -1 || code == -2);
        }
        assert !AudioFocusPolicy.ignoreLoss(Integer.MIN_VALUE, true);
        assert !AudioFocusPolicy.ignoreLoss(Integer.MAX_VALUE, true);
        System.out.println("Audio focus: only loss/transient pause suppressed, gain/duck unchanged");
    }
}
