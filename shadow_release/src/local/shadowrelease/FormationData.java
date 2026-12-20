package local.shadowrelease;

import local.shadowrelease.Formation.Preset;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.*;

final class FormationData extends SavedData {
    static final String FILE = "shadowrelease_army";
    private static final int SCHEMA = 1;
    private static final Factory<FormationData> FACTORY =
        new Factory<>(FormationData::new, FormationData::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    private final Map<UUID, Owner> owners = new LinkedHashMap<>();

    static FormationData read(MinecraftServer server) {
        var storage = server.overworld().getDataStorage();
        var path = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE + ".dat");
        return read(storage, path);
    }

    static FormationData read(DimensionDataStorage storage, Path path) {
        FormationData data = storage.get(FACTORY, FILE);
        if (data != null) return data;
        if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return null;
        data = new FormationData();
        storage.set(FILE, data);
        return data;
    }

    Owner owner(UUID id) {
        return owners.computeIfAbsent(id, ignored -> new Owner());
    }

    static final class Owner {
        Preset active = Preset.ALL;
        final Set<UUID> stars = new LinkedHashSet<>();
        final EnumMap<Preset, List<UUID>> rosters = new EnumMap<>(Preset.class);

        List<UUID> roster(Preset preset) {
            return rosters.getOrDefault(preset, List.of());
        }

        void remove(UUID id) {
            stars.remove(id);
            rosters.replaceAll((preset, roster) -> roster.stream().filter(member -> !member.equals(id)).toList());
        }
    }

    static FormationData load(CompoundTag root, HolderLookup.Provider registries) {
        if (!root.contains("schema", Tag.TAG_INT) || root.getInt("schema") != SCHEMA) {
            throw new IllegalArgumentException("Invalid shadowrelease schema");
        }
        FormationData data = new FormationData();
        CompoundTag owners = requireCompound(root, "owners");
        for (String id : owners.getAllKeys()) {
            CompoundTag entry = requireCompound(owners, id);
            Owner owner = data.owner(UUID.fromString(id));
            if (!entry.contains("active", Tag.TAG_STRING)) throw new IllegalArgumentException("Missing active preset");
            owner.active = Preset.valueOf(entry.getString("active"));
            owner.stars.addAll(readIds(entry, "stars"));
            CompoundTag rosters = requireCompound(entry, "rosters");
            for (Preset preset : Preset.values()) {
                if (preset != Preset.ALL) owner.rosters.put(preset, readIds(rosters, preset.name()));
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        root.putInt("schema", SCHEMA);
        CompoundTag entries = new CompoundTag();
        owners.forEach((id, owner) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("active", owner.active.name());
            entry.put("stars", writeIds(owner.stars));
            CompoundTag rosters = new CompoundTag();
            for (Preset preset : Preset.values()) {
                if (preset != Preset.ALL) rosters.put(preset.name(), writeIds(owner.roster(preset)));
            }
            entry.put("rosters", rosters);
            entries.put(id.toString(), entry);
        });
        root.put("owners", entries);
        return root;
    }

    private static CompoundTag requireCompound(CompoundTag tag, String key) {
        if (tag.get(key) instanceof CompoundTag compound) return compound;
        throw new IllegalArgumentException("Missing compound: " + key);
    }

    private static List<UUID> readIds(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag list) || (!list.isEmpty() && list.getElementType() != Tag.TAG_STRING)) {
            throw new IllegalArgumentException("Invalid UUID list: " + key);
        }
        Set<UUID> ids = new LinkedHashSet<>();
        list.forEach(element -> ids.add(UUID.fromString(element.getAsString())));
        return List.copyOf(ids);
    }

    private static ListTag writeIds(Collection<UUID> ids) {
        ListTag list = new ListTag();
        ids.forEach(id -> list.add(StringTag.valueOf(id.toString())));
        return list;
    }
}

