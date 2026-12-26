package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceShowroom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value=ResidenceShowroom.class,remap=false)
abstract class CinemaShowroomSizeMixin {
    @ModifyConstant(method="<clinit>",constant=@Constant(intValue=56))
    private static int shadow$showroomWidth(int stock) {
        return 72;
    }

    @ModifyConstant(method="<clinit>",constant=@Constant(intValue=48))
    private static int shadow$showroomDepth(int stock) {
        return 80;
    }
}
