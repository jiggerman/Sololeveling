package local.shadowrelease;

import com.monarchslegacy.core.dungeon.DungeonBlueprint;
import com.monarchslegacy.core.dungeon.trial.TrialMachine;
import com.monarchslegacy.core.dungeon.trial.TrialRules;
import java.util.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class TrialProgress {
    private static final Map<LivingEntity, TrialProgress> CASTERS = new WeakHashMap<>();
    private final List<UUID> summoned = new ArrayList<>();
    private BoundingBox bounds;
    private int available;
    private long tick = -1;
    private int spent;

    public void registerMage(LivingEntity mob, BoundingBox bounds) {
        this.bounds = bounds;
        CASTERS.put(mob, this);
    }

    public static TrialProgress of(LivingEntity caster) { return CASTERS.get(caster); }

    public void collect(List<UUID> members, Map<UUID, TrialMachine.Kind> kinds, int cap) {
        for (UUID id : summoned) {
            if (!members.contains(id)) members.add(id);
            kinds.put(id, TrialMachine.Kind.ESCORT);
        }
        summoned.clear();
        available = cap - members.size();
    }

    public boolean roomFor(ServerLevel level, BlockPos at) {
        if (tick != level.getGameTime()) {
            tick = level.getGameTime();
            spent = 0;
        }
        return available > 0 && spent < 4 && (bounds == null || bounds.isInside(at));
    }

    public void count(UUID extra) {
        available--;
        spent++;
        if (extra != null) summoned.add(extra);
    }

    public final EncounterClock clock = new EncounterClock(EncounterRules.Zone.TRIAL, 0, 100, 0);
    public UUID leader;
    private int leaders, escorts;

    // Preserve the original ceiling for credited kills, including during the final quiet period.
    public void updateBudget(TrialRules rules, int seconds) {
        int due = rules.wavesDue(seconds, leaders);
        for (int i = 0; i < due; i++) {
            escorts += rules.escortsFor(rules.waves().first() + leaders * rules.waves().interval());
            leaders++;
        }
    }

    public boolean credit(TrialMachine machine, TrialMachine.Kind kind) {
        return kind == TrialMachine.Kind.LEADER ? machine.leaders() < leaders : machine.escorts() < escorts;
    }

    public static BlockPos choose(DungeonBlueprint.Room room, ServerLevel level,
                                   ServerPlayer player, boolean ambush, boolean mage) {
        var spots = room.spawns();
        if (spots.isEmpty()) return null;
        int start = level.getRandom().nextInt(spots.size());
        var forward = player.getLookAngle().multiply(1, 0, 1).normalize();
        BlockPos best = null;
        double score = -Double.MAX_VALUE;
        for (int i = 0; i < Math.min(32, spots.size()); i++) {
            BlockPos pos = spots.get((start + i) % spots.size());
            Vec3 offset = Vec3.atBottomCenterOf(pos).subtract(player.position());
            if (ambush && offset.normalize().dot(forward) > .25) continue;
            double weight = (mage ? 1 : -1) * offset.length() + level.getRandom().nextDouble()*5;
            if (weight <= score || !room.bounds().isInside(pos) || !SpawnSupport.safe(level, player, pos, ambush ? 7 : 5)) continue;
            best = pos;
            score = weight;
        }
        return best;
    }
}
