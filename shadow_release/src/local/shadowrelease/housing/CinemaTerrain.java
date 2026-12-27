package local.shadowrelease.housing;

import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceExtensions;
import com.monarchslegacy.core.housing.ResidenceLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class CinemaTerrain {
    public static final int PLAN = 2;
    private static final int SURFACE = -1;
    private static final int SUBSOIL = -2;

    private CinemaTerrain() {}

    public static ResidenceLayout.Sink withSoil(ResidenceLayout.Sink sink, ResidenceLayout.Reader reader) {
        return (x, y, z, state) -> {
            if (y == SURFACE && reader.get(x, SUBSOIL, z).isAir()) {
                sink.set(x, SUBSOIL, z, Blocks.DIRT.defaultBlockState());
            }
            sink.set(x, y, z, state);
        };
    }

    public static ResidenceLayout.Reader extensionGround(ResidenceLayout.Reader reader) {
        return (x, y, z) -> {
            var state = reader.get(x, y, z);
            if (y == SUBSOIL && state.is(Blocks.DIRT) && ResidenceExtensions.isSlab(reader.get(x, SURFACE, z))) {
                return ResidenceLayout.GROUND;
            }
            return state;
        };
    }

    /** Refill the old footprint after the vendor clears an unchanged house during an upgrade. */
    public static void restore(ServerLevel level, ResidenceData.Home home, BlockPos corner, Vec3i size, int radius) {
        int surfaceY = HousingRules.FLOOR_Y + SURFACE;
        if (surfaceY < corner.getY() || surfaceY >= corner.getY() + size.getY()) return;
        var centre = HousingRules.centre(home.slot());
        var local = corner.subtract(centre);
        fill(level, centre, home.plan(), radius, local.getX(), local.getZ(), size.getX(), size.getZ(), false);
    }

    public static void supportExtension(ServerLevel level, ResidenceData.Home home, ResidenceExtension extension, int radius) {
        fill(level, HousingRules.centre(home.slot()), home.plan(), radius,
            extension.anchorX(), extension.anchorZ(), extension.width(), extension.depth(), false);
    }

    /** An upgrade can be placed beside a house with edits, beyond the ground prepared before placement. */
    public static void supportBuilding(ServerLevel level, ResidenceData.Home home, BlockPos origin, Vec3i size, int radius) {
        var centre = HousingRules.centre(home.slot());
        var local = origin.subtract(centre);
        fill(level, centre, home.plan(), radius, local.getX() - 2, local.getZ() - 2, size.getX() + 4, size.getZ() + 4, true);
    }

    private static void fill(ServerLevel level, BlockPos centre, int plan, int radius,
            int x0, int z0, int width, int depth, boolean supportStructure) {
        for (int z = Math.max(z0, -radius); z < z0 + depth && z <= radius; z++) {
            for (int x = Math.max(x0, -radius); x < x0 + width && x <= radius; x++) {
                var surface = centre.offset(x, SURFACE, z);
                var state = level.getBlockState(surface);
                if (state.isAir()) {
                    state = ResidenceLayout.ground(x, z, radius, plan);
                    level.setBlock(surface, state, Block.UPDATE_CLIENTS);
                }
                var under = surface.below();
                if ((supportStructure || ResidenceExtensions.isSlab(state)) && level.isEmptyBlock(under)) {
                    level.setBlock(under, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
