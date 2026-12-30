package local.shadowrelease;

import com.monarchslegacy.core.shadow.*;
import com.monarchslegacy.network.payload.ArmySyncPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.gui.screens.ConfirmScreen;
import local.shadowrelease.Formation.Preset;
import java.util.*;

public class Check {
    static ShadowSoldier soldier(String name, int squad) {
        return ShadowSoldier.extracted(UUID.randomUUID(), name, ResourceLocation.parse("monarchslegacy:magic_beast"),
            ShadowRole.values()[0], 350, 50, new CompoundTag()).withSquad(squad);
    }
    static void require(boolean value) {
        if (!value) throw new AssertionError();
    }
    public static void main(String[] args) throws Exception {
        ButlerPricingTest.run();
        SoloTrainingTest.run();
        CourierReturnTest.run();
        DungeonWavesTest.run();
        EncounterTest.run();
        SystemUiCheck.run();
        ShadowCardCheck.run();
        var army = new ShadowArmy();
        var client = new ShadowArmy();
        var spider = soldier("Пещерный паук", 3);
        var twin = soldier("Пещерный паук", 3);
        var knight = soldier("Кроваво-красный Игрис", 1);
        for (var entry : List.of(spider,twin,knight)) army.add(entry);
        for (var packet : ArmySyncPayload.split(false,army.drainPending())) client.apply(packet);
        require(client.size()==3);
        var canceled = new ArrayList<Boolean>();
        var confirm = new ArrayList<Boolean>();
        var dialog = ShadowRelease.confirmation(spider,canceled::add);
        var callback = ConfirmScreen.class.getDeclaredField("callback");
        callback.setAccessible(true);
        var response = (it.unimi.dsi.fastutil.booleans.BooleanConsumer)callback.get(dialog);
        require(dialog.keyPressed(256,0,0));
        response.accept(true);
        require(canceled.equals(List.of(false)));
        var dialog2 = ShadowRelease.confirmation(spider,confirm::add);
        var response2 = (it.unimi.dsi.fastutil.booleans.BooleanConsumer)callback.get(dialog2);
        response2.accept(true);
        response2.accept(true);
        require(confirm.equals(List.of(true)));
        require(army.size()==3);
        System.out.println("PASS: Escape cancels, dialog confirmation runs exactly once");
        require(!ShadowRelease.remove(army, spider, ()->false));
        require(!ShadowRelease.remove(army, spider.withName("Подмена"), ()->true));
        require(!ShadowRelease.remove(army, spider.withSquad(2), ()->true));
        require(!ShadowRelease.remove(army, soldier("Пещерный паук",3), ()->true));
        require(army.size()==3 && !army.hasPending());
        army.announceDeployed(spider.id(),true);
        for (var packet : ArmySyncPayload.split(false,army.drainPending())) client.apply(packet);
        require(client.isDeployed(spider.id()));
        require(ShadowRelease.remove(army, spider, ()->{army.announceDeployed(spider.id(),false);return true;}));
        require(!ShadowRelease.remove(army, spider, ()->true));
        for (var packet : ArmySyncPayload.split(false,army.drainPending())) client.apply(packet);
        require(!client.isDeployed(spider.id()));
        require(army.size()==2 && client.size()==2 && client.find(spider.id()).isEmpty());
        require(client.find(knight.id()).isPresent() && client.find(twin.id()).isPresent());
        require(ShadowRelease.remove(army, twin, ()->true));
        for (var packet : ArmySyncPayload.split(false,army.drainPending())) client.apply(packet);
        require(army.size()==1 && client.size()==1 && client.find(knight.id()).isPresent());
        System.out.println("PASS: deployed/resting, exact UUID, failed recall, stale name/squad, repeat and sync");
        priority();
        persistence();
        try {
            savedDataStorage();
            recommendations();
        } finally {
            net.minecraft.Util.shutdownExecutors();
        }
    }

