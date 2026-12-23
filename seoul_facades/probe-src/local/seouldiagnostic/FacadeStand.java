package local.seouldiagnostic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Four disposable 21-by-14 sections with identical openings and corners. */
final class FacadeStand {
    private record Recipe(String field, String base, String belt, String frame, String glass) {}

    private static final Recipe[] RECIPES = {
        new Recipe("urbanforma_neo:3007", "monarchslegacy:campus_granite",
            "chipped:smooth_light_gray_concrete", "urbanforma_neo:4017", "connectedglass:borderless_glass_light_blue"),
        new Recipe("urbanforma_neo:5008", "monarchslegacy:campus_granite_dark",
            "chipped:grid_black_concrete", "urbanforma_neo:5039", "connectedglass:borderless_glass_cyan"),
        new Recipe("chipped:small_bricks_bricks", "monarchslegacy:campus_brick_dark",
            "chipped:vertical_cut_bricks", "urbanforma_neo:3007", "connectedglass:clear_glass"),
        new Recipe("urbanforma_neo:5008", "urbanforma_neo:3056",
            "chipped:smooth_gray_concrete", "urbanforma_neo:11558", "connectedglass:borderless_glass_gray")
    };

    private FacadeStand() {}

    static void build(ServerLevel level) {
        for (int i = 0; i < RECIPES.length; i++) {
            int x = 10_000 + i * 48;
            section(level, RECIPES[i], x, 250, 10_000);
        }
        System.out.println("SEOUL_FACADE_STAND sections=4 width=21 height=14");
    }

    private static void section(ServerLevel level, Recipe r, int x, int y, int z) {
        BlockState field = state(r.field);
        BlockState base = state(r.base);
        BlockState belt = state(r.belt);
        BlockState frame = state(r.frame);
        BlockState glass = state(r.glass);
        BlockState ground = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState slab = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState();
        for (int u = -5; u < 26; u++) {
            for (int v = -7; v < 11; v++) set(level, x + u, y - 1, z + v, ground);
        }
        for (int row = 0; row < 14; row++) {
            for (int u = 0; u < 21; u++) {
                int span = u % 7;
                BlockState surface = material(row, span, field, base, belt, frame, glass);
                set(level, x + u, y + row, z, surface);
                if (row == 0 || row == 4 || row == 8 || row == 12) {
                    for (int v = 1; v < 8; v++) set(level, x + u, y + row, z + v, ground);
                }
                if (row == 4) set(level, x + u, y + row, z - 1, slab);
            }
            for (int v = 1; v < 9; v++) {
                set(level, x + 20, y + row, z + v, material(row, v % 7, field, base, belt, frame, glass));
            }
        }
        var door = Blocks.DARK_OAK_DOOR.defaultBlockState();
        set(level, x + 10, y + 1, z, door);
        set(level, x + 10, y + 2, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int u : new int[]{3, 10, 17}) {
            for (int h : new int[]{3, 7, 11}) set(level, x + u, y + h, z + 4, Blocks.LANTERN.defaultBlockState());
            set(level, x + u, y + 1, z + 3, Blocks.SPRUCE_FENCE.defaultBlockState());
            set(level, x + u, y + 2, z + 3, Blocks.BROWN_CARPET.defaultBlockState());
        }
    }

    private static BlockState material(int row, int span, BlockState field, BlockState base,
                                       BlockState belt, BlockState frame, BlockState glass) {
        if (row == 0) return base;
        if (row % 4 == 0 || row == 13) return belt;
        if (span == 0 || span == 6) return frame;
        if (span == 1 || span == 5 || row % 4 == 3 && row > 4) return field;
        return glass;
    }

    private static BlockState state(String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        return block.defaultBlockState();
    }

    private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_CLIENTS);
    }
}
