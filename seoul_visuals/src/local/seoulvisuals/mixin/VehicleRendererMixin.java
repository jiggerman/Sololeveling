package local.seoulvisuals.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.monarchslegacy.client.entity.VehicleRenderer;
import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.entity.street.Driver;
import local.seoulvisuals.SeoulVisuals;
import local.seoulvisuals.StreetClient;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VehicleRenderer.class, remap = false)
abstract class VehicleRendererMixin {
    @Unique
    private static final ResourceLocation seoulvisuals$brake = ResourceLocation.fromNamespaceAndPath(
        SeoulVisuals.ID, "textures/entity/brake.png");

    @Inject(method = "render(Lcom/monarchslegacy/entity/VehicleEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void seoulvisuals$brakeLights(VehicleEntity vehicle, float yaw, float partialTick, PoseStack stack,
                                          MultiBufferSource buffers, int packedLight, CallbackInfo callback) {
        if (!StreetClient.brakeLights(vehicle)) return;
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(seoulvisuals$brake));
        var pose = stack.last();
        if (vehicle.kind() == Driver.Kind.BUS) {
            seoulvisuals$lamp(vertices, pose, -1.07F, -0.83F, 0.84F, 1.06F, -4.242F);
            seoulvisuals$lamp(vertices, pose, 0.83F, 1.07F, 0.84F, 1.06F, -4.242F);
        } else {
            seoulvisuals$lamp(vertices, pose, -0.87F, -0.58F, 0.63F, 0.74F, -2.142F);
            seoulvisuals$lamp(vertices, pose, 0.58F, 0.87F, 0.63F, 0.74F, -2.142F);
        }
    }

    @Unique
    private static void seoulvisuals$lamp(VertexConsumer out, PoseStack.Pose pose, float left, float right,
                                         float low, float high, float depth) {
        seoulvisuals$vertex(out, pose, right, low, depth, 1F, 1F);
        seoulvisuals$vertex(out, pose, left, low, depth, 0F, 1F);
        seoulvisuals$vertex(out, pose, left, high, depth, 0F, 0F);
        seoulvisuals$vertex(out, pose, right, high, depth, 1F, 0F);
    }

    @Unique
    private static void seoulvisuals$vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z,
                                           float u, float v) {
        out.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0F, 0F, -1F);
    }
}
