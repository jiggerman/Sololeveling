package local.shadowrelease.housing;

import local.shadowrelease.housing.ResidenceBlueprints.Cells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

enum ResidenceDetails {
    STUDIO("studio", 27, 14, 27, 14, 20),
    OFFICETEL("officetel", 25, 15, 25, 11, 16),
    APARTMENT("apartment", 33, 14, 31, 16, 22),
    HANOK("hanok", 45, 18, 41, 22, 32),
    VILLA("villa", 47, 18, 35, 21, 20),
    PENTHOUSE("penthouse", 41, 19, 35, 20, 27),
    TOWER("tower", 31, 47, 31, 15, 21);

    private final ResourceLocation building;
    private final BlockPos size;
    private final BlockPos door;

    ResidenceDetails(String type, int x, int y, int z, int doorX, int doorZ) {
        building = ResourceLocation.fromNamespaceAndPath("monarchslegacy", "residence/" + type);
        size = new BlockPos(x, y, z);
        door = new BlockPos(doorX, 1, doorZ);
    }

    static ResidenceDetails forBuilding(ResourceLocation building) {
        for (var details : values()) {
            if (details.building.equals(building)) return details;
        }
        return null;
    }

    BlockPos size() { return size; }
    BlockPos door() { return door; }

    void furnish(CompoundTag template, HolderGetter<Block> blocks) {
        var cells = new Cells(template, blocks);
        switch (this) {
            case STUDIO -> {
                clear(cells, 15, 16);
                clear(cells, 15, 17);
                // Pantry workspace and a storage slot beside the entry cabinet.
                add(cells, 11, 1, 18, Blocks.BARREL);
                add(cells, 16, 1, 8, Blocks.SMOKER);
            }
            case OFFICETEL -> {
                for (int z = 11; z <= 13; z++) move(cells, 11, z, 10, z);
                move(cells, 11, 14, 11, 10);
                // Separate a loft study point from the ground-floor wet room.
                add(cells, 8, 1, 14, Blocks.BARREL);
                add(cells, 14, 5, 8, Blocks.LECTERN);
                add(cells, 18, 1, 6, Blocks.CRAFTING_TABLE);
            }
            case APARTMENT -> {
                move(cells, 17, 19, 17, 20);
                add(cells, 23, 1, 13, Blocks.BARREL);
                add(cells, 22, 1, 13, Blocks.CRAFTING_TABLE);
                add(cells, 23, 1, 16, Blocks.GREEN_CARPET);
            }
            case HANOK -> {
                // Both parts of the low bed sit on the raised back gallery.
                BlockState foot = Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
                add(cells, 10, 2, 6, foot.setValue(BedBlock.PART, BedPart.FOOT));
                add(cells, 10, 2, 5, foot.setValue(BedBlock.PART, BedPart.HEAD));
                add(cells, 11, 2, 5, Blocks.BARREL);
                add(cells, 17, 1, 18, Blocks.LANTERN);
            }
            case VILLA -> {
                for (int z = 15; z <= 17; z++) {
                    for (int x = 20; x <= 25; x++) move(cells, x, z, x, z - 2);
                }
                add(cells, 16, 1, 12, Blocks.BARREL);
                add(cells, 37, 6, 11, Blocks.LANTERN);
                add(cells, 25, 1, 4, Blocks.DARK_OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.NORTH));
            }
            case PENTHOUSE -> {
                add(cells, 28, 1, 23, Blocks.BOOKSHELF);
                add(cells, 29, 1, 23, Blocks.LANTERN);
                add(cells, 17, 1, 23, Blocks.BLUE_CARPET);
            }
            case TOWER -> {
                move(cells, 16, 17, 17, 18);
                add(cells, 18, 1, 20, Blocks.BARREL);
                // Color and light mark the way off the stairwell at each landing.
                Block[] markers = {Blocks.YELLOW_CARPET, Blocks.GRAY_CARPET, Blocks.RED_CARPET,
                    Blocks.ORANGE_CARPET, Blocks.PURPLE_CARPET, Blocks.CYAN_CARPET, Blocks.WHITE_CARPET};
                for (int floor = 0; floor < markers.length; floor++) {
                    int y = 6 + 5 * floor;
                    add(cells, 20, y, 9, markers[floor]);
                    add(cells, 20, y + 1, 5, Blocks.LANTERN);
                }
            }
        }
    }

    private static void clear(Cells cells, int x, int z) {
        for (int y = 1; y <= 2; y++) cells.put(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
    }

    private static void move(Cells cells, int fromX, int fromZ, int toX, int toZ) {
        var from = new BlockPos(fromX, 1, fromZ);
        var to = new BlockPos(toX, 1, toZ);
        if (!cells.at(to).isAir() || !cells.at(to.above()).isAir() || cells.at(to.below()).isAir()) return;
        for (int y = 0; y < 2; y++) {
            BlockState state = cells.at(from.above(y));
            if (!state.isAir()) {
                cells.put(to.above(y), state);
                cells.put(from.above(y), Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void add(Cells cells, int x, int y, int z, Block block) {
        add(cells, x, y, z, block.defaultBlockState());
    }

    private static void add(Cells cells, int x, int y, int z, BlockState state) {
        var pos = new BlockPos(x, y, z);
        if (cells.at(pos).isAir() && !cells.at(pos.below()).isAir()) cells.put(pos, state);
    }
}
