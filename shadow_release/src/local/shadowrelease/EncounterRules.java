package local.shadowrelease;

public final class EncounterRules {

    private EncounterRules() {}

    public enum Zone { TRIAL, PENALTY, CASTLE }

    public record Ambush(int percent, int minimum, int maximum, int cooldownSeconds, int limit) {
        public boolean due(int wave, int used, int sinceSeconds, int roll, boolean castle) {
            return wave > 0 && (!castle || wave % 3 == 0) && used >= 0 && used < limit
                && sinceSeconds >= cooldownSeconds && roll >= 0 && roll < percent;
        }
    }

    private static final Ambush OFF = new Ambush(0, 0, 0, 0, 0);

    public static Ambush ambush(Zone zone, int stage, boolean stationary) {
        if (zone == Zone.TRIAL && stage >= 60 && stage <= 399) {
            return new Ambush(20, 2, 4, 60, 4);
        }
        if (zone == Zone.PENALTY && stage >= 45 && stage <= 599) {
            return new Ambush(stationary ? 45 : 25, 1, 3, 45, 7);
        }
        if (zone == Zone.CASTLE) {
            if (stage >= 10 && stage <= 29) {
                return new Ambush(10, 2, 3, 45, 2);
            }
            if (stage >= 30 && stage <= 49) {
                return new Ambush(15, 3, 4, 40, 2);
            }
            if (stage >= 51 && stage <= 74) {
                return new Ambush(20, 3, 5, 35, 2);
            }
            if (stage >= 76 && stage <= 99 && stage != 90) {
                return new Ambush(25, 4, 6, 30, 2);
            }
        }
        return OFF;
    }

    public static int castleEliteCap(int floor) {
        if (floor < 2 || floor > 99 || floor == 50 || floor == 75 || floor == 90) {
            return 0;
        }
        return 1 + floor / 20;
    }

    public static int eliteCount(Zone zone, int stage, int wave, int percent, int roll) {
        if (wave <= 0) {
            return 0;
        }
        if (zone == Zone.TRIAL && wave % 4 == 0 && stage >= 5 && stage <= 399) {
            return stage < 120 ? 1 : (stage < 300 ? 3 : 4);
        }
        if (zone == Zone.PENALTY && wave % 5 == 0 && stage >= 8 && stage <= 599) {
            return stage < 480 ? 1 : 2;
        }
        if (zone == Zone.CASTLE && castleEliteCap(stage) > 0 && roll >= 0 && roll < percent) {
            return 1;
        }
        return 0;
    }
}
