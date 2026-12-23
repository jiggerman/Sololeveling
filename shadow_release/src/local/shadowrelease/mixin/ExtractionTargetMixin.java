package local.shadowrelease.mixin;

import com.monarchslegacy.core.extraction.ExtractionService;
import java.util.List;
import java.util.function.Predicate;
import local.shadowrelease.ShadowExtraction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ExtractionService.class, remap = false)
public abstract class ExtractionTargetMixin {
    @Redirect(method = "findTarget(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/world/entity/LivingEntity;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static <T extends Entity> List<T> shadowrelease$limitSearch(Level level, Class<T> type, AABB bounds,
            Predicate<? super T> eligible, ServerPlayer player) {
        LivingEntity selected = ShadowExtraction.selected(player);
        return level.getEntitiesOfClass(type, bounds,
            selected == null ? eligible : body -> body == selected && eligible.test(body));
    }

    @Inject(method = "findRefusedTarget(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/world/entity/LivingEntity;",
        at = @At("HEAD"), cancellable = true)
    private static void shadowrelease$exactRefusal(ServerPlayer player, CallbackInfoReturnable<LivingEntity> result) {
        if (ShadowExtraction.selected(player) != null) result.setReturnValue(null);
    }
}
