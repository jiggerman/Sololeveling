package local.shadowrelease.housing;

import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Match each approved building's exterior approach to the south-side residence exit. */
public final class CinemaFronts {
    private static final String SOURCE = "cinema/";
    private static final String ORIENTED = "cinema/front/";
    private static final int APRON_DEPTH = 7;
    private static final Map<String, Front> FRONTS = Map.of(
        "hongdae", new Front(Rotation.CLOCKWISE_90, new BlockPos(24, 1, 7), true),
        "seongsu", new Front(Rotation.CLOCKWISE_90, new BlockPos(15, 3, 7), true),
        "yeouido", new Front(Rotation.NONE, new BlockPos(15, 1, 20), false),
        "yeonnam", new Front(Rotation.NONE, new BlockPos(18, 1, 24), false),
        "hangang", new Front(Rotation.CLOCKWISE_90, new BlockPos(38, 2, 30), true),
        "cinema_tower", new Front(Rotation.NONE, new BlockPos(19, 1, 25), true),
        "bukchon", new Front(Rotation.NONE, new BlockPos(37, 2, 59), true)
    );

    private CinemaFronts() {}

    public static Optional<ResidenceTier> originalTier(RegistryAccess access, ResourceLocation id) {
        return access.registry(SGRegistries.RESIDENCE_TIER).flatMap(registry -> registry.getOptional(id));
    }

    public static boolean oriented(ResourceLocation building) {
        return building.getNamespace().equals("shadowrelease") && building.getPath().startsWith(ORIENTED)
            && FRONTS.containsKey(building.getPath().substring(ORIENTED.length()));
    }

    public static ResourceLocation source(ResourceLocation building) {
        return oriented(building) ? building.withPath(SOURCE + building.getPath().substring(ORIENTED.length())) : building;
    }

    public static ResidenceTier compact(ResidenceTier original) {
        var building = original.building().orElse(null);
        if (building == null || !building.getNamespace().equals("shadowrelease")
            || !building.getPath().startsWith(SOURCE)) return original;
        String name = building.getPath().substring(SOURCE.length());
        var front = FRONTS.get(name);
        if (front == null) return original;
        var size = original.size().orElseThrow();
        var entrance = front.position(front.entrance(), size);
        int width = front.width(size);
        int depth = front.depth(size);
        var door = new BlockPos(entrance.getX(), 1, depth + 3);
        var bounds = new BlockPos(width, size.getY(), depth + APRON_DEPTH);
        var exit = new BlockPos(0, 0, 5);
        var corner = exit.subtract(door);
        int radius = Math.max(
            Math.max(Math.abs(corner.getX()), Math.abs(corner.getX() + width - 1)),
            Math.max(Math.abs(corner.getZ()), Math.abs(corner.getZ() + bounds.getZ() - 1))) + 5;
        return new ResidenceTier(original.order(), original.price(), radius, original.height(), original.depth(),
            Optional.of(building.withPath(ORIENTED + name)), Optional.of(door), Optional.of(bounds));
    }

    public static Optional<StructureTemplate> template(ServerLevel level, ResourceLocation building) {
        String name = building.getPath().substring(ORIENTED.length());
        var rawTier = originalTier(level.registryAccess(), CinemaEstates.id(name)).orElseThrow();
        var rawId = source(building);
        return level.getServer().getStructureManager().get(rawId)
            .map(original -> normalize(CinemaWaterFix.template(rawId, original), rawTier, FRONTS.get(name)));
    }

    private static StructureTemplate normalize(StructureTemplate template, ResidenceTier original, Front front) {
        var size = original.size().orElseThrow();
        if (!template.getSize().equals(size)) throw new IllegalArgumentException("Unexpected Cinema template size for " + original.building());
        var data = template.save(new CompoundTag());
        var blocks = data.getList("blocks", Tag.TAG_COMPOUND);
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        var registry = BuiltInRegistries.BLOCK.asLookup();
        var rotated = new ListTag();
        var cells = new ListTag();
        Map<BlockState, Integer> states = new HashMap<>();
        var oldDoor = original.door().orElseThrow();
        int buildingDepth = front.buildingDepth(size);
        var rotatedStates = new BlockState[palette.size()];
        BlockState exit = null;
        for (int i = 0; i < blocks.size(); i++) {
            var cell = blocks.getCompound(i);
            var coordinates = cell.getList("pos", Tag.TAG_INT);
            var position = new BlockPos(coordinates.getInt(0), coordinates.getInt(1), coordinates.getInt(2));
            var encoded = palette.getCompound(cell.getInt("state"));
            if (position.equals(oldDoor)) {
                exit = NbtUtils.readBlockState(registry, encoded);
            }
            // The catalogue's temporary approach pads are cut away. Doors built into the
            // officetel and studio remain part of those facades.
            if (position.getZ() >= buildingDepth) continue;
            int index = cell.getInt("state");
            var state = rotatedStates[index];
            if (state == null) {
                state = NbtUtils.readBlockState(registry, encoded).rotate(front.rotation());
                rotatedStates[index] = state;
            }
            position(cell, front.position(position, size), state, states, rotated);
            cells.add(cell);
        }
        if (exit == null || !(exit.getBlock() instanceof DoorBlock)) {
            throw new IllegalArgumentException("Missing Cinema exit door for " + original.building());
        }
        var tier = compact(original);
        var door = tier.door().orElseThrow();
        for (int z = front.depth(size); z < tier.size().orElseThrow().getZ(); z++) {
            for (int x = door.getX() - 1; x <= door.getX() + 1; x++) {
                add(cells, new BlockPos(x, 0, z), Blocks.POLISHED_ANDESITE.defaultBlockState(), states, rotated);
            }
        }
        add(cells, door, exit.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), states, rotated);
        add(cells, door.above(), exit.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), states, rotated);
        data.put("blocks", cells);
        data.put("palette", rotated);
        data.put("size", coordinates(tier.size().orElseThrow()));
        var result = new StructureTemplate();
        result.load(registry, data);
        return result;
    }

    private static ListTag coordinates(Vec3i position) {
        var tag = new ListTag();
        tag.add(IntTag.valueOf(position.getX()));
        tag.add(IntTag.valueOf(position.getY()));
        tag.add(IntTag.valueOf(position.getZ()));
        return tag;
    }

    private static void position(CompoundTag cell, BlockPos position, BlockState state,
            Map<BlockState, Integer> states, ListTag palette) {
        cell.put("pos", coordinates(position));
        cell.putInt("state", states.computeIfAbsent(state, missing -> {
            int index = palette.size();
            palette.add(NbtUtils.writeBlockState(missing));
            return index;
        }));
    }

    private static void add(ListTag cells, BlockPos position, BlockState state,
            Map<BlockState, Integer> states, ListTag palette) {
        var cell = new CompoundTag();
        position(cell, position, state, states, palette);
        cells.add(cell);
    }

    private record Front(Rotation rotation, BlockPos entrance, boolean exportedApron) {
        int buildingDepth(Vec3i size) {
            return size.getZ() - (exportedApron ? APRON_DEPTH : 0);
        }

        int width(Vec3i size) {
            return rotation == Rotation.NONE ? size.getX() : buildingDepth(size);
        }

        int depth(Vec3i size) {
            return rotation == Rotation.NONE ? buildingDepth(size) : size.getX();
        }

        BlockPos position(BlockPos original, Vec3i size) {
            if (rotation == Rotation.NONE) return original;
            return StructureTemplate.transform(original, Mirror.NONE, rotation, BlockPos.ZERO)
                .offset(buildingDepth(size) - 1, 0, 0);
        }
    }
}
