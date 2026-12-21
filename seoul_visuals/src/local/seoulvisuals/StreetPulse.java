package local.seoulvisuals;

import com.monarchslegacy.core.gate.GateService;
import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.entity.street.Driver;
import com.monarchslegacy.worldgen.city.DistrictKind;
import com.monarchslegacy.worldgen.city.SeoulCity;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import java.util.Comparator;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

record StreetPulse(int district, int bus1, int bus2, int bus3) implements CustomPacketPayload {
    private static final Type<StreetPulse> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SeoulVisuals.ID, "street"));
    private static final StreamCodec<RegistryFriendlyByteBuf, StreetPulse> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, StreetPulse::district, ByteBufCodecs.VAR_INT, StreetPulse::bus1,
        ByteBufCodecs.VAR_INT, StreetPulse::bus2, ByteBufCodecs.VAR_INT, StreetPulse::bus3, StreetPulse::new);
    private static final StreetPulse QUIET = new StreetPulse(0, -1, -1, -1);
    static Consumer<StreetPulse> client = ignored -> {};

    @Override
    public Type<StreetPulse> type() {
        return TYPE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> client.accept(packet));
    }

    static void send(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
            || level.getGameTime() % 20 != 0 || level.players().isEmpty()) return;
        var city = SeoulCity.locate(level.getServer()).orElse(null);
        CityLayout layout = city == null ? null : city.net().orElse(null);
        if (layout == null) return;
        for (var player : level.players()) PacketDistributor.sendToPlayer(player, at(level, player, city, layout));
    }

    private static StreetPulse at(ServerLevel level, ServerPlayer player, SeoulCity.Located city, CityLayout layout) {
        var pos = player.blockPosition();
        if (!city.contains(pos)) return QUIET;
        var surface = layout.sample(pos.getX(), pos.getZ());
        int height = pos.getY() - surface.y();
        if (height < -2 || height > 32 || surface.kind() == SurfaceKind.NONE
            || surface.kind() == SurfaceKind.EDGE || surface.kind() == SurfaceKind.WATER) return QUIET;
        if (GateService.openGates(level).stream().anyMatch(gate -> gate.dimension() == level.dimension()
            && gate.pos().distSqr(pos) <= 144)) return QUIET;
        boolean quiet = surface.kind() == SurfaceKind.PARK
            || city.kindAt(pos).orElse(null) == DistrictKind.RESIDENTIAL;
        var dwelling = level.getEntitiesOfClass(VehicleEntity.class, player.getBoundingBox().inflate(26, 6, 26),
            vehicle -> vehicle.kind() == Driver.Kind.BUS && vehicle.driver() != null && vehicle.driver().dwelling());
        dwelling.sort(Comparator.comparingDouble(player::distanceToSqr));
        return new StreetPulse(quiet ? 1 : 2, id(dwelling, 0), id(dwelling, 1), id(dwelling, 2));
    }

    private static int id(java.util.List<VehicleEntity> vehicles, int index) {
        return vehicles.size() > index ? vehicles.get(index).getId() : -1;
    }
}
