package local.shadowrelease.housing;

import com.mojang.logging.LogUtils;
import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.core.economy.Till;
import com.monarchslegacy.core.economy.Won;
import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.gate.SGDimensions;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.item.SeoulItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import local.shadowrelease.mixin.ButlerContainerAccess;
import local.shadowrelease.mixin.ResidenceButlerAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.Logger;

import static local.shadowrelease.housing.ButlerProtocol.*;

public final class ButlerService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MEAL_DAY = "monarchslegacy_butler_meal";
    private static final long QUOTE_TICKS = 20 * 120;
    private static final WeakHashMap<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();

    private record Access(ResidenceData.Home home, HousingRules.Plot plot) {}
    private record Storage(RandomizableContainerBlockEntity box, BlockState state) {}
    private record Scan(List<Storage> boxes, int loaded, int total) {}
    private record Entry(Row row, Storage source, ItemStack original) {}
    private record Change(Entry entry, int quantity) {}

    private static final class Session {
        final UUID id = UUID.randomUUID();
        final UUID npc;
        final int homeSlot;
        int revision;
        long expires;
        List<Entry> entries = List.of();
        View view;

        Session(HunterEntity npc, Access access) {
            this.npc = npc.getUUID();
            homeSlot = access.home.slot();
        }
    }

    private ButlerService() {}

    public static boolean open(ServerPlayer player, HunterEntity npc) {
        if (!NetworkRegistry.hasChannel(player.connection, View.TYPE.id())) return false;
        Access access = access(player, npc);
        if (access == null) {
            player.displayClientMessage(text("unavailable"), true);
            return true;
        }
        npc.getNavigation().stop();
        npc.watch(player, 200);
        Session session = new Session(npc, access);
        SESSIONS.put(player, session);
        send(player, access, session, Page.HOME, true, Result.NONE, 0);
        return true;
    }

    private static Access access(ServerPlayer player, HunterEntity npc) {
        if (!player.isAlive() || player.isSpectator() || !SGDimensions.isResidence(player.level())
            || npc == null || !npc.isAlive() || npc.level() != player.level()
            || npc.distanceToSqr(player) > 64 || !ResidenceButler.isButler(npc)
            || ResidenceButlerAccess.shadowrelease$owner(npc).filter(player.getUUID()::equals).isEmpty()) return null;

        var home = ResidenceData.get(player.getServer()).home(player.getUUID()).orElse(null);
        if (home == null || !ResidenceButler.hired(home)
            || HousingRules.slotOf(npc.blockPosition().getX()) != home.slot()
            || ResidenceButlerAccess.shadowrelease$find(player.serverLevel(), player.getUUID(), home).orElse(null) != npc) {
            return null;
        }
        return HousingService.plot(player.registryAccess(), home).map(plot -> new Access(home, plot)).orElse(null);
    }

    public static void handle(ServerPlayer player, Request request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.id.equals(request.session())) return;
        if (request.action() == Action.CLOSE) {
            SESSIONS.remove(player);
            return;
        }
        if (request.revision() != session.revision) return;
        var entity = player.serverLevel().getEntity(session.npc);
        Access access = entity instanceof HunterEntity npc ? access(player, npc) : null;
        if (access == null || access.home.slot() != session.homeSlot) {
            SESSIONS.remove(player);
            send(player, null, session, Page.UNAVAILABLE, false, Result.NONE, 0);
            return;
        }

        switch (request.action()) {
            case HOME -> send(player, access, session, Page.HOME, false, Result.NONE, 0);
            case REPAIR -> send(player, access, session, Page.REPAIR, false, Result.NONE, 0);
            case SALE -> send(player, access, session, Page.SALE, false, Result.NONE, 0);
            case TIDY -> {
                int count = sort(scan(player, access));
                send(player, access, session, Page.HOME, false, Result.SORTED, count);
            }
            case MEAL -> {
                boolean given = mealReady(player) && ResidenceButler.meal(player);
                send(player, access, session, Page.HOME, false, given ? Result.MEAL : Result.MEAL_DONE, 0);
            }
            case CONFIRM -> confirm(player, access, session, request);
            case CLOSE -> { }
        }
    }

    public static long legacyTidy(ServerPlayer player) {
        var home = ResidenceData.get(player.getServer()).home(player.getUUID()).orElse(null);
        HunterEntity npc = home == null || !SGDimensions.isResidence(player.level()) ? null
            : ResidenceButlerAccess.shadowrelease$find(player.serverLevel(), player.getUUID(), home).orElse(null);
        Access access = access(player, npc);
        if (access == null) {
            player.displayClientMessage(text("unavailable"), true);
            return -1;
        }
        int count = sort(scan(player, access));
        player.displayClientMessage(text("result.sorted", count), false);
        return 0;
    }

    private static void send(ServerPlayer player, Access access, Session session, Page page,
                             boolean opening, Result result, long receipt) {
        send(player, access, session, page, opening, result, receipt, List.of());
    }

    private static void send(ServerPlayer player, Access access, Session session, Page page,
                             boolean opening, Result result, long receipt, List<Row> sold) {
        List<Entry> entries = new ArrayList<>();
        int excluded = 0;
        boolean truncated = false;
        Scan scan = new Scan(List.of(), 0, 0);
        if (page == Page.SALE && result != Result.SOLD) {
            scan = scan(player, access);
            for (Storage source : scan.boxes) {
                for (int slot = 0; slot < source.box.getContainerSize(); slot++) {
                    ItemStack item = source.box.getItem(slot);
                    if (item.isEmpty()) continue;
                    long price = salePrice(item);
                    if (price == 0) excluded++;
                    else if (entries.size() == MAX_ROWS) truncated = true;
                    else entries.add(new Entry(new Row(item.copy(), source.box.getBlockPos(), slot, price), source, item));
                }
            }
        } else if (page == Page.REPAIR) {
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack item = inventory.getItem(slot);
                if (item.isDamageableItem() && item.isDamaged()) {
                    entries.add(new Entry(new Row(item.copy(), BlockPos.ZERO, slot,
                        item.getDamageValue() * ButlerPricing.REPAIR_RATE), null, item));
                }
            }
        }
        session.entries = List.copyOf(entries);
        session.expires = player.serverLevel().getGameTime() + QUOTE_TICKS;
        session.view = new View(session.id, ++session.revision, opening, page,
            access == null ? "" : HousingService.tierKey(access.home.tier()),
            WonService.cash(player), WonService.account(player).balance(), WonService.hasOwnCard(player),
            page != Page.UNAVAILABLE && mealReady(player), scan.loaded, scan.total, scan.boxes.size(), excluded,
            truncated, result == Result.SOLD ? sold : entries.stream().map(Entry::row).toList(), result, receipt);
        PacketDistributor.sendToPlayer(player, session.view);
    }

    private static void confirm(ServerPlayer player, Access access, Session session, Request request) {
        Page page = session.view.page();
        if (page != Page.REPAIR && page != Page.SALE) return;
        var changes = new ArrayList<Change>();
        var seen = new HashSet<Integer>();
        long gross = 0;
        Result result = Result.CHANGED;
        if (request.selection().isEmpty() || player.serverLevel().getGameTime() >= session.expires) {
            send(player, access, session, page, false, result, 0);
            return;
        }
        for (Selection selected : request.selection()) {
            if (selected.row() < 0 || selected.row() >= session.entries.size() || !seen.add(selected.row())) break;
            Entry entry = session.entries.get(selected.row());
            int max = page == Page.REPAIR ? 1 : entry.row.item().getCount();
            if (selected.quantity() <= 0 || selected.quantity() > max || !valid(player, access, entry)) break;
            gross += selected.quantity() * entry.row.unitPrice();
            changes.add(new Change(entry, selected.quantity()));
        }
        long amount = page == Page.REPAIR ? gross : ButlerPricing.payout(gross);
        if (changes.size() == request.selection().size() && amount == request.expectedAmount()) {
            result = page == Page.REPAIR ? repair(player, session.view, changes, amount, request.card())
                : sell(player, changes, amount);
        }
        List<Row> sold = result != Result.SOLD ? List.of() : changes.stream().map(change -> {
            Row row = change.entry.row;
            return new Row(row.item().copyWithCount(change.quantity), row.position(), row.slot(), row.unitPrice());
        }).toList();
        send(player, access, session, page, false, result,
            result == Result.SOLD || result == Result.REPAIRED ? amount : 0, sold);
    }

    private static boolean valid(ServerPlayer player, Access access, Entry entry) {
        Row row = entry.row;
        if (entry.source == null) {
            ItemStack item = player.getInventory().getItem(row.slot());
            return item == entry.original && ItemStack.matches(row.item(), item)
                && item.isDamageableItem() && item.getDamageValue() * ButlerPricing.REPAIR_RATE == row.unitPrice();
        }
        BlockPos position = row.position();
        if (!inside(access, position)) return false;
        var chunk = player.serverLevel().getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4);
        if (chunk == null || chunk.getBlockEntities().get(position) != entry.source.box
            || chunk.getBlockState(position) != entry.source.state || !storage(entry.source.box)) return false;
        ItemStack item = entry.source.box.getItem(row.slot());
        return item == entry.original && ItemStack.matches(row.item(), item) && salePrice(item) == row.unitPrice();
    }

    private static Result sell(ServerPlayer player, List<Change> changes, long amount) {
        if (amount == 0) return Result.ZERO;
        var account = WonService.account(player);
        if (account.room() < amount) return Result.ROOM;
        var before = account.copy();
        var written = new ArrayList<Entry>();
        try {
            for (Change change : changes) {
                Entry entry = change.entry;
                written.add(entry);
                entry.source.box.setItem(entry.row.slot(),
                    entry.row.item().copyWithCount(entry.row.item().getCount() - change.quantity));
            }
            if (WonService.credit(player, amount) == amount) return Result.SOLD;
        } catch (RuntimeException error) {
            LOGGER.error("Butler sale failed", error);
        }
        account.assign(before);
        for (Entry entry : written) entry.source.box.setItem(entry.row.slot(), entry.row.item().copy());
        player.syncData(SGAttachments.WON_ACCOUNT);
        return Result.ERROR;
    }

    private static Result repair(ServerPlayer player, View offer, List<Change> changes, long amount, boolean card) {
        if (!Won.valid(amount)) return Result.DENOMINATION;
        var inventory = player.getInventory();
        var account = WonService.account(player);
        if (card) {
            if (!offer.card() || !WonService.hasOwnCard(player) || account.balance() != offer.balance()
                || amount > account.balance()) return Result.FUNDS;
        } else if (WonService.cash(player) != offer.cash() || amount > offer.cash()) {
            return Result.FUNDS;
        }
        var till = Till.open(inventory, account, SeoulItems.wonNotes());
        if ((card ? till.payCard(amount) : till.payCash(amount)).isPresent()) return Result.FUNDS;
        boolean sync = till.commit(inventory, account);
        for (Change change : changes) {
            Row row = change.entry.row;
            ItemStack repaired = row.item().copy();
            repaired.setDamageValue(0);
            inventory.setItem(row.slot(), repaired);
        }
        inventory.setChanged();
        if (sync) player.syncData(SGAttachments.WON_ACCOUNT);
        return Result.REPAIRED;
    }

    static long salePrice(ItemStack item) {
        return item.isEmpty() || item.getCount() > item.getMaxStackSize() || !item.getComponentsPatch().isEmpty()
            ? 0 : ResidenceButler.JUNK.getOrDefault(item.getItem(), 0L);
    }

    private static boolean mealReady(ServerPlayer player) {
        var data = player.getPersistentData();
        return (!data.contains(MEAL_DAY) || data.getLong(MEAL_DAY) < player.level().getDayTime() / 24000L)
            && !ResidenceButlerAccess.shadowrelease$dishes().isEmpty();
    }

    private static Scan scan(ServerPlayer player, Access access) {
        var boxes = new ArrayList<Storage>();
        BlockPos centre = HousingRules.centre(access.home.slot());
        int radius = access.plot.radius();
        int loaded = 0;
        int total = 0;
        for (int x = (centre.getX() - radius) >> 4; x <= (centre.getX() + radius) >> 4; x++) {
            for (int z = (centre.getZ() - radius) >> 4; z <= (centre.getZ() + radius) >> 4; z++) {
                total++;
                var chunk = player.serverLevel().getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                loaded++;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof RandomizableContainerBlockEntity box
                        && inside(access, box.getBlockPos()) && storage(box)) {
                        boxes.add(new Storage(box, box.getBlockState()));
                    }
                }
            }
        }
        boxes.sort(Comparator.comparing(box -> box.box.getBlockPos()));
        return new Scan(boxes, loaded, total);
    }

    private static boolean inside(Access access, BlockPos position) {
        return HousingRules.inPlot(access.home.slot(), access.plot, position);
    }

    private static boolean storage(RandomizableContainerBlockEntity box) {
        return !box.isRemoved() && box.getLootTable() == null
            && LockCode.NO_LOCK.equals(((ButlerContainerAccess)box).shadowrelease$lock())
            && (box instanceof ChestBlockEntity || box instanceof BarrelBlockEntity || box instanceof ShulkerBoxBlockEntity);
    }

    private static int sort(Scan scan) {
        int sorted = 0;
        for (Storage storage : scan.boxes) {
            if (sort(storage.box)) sorted++;
        }
        return sorted;
    }

    static boolean sort(net.minecraft.world.Container box) {
        var contents = new ArrayList<ItemStack>();
        for (int slot = 0; slot < box.getContainerSize(); slot++) {
            ItemStack stack = box.getItem(slot);
            if (!stack.isEmpty()) {
                if (stack.getCount() > box.getMaxStackSize(stack)) return false;
                contents.add(stack);
            }
        }
        contents.sort(Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())));
        for (int slot = 0; slot < box.getContainerSize(); slot++) {
            box.setItem(slot, slot < contents.size() ? contents.get(slot) : ItemStack.EMPTY);
        }
        box.setChanged();
        return true;
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("shadowrelease.butler." + key, args);
    }
}
