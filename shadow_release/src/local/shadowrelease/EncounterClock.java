package local.shadowrelease;

import java.util.function.IntUnaryOperator;
import local.shadowrelease.DungeonWaves.Wave;
import local.shadowrelease.EncounterRules.Zone;

/** One encounter. Times are active game ticks. Never accumulate missed waves. */
public final class EncounterClock {
    public final Zone zone;
    public final int slot;
    private int successful, ambushes, remaining, mages, elites;
    private long next, surprise = -1, lastAmbush = -10000, lastBatch = -1;
    private boolean first, attack, commanderUsed;
    private double anchorX, anchorZ;
    private long stationarySince = -1;
    private int sequence;

    public EncounterClock(Zone zone, int slot, long firstTick, int completed) {
        this.zone = zone;
        this.slot = slot;
        next = firstTick;
        successful = completed;
    }

    public boolean ready(long tick) {
        return tick > lastBatch && (remaining > 0 || tick >= next || surprise >= 0 && tick >= surprise);
    }

    public boolean stationary(long tick, double x, double z) {
        double dx = x - anchorX, dz = z - anchorZ;
        if (stationarySince < 0 || dx * dx + dz * dz > 16) {
            anchorX = x;
            anchorZ = z;
            stationarySince = tick;
        }
        return tick - stationarySince >= 600;
    }

    public int completed() { return successful; }
    public boolean commanderUsed() { return commanderUsed; }
    public void markCommander() { commanderUsed = true; }

    public interface Spawner {
        /** Return number of actual entities created, including mounts. */
        int spawn(boolean mage, boolean elite, boolean ambush, int index, int space);
    }

    /** Returns true only when a new ambush warning must be sent. */
    public boolean advance(long tick, int stage, Wave wave, int alive, int eliteSlots,
                           boolean still, IntUnaryOperator random, Spawner spawn) {
        if (!ready(tick) || wave.count() == 0 || alive < 0) return false;
        lastBatch = tick;
        int free = Math.max(0, wave.maxAlive() - alive);
        if (remaining == 0) {
            first = true;
            sequence = 0;
            attack = surprise >= 0 && tick >= surprise;
            if (attack) {
                surprise = -1;
                var rule = EncounterRules.ambush(zone, stage, still);
                if (rule.limit() == 0 || free < rule.minimum()) return false;
                remaining = Math.min(free, rule.minimum() + random.applyAsInt(rule.maximum() - rule.minimum() + 1));
                mages = zone == Zone.TRIAL && stage >= 120 && random.applyAsInt(2) == 0 ? 1 : 0;
                elites = zone == Zone.CASTLE && stage >= 40 && random.applyAsInt(4) == 0 ? 1 : 0;
            } else {
                next = tick + wave.intervalTicks();
                remaining = wave.allowed(alive);
                mages = Math.min(remaining, wave.mages());
                elites = EncounterRules.eliteCount(zone, stage, successful + 1, wave.elitePercent(), random.applyAsInt(100));
            }
        }
        boolean warn = false;
        int budget = Math.min(4, free);
        for (int tries = 0; tries < 4 && budget > 0 && remaining > 0; tries++) {
            boolean mage = mages > 0 && (!attack || remaining == 1);
            boolean elite = elites > 0 && eliteSlots > 0 && (!mage || sequence == 0 && elites > 1);
            int made = spawn.spawn(mage, elite, attack, sequence, Math.min(budget, remaining));
            if (made <= 0) continue;
            if (mage) mages--;
            if (elite) {
                elites--;
                eliteSlots--;
            }
            remaining -= made;
            budget -= made;
            free -= made;
            sequence++;
            if (!first) continue;
            first = false;
            if (attack) {
                ambushes++;
                lastAmbush = tick;
            } else {
                successful++;
                var rule = EncounterRules.ambush(zone, stage, still);
                int since = (int)Math.min(Integer.MAX_VALUE, (tick - lastAmbush) / 20);
                int delay = zone == Zone.CASTLE ? 30 : 40;
                boolean inTime = switch (zone) {
                    case TRIAL -> stage + delay / 20 < 400;
                    case PENALTY -> stage + delay / 20 < 600;
                    case CASTLE -> true;
                };
                if (inTime && free - remaining >= rule.minimum() && rule.due(successful, ambushes, since,
                        random.applyAsInt(100), zone == Zone.CASTLE)) {
                    surprise = tick + delay;
                    warn = true;
                }
            }
        }
        // No room, no safe spots, or batch complete. Only carry over work split by the tick budget.
        if (free == 0 || budget > 0) remaining = 0;
        return warn;
    }
}
