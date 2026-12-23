package local.seoultraffic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.monarchslegacy.client.entity.VehicleRenderer;
import com.monarchslegacy.entity.VehicleEntity;
import local.seoultraffic.Fleet;
import local.seoultraffic.TrafficClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleRenderer.class, remap = false)
abstract class VehicleRendererMixin extends EntityRenderer<VehicleEntity> {
    protected VehicleRendererMixin(EntityRendererProvider.Context context) {
        super(context);
    }

    @Inject(method = "render(Lcom/monarchslegacy/entity/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void seoultraffic$render(VehicleEntity vehicle, float yaw, float partialTick, PoseStack stack,
                                        MultiBufferSource buffers, int light, CallbackInfo callback) {
        // This method's cancellation bypasses the old body and SOL-02's brake quads together.
        if (!TrafficClient.enabled()
            || !TrafficClient.inSeoul(vehicle)
            || !Fleet.render(vehicle, partialTick, stack, buffers, light)) return;
        shadowRadius = vehicle.kind().name().equals("BUS") ? 2.6F : 1.4F;
        super.render(vehicle, yaw, partialTick, stack, buffers, light);
        callback.cancel();
    }
}
