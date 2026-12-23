package local.shadowrelease;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SpawnSupport {
    public static final boolean ENABLED = !Boolean.getBoolean("shadowrelease.disableEncounters");

    public static void warn(ServerPlayer player, boolean sand) {
        player.displayClientMessage(Component.translatable(sand ? "shadowrelease.sand" : "shadowrelease.ambush"), true);
        player.playNotifySound(SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, .8f, .7f);
    }

    public static boolean safe(ServerLevel level, ServerPlayer player, BlockPos at, int minDistance) {
        if (!level.hasChunksAt(at.offset(-2,-1,-2), at.offset(2,3,2))
                || !level.getWorldBorder().isWithinBounds(at)
                || player.distanceToSqr(Vec3.atBottomCenterOf(at)) < minDistance * minDistance
                || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) return false;
        AABB box = new AABB(at).expandTowards(0, 1, 0).deflate(.05, 0, .05);
        return level.noCollision(box) && !level.containsAnyLiquid(box)
                && level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive).isEmpty();
    }

    public static double angle(ServerPlayer player, int index, boolean ambush) {
        double yaw = Math.toRadians(player.getYRot()) + Math.PI / 2;
        return ambush ? yaw + Math.PI + (index % 2 == 0 ? 1 : -1) * player.getRandom().nextDouble() * 1.5
                : player.getRandom().nextDouble() * Math.PI * 2;
    }
}
