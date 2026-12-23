package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.core.dungeon.DungeonDirector;
import com.monarchslegacy.core.dungeon.DungeonTheme;
import com.monarchslegacy.core.penalty.*;
import java.util.*;
import local.shadowrelease.*;
import local.shadowrelease.EncounterRules.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PenaltyZoneService.class, remap = false)
public abstract class PenaltyWavesMixin {
    @Shadow private static List<LivingEntity> creatures(ServerLevel arena, int slot, int radius) { throw new AssertionError(); }
    @Shadow private static DungeonTheme.Monster pick(List<DungeonTheme.Monster> monsters, RandomSource random) { throw new AssertionError(); }
    @Shadow private static void sandBurst(ServerLevel arena, double x, double y, double z, int count) { throw new AssertionError(); }
    @Unique private static final Map<ServerPlayer, EncounterClock> shadowrelease$desert = new WeakHashMap<>();

    @Inject(method = "leave", at = @At("HEAD"))
    private static void shadowrelease$leave(MinecraftServer server, PenaltyZoneData data, ServerPlayer player,
            PenaltyZoneData.Visit visit, PenaltyZone zone, CallbackInfo ci) {
        shadowrelease$desert.remove(player);
    }

    // Called once per second, after original quest, boundary and game-mode checks.
    @Inject(method = "waves", at = @At("HEAD"), cancellable = true)
    private static void shadowrelease$penaltyWaves(ServerLevel arena, ServerPlayer player, PenaltyZoneData data,
            PenaltyZoneData.Visit visit, PenaltyZone zone, CallbackInfo ci) {
        if (!SpawnSupport.ENABLED || !visit.zone().location().toString().equals("monarchslegacy:desert")) return;
        ci.cancel();
        int seconds = visit.elapsed();
        long tick = seconds * 20L;
        var wave = DungeonWaves.penalty(seconds);
        var clock = shadowrelease$desert.compute(player, (p, old) ->
                old != null && old.slot == visit.slot() && seconds > 1 ? old
                : new EncounterClock(Zone.PENALTY, visit.slot(), seconds <= 8 ? 160 : tick + wave.intervalTicks(), visit.waves()));
        boolean still = clock.stationary(tick, player.getX(), player.getZ());
        if (wave.count() == 0 || !clock.ready(tick)) return;
        int alive = creatures(arena, visit.slot(), zone.radius()).size();
        int level = Math.max(1, (int)Math.round(zone.monsterLevel().evaluate(SGAttachments.progression(player).level())));
        int center = PenaltyZoneRules.centreX(visit.slot());
        var random = arena.getRandom();
        boolean warn = clock.advance(tick, seconds, wave, alive, 2, still, random::nextInt,
                (mage, elite, ambush, index, space) -> {
            var type = pick(zone.monsters(), random);
            if (type == null) return 0;
            for (int attempt = 0; attempt < 6; attempt++) {
                double angle = SpawnSupport.angle(player, index, ambush);
                double distance = ambush ? 9 + random.nextDouble()*7 : 14 + random.nextDouble()*10;
                int x = (int)Math.floor(player.getX() + Math.cos(angle)*distance);
                int z = (int)Math.floor(player.getZ() + Math.sin(angle)*distance);
                if (Math.hypot(x - center, z) > zone.radius() - 4 || !arena.isLoaded(new BlockPos(x, 0, z))) continue;
                BlockPos at = new BlockPos(x, arena.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (!SpawnSupport.safe(arena, player, at, ambush ? 9 : 14)) continue;
                LivingEntity entity = DungeonDirector.spawnMember(arena, type, at, (float)Math.toDegrees(angle) + 90, level);
                if (entity == null) return 0;
                entity.addTag(PenaltyZoneService.CREATURE_TAG);
                if (entity instanceof Mob mob) {
                    mob.setTarget(player);
                    mob.restrictTo(new BlockPos(center, at.getY(), 0), zone.radius());
                }
                if (elite) EliteMobs.promote(entity, EliteMobs.Kind.CENTIPEDE);
                sandBurst(arena, x + .5, at.getY() + .5, z + .5, 30);
                arena.playSound(null, at, SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 1.4f, .6f);
                return 1;
            }
            return 0;
        });
        if (clock.completed() != visit.waves()) data.put(player.getUUID(), visit.withWaves(clock.completed()));
        if (warn) SpawnSupport.warn(player, true);
    }
}
