package local.shadowrelease.housing;

import com.mojang.logging.LogUtils;
import com.monarchslegacy.core.housing.ResidenceBuildings;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.slf4j.Logger;

public final class ResidenceBlueprints {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ResidenceBlueprints() {}

    public static Optional<StructureTemplate> forPlacement(ServerLevel level, ResourceLocation building, ResidenceTier tier) {
        ResidenceDetails details = ResidenceDetails.forBuilding(building);
        if (details == null) return ResidenceBuildings.template(level, building)
            .map(template -> CinemaWaterFix.template(building, template));

        ResourceLocation file = building.withPath(path -> "structure/" + path + ".nbt");
        var resource = level.getServer().getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            LOGGER.error("Housing template {} is missing", file);
            return Optional.empty();
        }

        try (var input = resource.get().open()) {
            CompoundTag nbt = NbtIo.readCompressed(input, NbtAccounter.create(8 * 1024 * 1024));
            if (nbt.getInt("DataVersion") != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
                throw new IllegalArgumentException("unexpected data version " + nbt.getInt("DataVersion"));
            }
            var size = nbt.getList("size", Tag.TAG_INT);
            if (size.size() != 3) throw new IllegalArgumentException("missing size");
            var dimensions = new BlockPos(size.getInt(0), size.getInt(1), size.getInt(2));
            if (tier.size().filter(dimensions::equals).isEmpty() || !details.size().equals(dimensions)
                || tier.door().filter(details.door()::equals).isEmpty()) {
                throw new IllegalArgumentException("expected stock size and entrance, found " + dimensions + " and " + tier.door());
            }

            var blocks = BuiltInRegistries.BLOCK.asLookup();
            var palette = nbt.getList("palette", Tag.TAG_COMPOUND);
            if (palette.isEmpty()) throw new IllegalArgumentException("missing primary palette");
            int aliases = 0;
            for (int i = 0; i < palette.size(); i++) {
                var raw = palette.getCompound(i);
                try {
                    var state = resolve(blocks, raw);
                    var encoded = NbtUtils.writeBlockState(state);
                    if (!encoded.getString("Name").equals(raw.getString("Name"))) aliases++;
                    palette.set(i, encoded);
                } catch (IllegalArgumentException error) {
                    throw new IllegalArgumentException("palette entry " + i + " " + raw + ": " + error.getMessage(), error);
                }
            }
            nbt.remove("palettes"); // Vanilla selects these using the world position.
            details.furnish(nbt, blocks);
            var template = new StructureTemplate();
            template.load(blocks, nbt);
            LOGGER.info("Housing template {} uses one palette with {} corrected block states", building, aliases);
            return Optional.of(template);
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Housing template {} could not be prepared for placement", building, error);
            return Optional.empty();
        }
    }

    public static BlockState legacyState(HolderGetter<Block> blocks, CompoundTag data) {
        try {
            return resolve(blocks, data);
        } catch (IllegalArgumentException error) {
            LOGGER.warn("Skipping unresolved legacy housing state {}", data, error);
            return Blocks.STRUCTURE_VOID.defaultBlockState();
        }
    }

    static BlockState resolve(HolderGetter<Block> blocks, CompoundTag data) {
        ResourceLocation id = ResourceLocation.tryParse(data.getString("Name"));
        if (id == null) throw new IllegalArgumentException("invalid block resource location");
        var holder = blocks.get(ResourceKey.create(Registries.BLOCK, id));
        if (holder.isEmpty() && id.getNamespace().equals("shadowguild")) {
            holder = blocks.get(ResourceKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("monarchslegacy", id.getPath())));
        }
        if (holder.isEmpty() && id.equals(ResourceLocation.withDefaultNamespace("cut_sandstone_stairs"))) {
            holder = blocks.get(ResourceKey.create(Registries.BLOCK, ResourceLocation.withDefaultNamespace("sandstone_stairs")));
        }
        Block block = holder.orElseThrow(() -> new IllegalArgumentException("unknown block " + id)).value();
        BlockState state = block.defaultBlockState();
        CompoundTag properties = data.getCompound("Properties");
        for (String name : properties.getAllKeys()) {
            var property = block.getStateDefinition().getProperty(name);
            if (property == null) throw new IllegalArgumentException("unknown property " + name + " for " + id);
            state = apply(state, property, properties.getString(name));
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState state, Property<T> property, String value) {
        T parsed = property.getValue(value).orElseThrow(() ->
            new IllegalArgumentException("invalid value " + value + " for " + property.getName()));
        return state.setValue(property, parsed);
    }

    /** Compare logical building names across stock template revisions without authorizing a migration. */
    public static boolean sameBuilding(ResourceLocation installed, ResourceLocation requested) {
        if (installed.equals(requested)) return true;
        if (CinemaFronts.oriented(requested) && CinemaFronts.source(requested).equals(installed)) return true;
        if (!installed.getNamespace().equals("monarchslegacy") && !installed.getNamespace().equals("shadowguild")) return false;
        return ResidenceDetails.forBuilding(requested) != null
            && installed.getPath().replaceFirst("^residence/v[0-9]+/", "residence/").equals(requested.getPath());
    }

    static final class Cells {
        private final Map<BlockPos, CompoundTag> indexed = new HashMap<>();
        private final net.minecraft.nbt.ListTag palette;
        private final net.minecraft.nbt.ListTag blocks;
        private final HolderGetter<Block> lookup;

        Cells(CompoundTag template, HolderGetter<Block> lookup) {
            this.lookup = lookup;
            palette = template.getList("palette", Tag.TAG_COMPOUND);
            blocks = template.getList("blocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < blocks.size(); i++) {
                var cell = blocks.getCompound(i);
                var pos = cell.getList("pos", Tag.TAG_INT);
                indexed.put(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)), cell);
            }
        }

        BlockState at(BlockPos pos) {
            var cell = indexed.get(pos);
            return cell == null ? Blocks.AIR.defaultBlockState()
                : resolve(lookup, palette.getCompound(cell.getInt("state")));
        }

        void put(BlockPos pos, BlockState state) {
            var cell = indexed.get(pos);
            if (cell == null) {
                cell = new CompoundTag();
                var coordinates = new net.minecraft.nbt.ListTag();
                coordinates.add(net.minecraft.nbt.IntTag.valueOf(pos.getX()));
                coordinates.add(net.minecraft.nbt.IntTag.valueOf(pos.getY()));
                coordinates.add(net.minecraft.nbt.IntTag.valueOf(pos.getZ()));
                cell.put("pos", coordinates);
                blocks.add(cell);
                indexed.put(pos, cell);
            } else if (cell.contains("nbt")) {
                throw new IllegalArgumentException("cannot decorate a block entity at " + pos);
            }
            var encoded = NbtUtils.writeBlockState(state);
            int index = palette.indexOf(encoded);
            if (index < 0) {
                index = palette.size();
                palette.add(encoded);
            }
            cell.putInt("state", index);
        }
    }
}
