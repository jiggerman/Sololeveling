package local.shadowrelease.housing;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import local.shadowrelease.client.housing.ButlerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ButlerProtocol {
    public static final int MAX_ROWS = 512;

    public enum Action { CLOSE, HOME, REPAIR, SALE, TIDY, MEAL, CONFIRM }
    public enum Page { HOME, REPAIR, SALE, UNAVAILABLE }
    public enum Result { NONE, CHANGED, FUNDS, DENOMINATION, ZERO, ROOM, ERROR, SOLD, REPAIRED, SORTED, MEAL, MEAL_DONE }
    public record Selection(int row, int quantity) {}
    public record Row(ItemStack item, BlockPos position, int slot, long unitPrice) {}

    public record Request(UUID session, int revision, Action action, List<Selection> selection,
                          boolean card, long expectedAmount) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(id("butler_request"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (buf, request) -> {
                buf.writeUUID(request.session);
                buf.writeVarInt(request.revision);
                buf.writeEnum(request.action);
                buf.writeCollection(request.selection,
                    (out, entry) -> out.writeVarInt(entry.row).writeVarInt(entry.quantity));
                buf.writeBoolean(request.card);
                buf.writeVarLong(request.expectedAmount);
            },
            buf -> new Request(buf.readUUID(), buf.readVarInt(), buf.readEnum(Action.class),
                buf.readCollection(n -> new ArrayList<>(bounded(n)),
                    in -> new Selection(in.readVarInt(), in.readVarInt())),
                buf.readBoolean(), buf.readVarLong()));

        @Override public Type<Request> type() { return TYPE; }
    }

    public record View(UUID session, int revision, boolean opening, Page page, String home,
                       long cash, long balance, boolean card, boolean meal, int loaded, int total,
                       int containers, int excluded, boolean truncated, List<Row> rows,
                       Result result, long receipt) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(id("butler_view"));
        private static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(
            (buf, view) -> {
                buf.writeUUID(view.session);
                buf.writeVarInt(view.revision);
                buf.writeBoolean(view.opening);
                buf.writeEnum(view.page);
                buf.writeUtf(view.home, 256);
                buf.writeVarLong(view.cash);
                buf.writeVarLong(view.balance);
                buf.writeBoolean(view.card);
                buf.writeBoolean(view.meal);
                buf.writeVarInt(view.loaded);
                buf.writeVarInt(view.total);
                buf.writeVarInt(view.containers);
                buf.writeVarInt(view.excluded);
                buf.writeBoolean(view.truncated);
                buf.writeCollection(view.rows, (out, row) -> {
                    ItemStack.STREAM_CODEC.encode(buf, row.item);
                    out.writeBlockPos(row.position);
                    out.writeVarInt(row.slot);
                    out.writeVarLong(row.unitPrice);
                });
                buf.writeEnum(view.result);
                buf.writeVarLong(view.receipt);
            },
            buf -> new View(buf.readUUID(), buf.readVarInt(), buf.readBoolean(), buf.readEnum(Page.class),
                buf.readUtf(256), buf.readVarLong(), buf.readVarLong(), buf.readBoolean(), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                buf.readCollection(n -> new ArrayList<>(bounded(n)), in -> new Row(ItemStack.STREAM_CODEC.decode(buf),
                    buf.readBlockPos(), buf.readVarInt(), buf.readVarLong())),
                buf.readEnum(Result.class), buf.readVarLong()));

        @Override public Type<View> type() { return TYPE; }
    }

    private ButlerProtocol() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
            .playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
                if (context.player() instanceof ServerPlayer player) ButlerService.handle(player, request);
            })
            .playToClient(View.TYPE, View.CODEC, (view, context) -> ButlerScreen.receive(view));
    }

    private static int bounded(int size) {
        if (size < 0 || size > MAX_ROWS) throw new IllegalArgumentException("Invalid butler list size");
        return size;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("shadowrelease", path);
    }
}
