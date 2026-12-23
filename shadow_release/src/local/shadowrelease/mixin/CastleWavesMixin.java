package local.shadowrelease.mixin;

import com.monarchslegacy.core.dungeon.castle.*;
import java.util.*;
import local.shadowrelease.*;
import local.shadowrelease.EncounterRules.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CastleTower.class, remap = false)
public abstract class CastleWavesMixin {
    @Shadow private static LivingEntity spawnDemon(ServerLevel level, ServerPlayer player, CastleRules.Demon demon,
            BlockPos at, int slot, int floor, boolean champion) { throw new AssertionError(); }
    @Shadow static Optional<BlockPos> spot(ServerLevel level, int x, int z, int radius, int minX, int minZ,
            boolean sky) { throw new AssertionError(); }

    @Unique private static final Map<ServerPlayer, EncounterClock> shadowrelease$clocks = new WeakHashMap<>();

    @Inject(method = "close", at = @At("HEAD"))
    private static void shadowrelease$end(ServerPlayer player, CastleTowerData.Climber climber,
            CastleTowerData.Visit visit, CallbackInfo ci) {
        shadowrelease$clocks.remove(player);
    }

    // Only replace the spawning branch. The second hasWaves call runs cleanup and champion logic.
    @Redirect(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lcom/monarchslegacy/core/dungeon/castle/CastleRules;hasWaves(I)Z"))
    private static boolean shadowrelease$castleWaves(int floor, ServerLevel level, ServerPlayer player,
            CastleTowerData data, CastleTowerData.Climber climber, CastleTowerData.Visit visit, boolean second) {
        if (!SpawnSupport.ENABLED || CastleParty.size(player.server, player.getUUID()) > 1) {
            shadowrelease$clocks.remove(player);
            return CastleRules.hasWaves(floor);
        }
        var wave = DungeonWaves.castle(floor);
        if (!CastleRules.hasWaves(floor) || wave.count() == 0
                || CastleRules.stairsOpen(floor, visit.souls(), visit.championDown(), climber.esil(), 1)) {
            shadowrelease$clocks.remove(player);
            return false;
        }
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
            shadowrelease$clocks.remove(player);
            return false;
        }
        long now = level.getGameTime();
        var clock = shadowrelease$clocks.compute(player, (p, old) -> old != null && old.slot == floor
                ? old : new EncounterClock(Zone.CASTLE, floor, now + wave.intervalTicks(), 0));
        if (!clock.ready(now)) return false;
        int slot = climber.slot();
        int alive = 0, elites = 0;
        for (LivingEntity mob : CastleTower.demons(level, slot, floor)) {
            if (mob.getTags().contains(CastleTower.CHAMPION_TAG)) continue;
            alive++;
            if (EliteMobs.elite(mob)) elites++;
        }
        int minX = CastleRules.floorMinX(slot), minZ = CastleRules.floorMinZ(floor);
        int total = CastleRules.totalWeight(floor);
        if (total <= 0) return false;
        var random = level.getRandom();
        boolean warning = clock.advance(now, floor, wave, alive, EncounterRules.castleEliteCap(floor) - elites,
                false, random::nextInt, (mage, elite, ambush, index, space) -> {
            var demon = CastleRules.pick(floor, random.nextInt(total)).orElse(null);
            if (demon == null || demon.mounted() && space < 2) return 0;
            for (int attempt = 0; attempt < 8; attempt++) {
                double angle = SpawnSupport.angle(player, index, ambush);
                double distance = ambush ? 9 + random.nextDouble()*7 : 14 + random.nextDouble()*16;
                var pos = BlockPos.containing(player.getX() + Math.cos(angle)*distance, 65,
                        player.getZ() + Math.sin(angle)*distance);
                if (!level.hasChunksAt(pos.offset(-4,0,-4), pos.offset(4,0,4))) continue;
                var at = spot(level, pos.getX(), pos.getZ(), 3, minX, minZ, true).orElse(null);
                if (at == null || at.distSqr(visit.arrival()) < 36
                        || visit.stairs().filter(stairs -> stairs.distSqr(at) < 25).isPresent()
                        || !SpawnSupport.safe(level, player, at, 8)) continue;
                var mob = spawnDemon(level, player, demon, at, slot, floor, false);
                if (mob == null) return 0;
                if (elite) {
                    EliteMobs.Kind kind = switch (random.nextInt(floor >= 40 && !clock.commanderUsed() ? 4 : 3)) {
                        case 0 -> EliteMobs.Kind.BERSERKER;
                        case 1 -> EliteMobs.Kind.GUARD;
                        case 2 -> EliteMobs.Kind.HUNTER;
                        default -> EliteMobs.Kind.COMMANDER;
                    };
                    if (kind == EliteMobs.Kind.COMMANDER) clock.markCommander();
                    EliteMobs.promote(mob, kind);
                }
                return demon.mounted() ? 2 : 1;
            }
            return 0;
        });
        if (warning) SpawnSupport.warn(player, false);
        return false;
    }
}
