package local.shadowfixture.mixin;

import com.monarchslegacy.core.economy.WonService;
import local.shadowfixture.ButlerFaults;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WonService.class, remap = false)
abstract class ButlerCreditFixtureMixin {
    @Inject(method = "credit", at = @At("RETURN"))
    private static void shadowfixture$creditFailure(ServerPlayer player, long amount, CallbackInfoReturnable<Long> cir) {
        if (Boolean.getBoolean("shadowrelease.fixture.butler") && ButlerFaults.consumePayoutFailure(player)) {
            throw new IllegalStateException("Synthetic payout transport failure after account credit");
        }
    }
}
