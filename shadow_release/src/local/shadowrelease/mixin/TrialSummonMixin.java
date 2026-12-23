package local.shadowrelease.mixin;

import com.monarchslegacy.core.dungeon.trial.TrialDirector;
import com.monarchslegacy.core.spell.Cast;
import com.monarchslegacy.core.spell.SummonEffect;
import local.shadowrelease.TrialProgress;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SummonEffect.class, remap = false)
public abstract class TrialSummonMixin {
    // Blood mages can independently call two more knights. Share the same room and tick budgets.
    @Redirect(method = "release", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean shadowrelease$trialSummon(ServerLevel level, Entity entity, Cast cast) {
        var progress = TrialProgress.of(cast.caster());
        if (progress == null) return level.addFreshEntity(entity);
        if (!progress.roomFor(level, entity.blockPosition()) || !level.isLoaded(entity.blockPosition())
                || !level.noCollision(entity.getBoundingBox())
                || !level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox(), LivingEntity::isAlive).isEmpty()) return false;
        entity.addTag(TrialDirector.TRIAL_TAG);
        if (!level.addFreshEntity(entity)) return false;
        progress.count(entity.getUUID());
        return true;
    }
}
