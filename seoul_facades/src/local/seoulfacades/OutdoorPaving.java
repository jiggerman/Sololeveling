package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class OutdoorPaving {
    private OutdoorPaving() {}

    static StreetPaving.Walk palette(String quarter) {
        return switch (quarter.split("#", 2)[0]) {
            case "hospital" -> StreetPaving.Walk.HOSPITAL;
            case "association" -> StreetPaving.Walk.BUSINESS;
            default -> StreetPaving.quarter(quarter);
        };
    }

    static boolean stonePaving(BlockState source) {
        return source.is(Blocks.POLISHED_ANDESITE) || source.is(Blocks.SMOOTH_STONE)
            || source.is(Blocks.POLISHED_GRANITE) || source.is(Blocks.POLISHED_DIORITE)
            || source.is(Blocks.ANDESITE) || source.is(Blocks.STONE_BRICKS) || source.is(Blocks.BRICKS);
    }

    static boolean square(Sample sample, BlockState source) {
        return sample.kind() == SurfaceKind.PLAZA && stonePaving(source);
    }

    static boolean openGround(CityLayout layout, String islet, int x, int y, int z,
                              List<SeoulQuarters.Placed> buildings) {
        Sample sample = layout.sample(x, z);
        if (sample.kind() != SurfaceKind.FILLER || !islet.equals(sample.fillerId()) || sample.y() != y) return false;
        for (var building : buildings) {
            if (x >= building.x() - 1 && x <= building.x() + building.sizeX()
                    && z >= building.z() - 1 && z <= building.z() + building.sizeZ()) return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (layout.sample(x + side.getStepX(), z + side.getStepZ()).kind() == SurfaceKind.PARCEL) return false;
        }
        return true;
    }

    static boolean associationPath(String parcel, Canvas canvas, int u, int h, int v, BlockState source) {
        if (!SeoulKeys.ASSOCIATION_PLAZA.equals(parcel) || h != 0 || !source.is(Blocks.POLISHED_ANDESITE)) return false;
        // GARDEN draws a three-cell-wide cross in the public plaza. Leave the granite inlay and occupied cells.
        if (Math.abs(u - canvas.width / 2) > 1 && Math.abs(v - canvas.depth / 2) > 1) return false;
        BlockState above = canvas.get(u, 1, v);
        return above == null || above.isAir();
    }
}
