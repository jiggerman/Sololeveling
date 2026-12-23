package local.shadowrelease;

import java.util.UUID;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record AriseTargetPayload(ResourceLocation dimension, int playerId, int entityId, UUID uuid)
        implements CustomPacketPayload {
    public static final Type<AriseTargetPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("shadowrelease", "arise_target"));
    private static final StreamCodec<RegistryFriendlyByteBuf, AriseTargetPayload> CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, AriseTargetPayload::dimension, ByteBufCodecs.VAR_INT, AriseTargetPayload::playerId,
        ByteBufCodecs.VAR_INT, AriseTargetPayload::entityId, UUIDUtil.STREAM_CODEC, AriseTargetPayload::uuid,
        AriseTargetPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getServer() instanceof IntegratedServer server
                && server.isSingleplayerOwner(player.getGameProfile()) && player.getId() == request.playerId()
                && player.level().dimension().location().equals(request.dimension())) {
                ShadowExtraction.attempt(player, request.entityId(), request.uuid());
            }
        });
    }

    @Override public Type<AriseTargetPayload> type() { return TYPE; }
}