    static void priority() {
        var army = new ShadowArmy();
        for (int i = 0; i < 110; i++) army.add(soldier("Одинаковые имена", i % 4));
        var stored = List.copyOf(army.soldiers());
        var star = stored.get(108);
        var stars = Set.of(star.id());
        require(Formation.ordered(army.soldiers(), Set.of(), null).subList(0, 64).equals(stored.subList(0, 64)));
        var ordered = Formation.ordered(army.soldiers(), stars, null);
        require(ordered.getFirst().equals(star) && ordered.subList(1, 64).equals(stored.subList(0, 63)));
        require(army.soldiers().equals(stored));
        var roster = stored.subList(0, 18).reversed().stream().map(ShadowSoldier::id).toList();
        require(Formation.ordered(stored, stars, roster).equals(stored.subList(0, 18).reversed()));
        require(Formation.ordered(stored, stars, List.of()).isEmpty());
        require(Formation.ordered(stored, stars, List.of(UUID.randomUUID())).isEmpty());
        var excessStars = new HashSet<>(stored.subList(20, 100).stream().map(ShadowSoldier::id).toList());
        require(Formation.ordered(stored, excessStars, null).subList(0, 64).equals(stored.subList(20, 84)));
        var owner = UUID.randomUUID();
        var ledger = new ArmyLedger();
        var squad = ArmySquads.resting(ledger, owner, stored, ArmySquads.members(1));
        require(Formation.ordered(squad, stars, null).equals(squad));
        ledger.deploy(owner, star.id(), UUID.randomUUID());
        require(!ArmySquads.resting(ledger, owner, stored, candidate -> true).contains(star));
        var throttle = new ArmyThrottle();
        require(!throttle.throttled(owner, 100, 20));
        require(throttle.throttled(owner, 101, 20));
        require(!throttle.throttled(owner, 120, 20));
        var calls = new ArrayList<UUID>();
        require(!ShadowRelease.remove(army, star, stars, () -> calls.add(star.id())));
        require(army.find(star.id()).isPresent() && calls.isEmpty());
        System.out.println("PASS: 110/64, stable priority, short/empty/over-limit, squad, ledger and cooldown, protected recall");
    }

