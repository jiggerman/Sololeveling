package local.seoulvisuals.mixin;

import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.entity.ai.ErrandGoal;
import local.seoulvisuals.StreetPulse;
import net.minecraft.server.level.ServerLevel;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ErrandGoal.class, remap = false)
abstract class ErrandGoalMixin {
    @Shadow
    @Final
    private HunterEntity mob;

    @Inject(method = "waitCross", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
        target = "Lcom/monarchslegacy/entity/ai/ErrandGoal$State;WALK:Lcom/monarchslegacy/entity/ai/ErrandGoal$State;"))
    private void seoulvisuals$crossingBegins(ServerLevel level, CallbackInfo callback) {
        StreetPulse.onCrossing(level, mob);
    }
}
