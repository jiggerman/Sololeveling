package local.shadowrelease.mixin;

import com.monarchslegacy.core.shadow.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.monarchslegacy.core.gate.GateService", remap = false)
public abstract class GateHintMixin {
    @Inject(method = "enter(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/core/gate/GateService;transfer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V"))
    private static void shadowrelease$gateHint(ServerPlayer player, BlockPos gate, CallbackInfo ci) {
        if (!player.server.isSingleplayerOwner(player.getGameProfile())) return;
        var orders = ArmyOrdersAccess.shadowrelease$orders();
        var army = ShadowArmyService.army(player);
        for (ShadowSoldier soldier : army.soldiers()) {
            if (ShadowArmyService.isDeployed(player, soldier.id()) &&
                orders.of(player.getUUID(), soldier.squad()).guard().isPresent()) {
                player.displayClientMessage(Component.literal("Часть теней держит позицию. Перед следующими вратами отдай приказ «За мной»."), true);
                return;
            }
        }
    }
}