    static void persistence() throws Exception {
        var owner = UUID.randomUUID();
        var star = soldier("Игрис", 1).withProgress(26, 13245);
        var twin = soldier("Игрис", 1);
        var state = new FormationData();
        require(state.owner(owner).active == Preset.ALL);
        state.owner(owner).stars.add(star.id());
        state.owner(owner).active = Preset.FARM;
        state.owner(owner).rosters.put(Preset.BOSSES, List.of(star.id(), twin.id()));
        state.owner(owner).rosters.put(Preset.DEFENSE, List.of(star.id()));
        var otherOwner = UUID.randomUUID();
        state.owner(otherOwner).rosters.put(Preset.FARM, List.of(twin.id()));
        var save = state.save(new CompoundTag(), null);
        var file = java.nio.file.Files.createTempFile("shadow-release-check", ".dat");
        FormationData loaded;
        try {
            net.minecraft.nbt.NbtIo.writeCompressed(save, file);
            loaded = FormationData.load(net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap()), null);
        } finally {
            java.nio.file.Files.delete(file);
        }
        var renamed = star.withName("Переименованная тень").withSquad(2);
        require(renamed.level() == 26 && renamed.experience() == 13245 && renamed.squad() == 2);
        var restored = loaded.owner(owner);
        require(restored.active == Preset.FARM && restored.roster(Preset.FARM).isEmpty());
        require(restored.stars.contains(renamed.id()) && !restored.stars.contains(twin.id()));
        require(restored.roster(Preset.BOSSES).equals(List.of(star.id(), twin.id())));
        require(restored.roster(Preset.DEFENSE).equals(List.of(star.id())));
        require(!loaded.owner(otherOwner).stars.contains(star.id()));
        require(new FormationData().owner(owner).roster(Preset.BOSSES).isEmpty());
        restored.remove(star.id());
        require(restored.roster(Preset.BOSSES).equals(List.of(twin.id())) && restored.roster(Preset.DEFENSE).isEmpty());
        require(loaded.owner(otherOwner).roster(Preset.FARM).equals(List.of(twin.id())));
        save.putInt("schema", 999);
        try {
            FormationData.load(save, null);
            throw new AssertionError("Corrupt schema accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("PASS: save/reload NBT, UUID identity, owner/world separation, overlapping lists, corruption");
    }

    static void recommendations() {
        var choices = new ArrayList<AutoRoster.Choice>();
        for (int i = 0; i < 80; i++) {
            ShadowSoldier soldier = ShadowSoldier.extracted(UUID.randomUUID(), "Тень",
                ResourceLocation.parse("monarchslegacy:magic_beast"), ShadowRole.values()[i % ShadowRole.values().length],
                300 + i, 50 - i / 2.0, new CompoundTag());
            choices.add(new AutoRoster.Choice(soldier.id(), i == 79, soldier.maxHealth(), soldier.attackDamage(),
                CombatProfile.inspect(soldier, null)));
        }
        var look = new CompoundTag();
        look.putString("Identity", "monarchslegacy:iron");
        var kim = ShadowSoldier.extracted(UUID.randomUUID(), "Любое имя", ResourceLocation.parse("monarchslegacy:hunter"),
            ShadowRole.KNIGHT, 300, 50, look);
        require(CombatProfile.inspect(kim, null).special() == ShadowSpecial.RAMPART_CHARGE);
        for (Preset preset : List.of(Preset.BOSSES, Preset.FARM, Preset.DEFENSE)) {
            var picks = AutoRoster.choose(preset, choices, 64);
            require(picks.size() == 64 && picks.equals(AutoRoster.choose(preset, choices, 64)));
            require(picks.stream().map(p -> p.choice().id()).distinct().count() == 64);
            require(picks.stream().anyMatch(p -> p.choice().favorite()));
            require(AutoRoster.choose(preset, choices.subList(0, 3), 64).size() == 3);
            require(AutoRoster.choose(preset, List.of(), 64).isEmpty());
        }
        System.out.println("PASS: all recommendations deterministic, limit, stars, unique IDs, named special");
    }

    static void savedDataStorage() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        var fixer = net.minecraft.util.datafix.DataFixers.getDataFixer();
        var registries = net.minecraft.core.RegistryAccess.EMPTY;
        var dir = java.nio.file.Files.createTempDirectory("shadow-army-storage-");
        var file = dir.resolve(FormationData.FILE + ".dat");
        try {
            var owner = UUID.randomUUID();
            var star = UUID.randomUUID();
            var storage = new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), fixer, registries);
            var data = FormationData.read(storage, file);
            data.owner(owner).stars.add(star);
            data.owner(owner).rosters.put(Preset.BOSSES, List.of(star));
            data.setDirty();
            storage.save();
            for (int wait = 0; wait < 100 && !java.nio.file.Files.isRegularFile(file); wait++) {
                Thread.sleep(25);
            }
            require(java.nio.file.Files.isRegularFile(file));
            var restarted = new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), fixer, registries);
            var loaded = FormationData.read(restarted, file);
            require(loaded != null && loaded.owner(owner).stars.contains(star));
            require(loaded.owner(owner).roster(Preset.BOSSES).equals(List.of(star)));

            byte[] corrupt = {1, 2, 3};
            java.nio.file.Files.write(file, corrupt);
            var invalid = new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), fixer, registries);
            require(FormationData.read(invalid, file) == null);
            invalid.save();
            require(Arrays.equals(java.nio.file.Files.readAllBytes(file), corrupt));
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.delete(dir);
        }
        System.out.println("PASS: vanilla world storage reload and corrupt file preserved");
    }
}
