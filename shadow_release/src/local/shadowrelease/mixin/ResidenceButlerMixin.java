package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.entity.HunterEntity;
import local.shadowrelease.housing.ButlerService;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ResidenceButler.class, remap = false)
abstract class ResidenceButlerMixin {
    @Inject(method = "open", at = @At("HEAD"), cancellable = true)
    private static void shadowrelease$open(ServerPlayer player, HunterEntity npc, CallbackInfo ci) {
        if (ButlerService.open(player, npc)) ci.cancel();
    }

    @Inject(method = "tidy", at = @At("HEAD"), cancellable = true)
    private static void shadowrelease$tidy(ServerPlayer player, CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(ButlerService.legacyTidy(player));
    }
}
