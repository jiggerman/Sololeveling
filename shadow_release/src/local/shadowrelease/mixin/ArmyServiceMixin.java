package local.shadowrelease.mixin;

import com.monarchslegacy.core.shadow.*;
import local.shadowrelease.ArmyActions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

@Mixin(value = ShadowArmyService.class, remap = false)
public abstract class ArmyServiceMixin {
    @Shadow private static void report(ServerPlayer player, Component message) { throw new AssertionError(); }

    @Redirect(method = "summon(Lnet/minecraft/server/level/ServerPlayer;ILjava/util/function/Predicate;)I",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/core/shadow/ArmySquads;resting(Lcom/monarchslegacy/core/shadow/ArmyLedger;Ljava/util/UUID;Ljava/util/List;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<ShadowSoldier> shadowrelease$order(ArmyLedger ledger, UUID owner, List<ShadowSoldier> soldiers,
            Predicate<ShadowSoldier> eligible, ServerPlayer player, int requested, Predicate<ShadowSoldier> filter) {
        return ArmyActions.candidates(player, ArmySquads.resting(ledger, owner, soldiers, eligible));
    }

    @Redirect(method = "assignSquad(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;I)Z",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/core/shadow/ShadowArmyService;report(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/Component;)V"))
    private static void shadowrelease$assignment(ServerPlayer recipient, Component message,
            ServerPlayer player, UUID soldier, int squad) {
        if (!ArmyActions.quietAssignment(player, soldier)) report(recipient, message);
    }
}

