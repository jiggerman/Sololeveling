package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.net.StreetNet;
import com.monarchslegacy.worldgen.city.net.StreetStyle;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.List;
import java.util.function.BiFunction;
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

    static boolean streetGround(StreetStyle style, Sample sample, BlockState source) {
        return switch (sample.kind()) {
            case SIDEWALK, CURB, QUAY, PLAZA -> stonePaving(source) || source == style.sidewalk()
                || source == style.sidewalkB() || source == style.curb();
            case ROAD -> pedestrianRoad(sample) && (source == style.path() || source == style.cobble());
            case BRIDGE -> sample.edge() != null && sample.edge().kind().drivable()
                && Math.abs(sample.offset()) > sample.edge().kind().width / 2.0 && source == style.sidewalk();
            default -> false;
        };
    }

    private static boolean pedestrianRoad(Sample sample) {
        var edge = sample.edge();
        return edge != null && !edge.tunnel()
            && (edge.kind() == StreetNet.Kind.ALLEY || edge.kind() == StreetNet.Kind.FOOTPATH);
    }

    static StreetPaving.Material material(BiFunction<Integer, Integer, Sample> samples, Sample cell,
                                           int x, int z, StreetPaving.Walk walk) {
        boolean roadBorder = false;
        for (var side : Direction.Plane.HORIZONTAL) {
            Sample other = samples.apply(x + side.getStepX(), z + side.getStepZ());
            if (cell.kind() == SurfaceKind.QUAY && other.kind() == SurfaceKind.WATER) {
                return StreetPaving.Material.QUAY_EDGE;
            }
            if (other.y() == cell.y() && carriageway(other)) roadBorder = true;
        }
        if (roadBorder && cell.kind() != SurfaceKind.QUAY) return StreetPaving.Material.CURB;
        return StreetPaving.pedestrianMaterial(walk);
    }

    private static boolean carriageway(Sample cell) {
        var edge = cell.edge();
        if (cell.kind() == SurfaceKind.ROAD && edge == null) return true;
        if (edge == null || !edge.kind().drivable() || edge.tunnel()) return false;
        return cell.kind() == SurfaceKind.ROAD
            || cell.kind() == SurfaceKind.BRIDGE && Math.abs(cell.offset()) <= edge.kind().width / 2.0;
    }

    static boolean openGround(CityLayout layout, String islet, int x, int y, int z,
                              List<SeoulQuarters.Placed> buildings) {
        Sample sample = layout.sample(x, z);
        if (sample.kind() != SurfaceKind.FILLER || !islet.equals(sample.fillerId()) || sample.y() != y) return false;
        for (var building : buildings) {
            if (inside(building, x, z)
                    || inside(building, x - building.front().getStepX(), z - building.front().getStepZ())) return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (layout.sample(x + side.getStepX(), z + side.getStepZ()).kind() == SurfaceKind.PARCEL) return false;
        }
        return true;
    }

    private static boolean inside(SeoulQuarters.Placed building, int x, int z) {
        return x >= building.x() && x < building.x() + building.sizeX()
            && z >= building.z() && z < building.z() + building.sizeZ();
    }

    static boolean associationPath(String parcel, Canvas canvas, int u, int h, int v, BlockState source) {
        if (!SeoulKeys.ASSOCIATION_PLAZA.equals(parcel) || h != 0 || !source.is(Blocks.POLISHED_ANDESITE)) return false;
        // GARDEN draws a three-cell-wide cross in the public plaza. Leave the granite inlay and occupied cells.
        if (Math.abs(u - canvas.width / 2) > 1 && Math.abs(v - canvas.depth / 2) > 1) return false;
        BlockState above = canvas.get(u, 1, v);
        return above == null || above.isAir();
    }
}
