package tv.retwitch.mod;

/** JVM policy check; no Android UI or requests are run. */
public final class PredictionAllInSelfCheck {
    private static PredictionAllIn.Offer offer(String id, int index, int balance, int contribution, boolean allowed) {
        return new PredictionAllIn.Offer(id, index, "Outcome", balance, contribution, allowed, null, null);
    }

    public static void main(String[] args) {
        assert PredictionAllIn.amount(100, 0) == 100;
        assert PredictionAllIn.amount(250000, 0) == 250000;
        assert PredictionAllIn.amount(300000, 0) == 250000;
        assert PredictionAllIn.amount(100, 249990) == 10;
        assert PredictionAllIn.amount(-1, 0) == 0;
        assert PredictionAllIn.amount(100, 250000) == 0;
        assert PredictionAllIn.amount(100, Integer.MAX_VALUE) == 0;
        PredictionAllIn.Offer wanted = offer("A", 0, 100, 0, true);
        assert wanted.matches(offer("A", 0, 100, 0, true)); // a timer's new state object is fine
        assert !wanted.matches(offer("B", 0, 100, 0, true));
        assert !wanted.matches(offer("A", 1, 100, 0, true));
        assert !wanted.matches(offer("A", 0, 99, 0, true));
        assert !wanted.matches(offer("A", 0, 100, 0, false));
        assert !wanted.matches(offer(null, 0, 100, 0, true));
        assert !wanted.matches(null);
        // Opening or cancelling an offer never claims it. An old confirmation cannot accept a new amount.
        assert !wanted.consumed;
        assert !wanted.claim(offer("A", 0, 99, 0, true));
        assert !wanted.consumed;
        assert wanted.claim(offer("A", 0, 100, 0, true));
        assert !wanted.claim(offer("A", 0, 100, 0, true));
        System.out.println("PredictionAllInSelfCheck OK");
    }
}
