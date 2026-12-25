package local.shadowrelease.housing;

public final class ButlerPricing {
    public static final long REPAIR_RATE = 200;

    private ButlerPricing() {}

    public static long afterCommission(long gross) {
        return gross / 100 * 90 + gross % 100 * 90 / 100;
    }

    public static long payout(long gross) {
        return afterCommission(gross) / 1000 * 1000;
    }
}
