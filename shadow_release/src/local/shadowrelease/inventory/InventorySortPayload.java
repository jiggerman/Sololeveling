package local.shadowrelease.inventory;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.core.shop.SystemInventory;
import com.monarchslegacy.core.shop.SystemInventoryMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import local.shadowrelease.mixin.SystemInventoryMenuAccess;
import local.shadowrelease.mixin.SystemInventoryPageAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record InventorySortPayload(Target target, int menuId) implements CustomPacketPayload {
    public enum Target { BACKPACK, SYSTEM }

    public static final Type<InventorySortPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("shadowrelease", "sort_inventory"));
    private static final StreamCodec<RegistryFriendlyByteBuf, InventorySortPayload> CODEC = StreamCodec.of(
        (buf, payload) -> buf.writeEnum(payload.target()).writeVarInt(payload.menuId()),
        buf -> new InventorySortPayload(buf.readEnum(Target.class), buf.readVarInt()));

    @Override public Type<InventorySortPayload> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) request.sort(player);
        });
    }

    private void sort(ServerPlayer player) {
        var active = player.containerMenu;
        if (!player.isAlive() || player.isSpectator() || active.containerId != menuId
            || !active.getCarried().isEmpty() || !active.stillValid(player)) return;

        if (target == Target.BACKPACK && active == player.inventoryMenu) {
            var inventory = player.getInventory();
            reorder(9, 36, inventory::getItem, inventory::setItem);
            inventory.setChanged();
            active.broadcastChanges();
        } else if (target == Target.SYSTEM && active instanceof SystemInventoryMenu menu
            && SGAttachments.progression(player).isPlayer()) {
            var access = (SystemInventoryMenuAccess) (Object) menu;
            if (!(access.shadowrelease$page() instanceof SystemInventoryPageAccess page)) return;
            SystemInventory storage = page.shadowrelease$storage();
            if (storage != player.getData(SGAttachments.SYSTEM_INVENTORY)) return;

            int pages = Math.min(menu.pages(), storage.usedPages());
            reorder(0, pages * SystemInventory.PAGE, storage::get, storage::set);
            access.shadowrelease$data().set(0, 0);
            active.broadcastChanges();
        }
    }

    private static void reorder(int start, int end, IntFunction<ItemStack> read,
                                BiConsumer<Integer, ItemStack> write) {
        var contents = new ArrayList<ItemStack>();
        for (int slot = start; slot < end; slot++) {
            var item = read.apply(slot);
            if (!item.isEmpty()) contents.add(item);
        }
        contents.sort(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item.getItem())));
        for (int slot = start; slot < end; slot++) {
            int index = slot - start;
            var next = index < contents.size() ? contents.get(index) : ItemStack.EMPTY;
            if (read.apply(slot) != next) write.accept(slot, next);
        }
    }
}
