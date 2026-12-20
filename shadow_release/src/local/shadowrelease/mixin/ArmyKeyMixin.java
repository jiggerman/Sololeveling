package local.shadowrelease.mixin;

import local.shadowrelease.ShadowRelease;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "com.monarchslegacy.client.SGClient", remap = false)
public abstract class ArmyKeyMixin {
    @Redirect(method = "onClientTick(Lnet/neoforged/neoforge/client/event/ClientTickEvent$Post;)V",
        slice = @Slice(from = @At(value = "FIELD", target = "Lcom/monarchslegacy/network/payload/ArmyTogglePayload;INSTANCE:Lcom/monarchslegacy/network/payload/ArmyTogglePayload;"),
            to = @At(value = "FIELD", target = "Lcom/monarchslegacy/client/SGKeyMappings;ORDER_ATTACK:Lnet/minecraft/client/KeyMapping;")),
        at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/network/PacketDistributor;sendToServer(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private static void shadowrelease$shortcut(CustomPacketPayload command, CustomPacketPayload[] extras) {
        if (!ShadowRelease.local()) {
            PacketDistributor.sendToServer(command, extras);
        } else if (Minecraft.getInstance().screen == null) {
            ShadowRelease.toggle(true, 0);
        }
    }
}

