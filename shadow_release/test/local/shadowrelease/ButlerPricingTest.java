package local.shadowrelease;

import com.monarchslegacy.core.economy.Won;
import local.shadowrelease.housing.ButlerPricing;

final class ButlerPricingTest {
    private ButlerPricingTest() {}

    static void run() {
        Check.require(ButlerPricing.REPAIR_RATE * 15 == 3000);
        Check.require(Won.valid(3000) && !Won.valid(ButlerPricing.REPAIR_RATE));
        Check.require(ButlerPricing.afterCommission(12500) == 11250);
        Check.require(ButlerPricing.payout(12500) == 11000);
        Check.require(ButlerPricing.payout(1000) == 0);
        Check.require(ButlerPricing.payout(1111) == 0 && ButlerPricing.payout(1112) == 1000);
        Check.require(ButlerPricing.payout(1000 + 1000) == 1000);
        Check.require(ButlerPricing.payout(2000 + 3000) == 4000);
        Check.require(ButlerPricing.payout(Long.MAX_VALUE) > 0);
        System.out.println("PASS: butler repair rate and denominations, basket commission and round-down");
    }
}
