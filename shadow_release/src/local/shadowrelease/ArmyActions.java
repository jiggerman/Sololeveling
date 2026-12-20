package local.shadowrelease;

import com.monarchslegacy.SGConfig;
import com.monarchslegacy.core.penalty.PenaltyZoneService;
import com.monarchslegacy.core.shadow.*;
import local.shadowrelease.Formation.Preset;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.function.Consumer;

public final class ArmyActions {
    static final String DATA_ERROR = "Данные составов и звёзд повреждены. Закрой мир и восстанови shadowrelease_army.dat из копии.";
    record Snapshot(boolean valid, Preset active, Set<UUID> stars, Map<Preset, List<UUID>> rosters,
                    int limit, int deployed, boolean allowed) {
        List<UUID> roster(Preset preset) {
            return rosters.getOrDefault(preset, List.of());
        }
    }

    private record Summon(ServerPlayer player, Set<UUID> stars, List<UUID> roster) {}
    private record Batch(ServerPlayer player, UUID soldier) {}
    private static final ThreadLocal<Summon> SUMMON = new ThreadLocal<>();
    private static final ThreadLocal<Batch> BATCH = new ThreadLocal<>();

    private ArmyActions() {}

    static Snapshot snapshot(ServerPlayer player) {
        FormationData data = FormationData.read(player.server);
        var owner = data == null ? new FormationData.Owner() : data.owner(player.getUUID());
        return new Snapshot(data != null, owner.active, Set.copyOf(owner.stars), Map.copyOf(owner.rosters),
            SGConfig.MAX_SUMMONED_SHADOWS.get(), ShadowArmyService.deployedCount(player),
            player.isAlive() && PenaltyZoneService.armyAllowed(player));
    }

    private static boolean change(ServerPlayer player, Consumer<FormationData.Owner> action) {
        FormationData data = FormationData.read(player.server);
        if (data == null) {
            message(player, DATA_ERROR);
            return false;
        }
        action.accept(data.owner(player.getUUID()));
        data.setDirty();
        return true;
    }

    static void star(ServerPlayer player, UUID id, boolean enabled) {
        if (ShadowArmyService.army(player).find(id).isEmpty()) {
            message(player, "Тень больше недоступна.");
            return;
        }
        change(player, owner -> {
            if (enabled) owner.stars.add(id);
            else owner.stars.remove(id);
        });
    }

    static boolean save(ServerPlayer player, Preset preset, Collection<UUID> ids) {
        if (preset == Preset.ALL) return false;
        Set<UUID> owned = new HashSet<>();
        ShadowArmyService.army(player).soldiers().forEach(soldier -> owned.add(soldier.id()));
        Set<UUID> unique = new LinkedHashSet<>(ids);
        int requested = unique.size();
        unique.retainAll(owned);
        if (!change(player, owner -> owner.rosters.put(preset, List.copyOf(unique)))) return false;
        int skipped = requested - unique.size();
        message(player, "«" + preset.label + "» сохранён · " + unique.size() + " · пропущено " + skipped);
        return true;
    }

    static void activate(ServerPlayer player, Preset preset) {
        if (change(player, owner -> owner.active = preset)) {
            message(player, "Активен для призыва · " + preset.label);
        }
    }

    static String move(ServerPlayer player, Set<UUID> ids, int squad) {
        if (squad < 0 || squad > 3) return "Неизвестный отряд.";
        int moved = 0;
        try {
            for (UUID id : ids) {
                BATCH.set(new Batch(player, id));
                if (ShadowArmyService.assignSquad(player, id, squad)) moved++;
            }
        } finally {
            BATCH.remove();
            ShadowArmyService.flush(player);
        }
        String destination = squad == 0 ? "Без отряда" : "В отряд " + Formation.squad(squad);
        return destination + " · переведено " + moved + " · пропущено " + (ids.size() - moved);
    }

    public static boolean quietAssignment(ServerPlayer player, UUID id) {
        Batch batch = BATCH.get();
        return batch != null && batch.player == player && batch.soldier.equals(id);
    }

    static void toggle(ServerPlayer player, boolean shortcut, int squad) {
        FormationData data = FormationData.read(player.server);
        var owner = data == null ? new FormationData.Owner() : data.owner(player.getUUID());
        Preset preset = shortcut ? owner.active : Preset.ALL;
        List<UUID> roster = preset == Preset.ALL ? null : owner.roster(preset);
        int before = ShadowArmyService.deployedCount(player);
        if (shortcut && data == null && before == 0) {
            message(player, DATA_ERROR);
            return;
        }
        ShadowArmyService.Toggle result;
        try {
            if (roster != null || !owner.stars.isEmpty()) SUMMON.set(new Summon(player, owner.stars, roster));
            result = ShadowArmyService.toggle(player, squad);
        } finally {
            SUMMON.remove();
        }
        ShadowArmyService.flush(player);
        if (!shortcut) return;

        int after = ShadowArmyService.deployedCount(player);
        switch (result) {
            case THROTTLED -> message(player, "Подожди откат призыва · " + SGConfig.ARMY_TOGGLE_COOLDOWN_TICKS.get() + " тиков");
            case DISMISSED -> message(player, "Отозвано " + (before - after) + " · следующий состав — " + preset.label);
            case SUMMONED -> {
                int size = roster == null ? ShadowArmyService.army(player).size() : roster.size();
                message(player, preset.label + " · призвано " + (after - before) + " из " + size);
            }
            case NOTHING -> {
                if (!player.isAlive()) message(player, "Призыв недоступен после гибели.");
                else if (PenaltyZoneService.armyAllowed(player)) {
                    String reason = roster != null && roster.isEmpty() ? "состав пуст" : "нет доступных теней для призыва";
                    message(player, preset.label + " · " + reason);
                }
            }
        }
    }

    public static List<ShadowSoldier> candidates(ServerPlayer player, List<ShadowSoldier> candidates) {
        Summon context = SUMMON.get();
        if (context == null || context.player != player) return candidates;
        SUMMON.remove();
        return Formation.ordered(candidates, context.stars, context.roster);
    }

    static boolean remove(ServerPlayer player, ShadowSoldier target) {
        FormationData data = FormationData.read(player.server);
        if (data == null) {
            message(player, DATA_ERROR);
            return false;
        }
        FormationData.Owner owner = data.owner(player.getUUID());
        boolean done = ShadowRelease.remove(ShadowArmyService.army(player), target, owner.stars,
            () -> !ShadowArmyService.isDeployed(player, target.id()) || ShadowArmyService.dismissOne(player, target.id()));
        if (done) {
            owner.remove(target.id());
            data.setDirty();
            ShadowArmyService.flush(player);
        }
        message(player, done ? "Тень «" + target.name() + "» удалена из армии." :
            owner.stars.contains(target.id()) ? "Сначала сними звезду." : "Тень не удалена. Выбери её заново.");
        return done;
    }

    static void message(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}

