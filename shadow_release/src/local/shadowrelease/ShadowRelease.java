package local.shadowrelease;

import com.monarchslegacy.core.shadow.ShadowArmy;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import local.shadowrelease.Formation.Preset;
import local.shadowrelease.client.InventorySortControls;
import local.shadowrelease.client.systemui.ShadowCards;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

@Mod(value = "shadowrelease", dist = Dist.CLIENT)
public final class ShadowRelease {
    private static Session cachedSession;
    private static ArmyActions.Snapshot snapshot;
    private static long nextRefresh;

    private record Session(IntegratedServer server, UUID owner) {}

    public ShadowRelease(IEventBus modBus) {
        EliteMobs.register();
        ShadowCards.register();
        InventorySortControls.register();
        modBus.addListener(AriseTargetPayload::register);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            cachedSession = null;
            snapshot = null;
        });
    }

    private static Session session() {
        var client = Minecraft.getInstance();
        var server = client.getSingleplayerServer();
        if (server == null || client.player == null) return null;
        return new Session(server, client.player.getUUID());
    }

    public static boolean local() {
        var client = Minecraft.getInstance();
        return client.getSingleplayerServer() != null && client.player != null;
    }

    private static <T> void send(Session expected, Function<ServerPlayer, T> action, Consumer<T> complete) {
        if (expected == null || !expected.equals(session())) return;
        var client = Minecraft.getInstance();
        expected.server.execute(() -> {
            ServerPlayer player = expected.server.getPlayerList().getPlayer(expected.owner);
            if (player == null || !expected.server.isSingleplayerOwner(player.getGameProfile())) return;
            T result = action.apply(player);
            ArmyActions.Snapshot state = ArmyActions.snapshot(player);
            client.execute(() -> {
                if (!expected.equals(session())) return;
                cachedSession = expected;
                snapshot = state;
                if (complete != null) complete.accept(result);
            });
        });
    }

    public static void refresh() {
        Session current = session();
        if (current == null) {
            cachedSession = null;
            snapshot = null;
            return;
        }
        long now = System.nanoTime();
        if (!current.equals(cachedSession)) {
            snapshot = null;
            cachedSession = current;
            nextRefresh = now;
        }
        if (now < nextRefresh) return;
        nextRefresh = now + 500_000_000L;
        send(current, player -> true, null);
    }

    static ArmyActions.Snapshot state() {
        return cachedSession != null && cachedSession.equals(session()) ? snapshot : null;
    }

    public static boolean available() {
        var state = state();
        return state != null && state.valid();
    }

    public static boolean starred(UUID id) {
        var state = state();
        return state != null && state.stars().contains(id);
    }

    public static String dataStatus() {
        return state() == null ? "Ожидание данных сервера…" : ArmyActions.DATA_ERROR;
    }

    public static void star(ShadowSoldier target) {
        if (target == null || !available()) return;
        boolean enable = !starred(target.id());
        send(session(), player -> {
            ArmyActions.star(player, target.id(), enable);
            return true;
        }, null);
    }

    public static void toggle(boolean shortcut, int squad) {
        send(session(), player -> {
            ArmyActions.toggle(player, shortcut, squad);
            return true;
        }, null);
    }

    static void move(Set<UUID> ids, int squad, Consumer<String> complete) {
        var selected = Set.copyOf(ids);
        send(session(), player -> ArmyActions.move(player, selected, squad), complete);
    }

    static void save(Preset preset, List<UUID> ids, Consumer<Boolean> complete) {
        var roster = List.copyOf(ids);
        send(session(), player -> ArmyActions.save(player, preset, roster), complete);
    }

    static void activate(Preset preset) {
        send(session(), player -> {
            ArmyActions.activate(player, preset);
            return true;
        }, null);
    }

    public static void open(ShadowSoldier selected, int squad, String query, Set<String> roles, boolean summonedOnly) {
        var client = Minecraft.getInstance();
        if (local() && client.screen != null) {
            client.setScreen(new ManagementScreen(client.screen, selected, squad, query, roles, summonedOnly));
        }
    }

    public static void ask(ShadowSoldier target) {
        Minecraft client = Minecraft.getInstance();
        Screen parent = client.screen;
        Session expected = session();
        if (target == null || parent == null || expected == null) return;
        if (!available() || starred(target.id())) {
            client.player.displayClientMessage(Component.literal(available() ? "Сначала сними звезду." : dataStatus()), true);
            return;
        }
        ConfirmScreen dialog = confirmation(target, yes -> {
            if (!expected.equals(session())) return;
            client.setScreen(parent);
            if (yes) send(expected, player -> ArmyActions.remove(player, target), null);
        });
        client.setScreen(dialog);
        dialog.setDelay(10);
    }

    static ConfirmScreen confirmation(ShadowSoldier target, Consumer<Boolean> action) {
        String squad = target.squad() == 0 ? Formation.squad(0) : "отряд " + Formation.squad(target.squad());
        String detail = "«" + target.name() + "» · ур. " + target.level() + " · " + squad +
            "\nТень и весь её опыт будут потеряны. Отменить удаление нельзя.";
        var used = new java.util.concurrent.atomic.AtomicBoolean();
        return new ConfirmScreen(yes -> {
            if (used.compareAndSet(false, true)) action.accept(yes);
        }, Component.literal("Удалить тень из армии?"), Component.literal(detail),
           Component.literal("Удалить навсегда"), Component.literal("Отмена")) {
            @Override
            public boolean isPauseScreen() {
                return false;
            }
        };
    }

    static boolean remove(ShadowArmy army, ShadowSoldier target, BooleanSupplier recall) {
        return remove(army, target, Set.of(), recall);
    }

    static boolean remove(ShadowArmy army, ShadowSoldier target, Set<UUID> stars, BooleanSupplier recall) {
        ShadowSoldier existing = army.find(target.id()).orElse(null);
        if (existing == null || !existing.name().equals(target.name()) ||
            existing.squad() != target.squad() || !existing.originType().equals(target.originType())) return false;
        return !stars.contains(existing.id()) && recall.getAsBoolean() && army.remove(existing.id());
    }
}

