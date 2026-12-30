package local.shadowfixture;

import com.monarchslegacy.block.SGBlocks;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;

/** Block-based walking check. Doors may be opened and straight stairs may be stepped onto. */
final class HousingRouteCheck {
    private HousingRouteCheck() {}

    static void verify(ServerLevel level, BlockPos origin, ResidenceTier tier) {
        var start = tier.door().orElseThrow().north(3);
        var size = tier.size().orElseThrow();
        var walked = walk(level, origin, start, size);
        require(walked.contains(tier.door().orElseThrow().south()), "no route through entrance");
        require(walked.contains(start.east().north()), "no route to the butler post");
        boolean bed = false;
        boolean storage = false;
        for (var sample : BlockPos.betweenClosed(BlockPos.ZERO, size.offset(-1, -1, -1))) {
            var state = level.getBlockState(origin.offset(sample));
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (state.getBlock() instanceof BedBlock || id.equals("home_double_bed") || id.equals("home_futon")
                || id.equals("home_single_bed")) bed |= adjacent(walked, sample);
            if (state.is(SGBlocks.DELIVERY_CHEST.get())) storage |= adjacent(walked, sample);
        }
        int max = walked.stream().mapToInt(BlockPos::getY).max().orElseThrow();
        require(bed, "no walking route to a bed from " + start + " at " + size + ", peak " + max);
        require(storage, "no walking route to the delivery chest from " + start + " at " + size);
        if (size.getY() == 47) require(max >= 36, "tower stair stops at y=" + max);
        System.out.println("SHADOW_HOUSING_WALK " + size.toShortString() + " visited=" + walked.size() + " highestY=" + max);
    }

    static void verifyExtension(ServerLevel level, ResidenceData.Home home, ResourceLocation extension) {
        var plot = HousingService.plot(level.registryAccess(), home).orElseThrow();
        var site = home.site(extension).orElseThrow();
        var size = HousingService.extension(level.registryAccess(), extension).orElseThrow();
        var base = HousingRules.centre(home.slot()).offset(-plot.radius(), -1, -plot.radius());
        var arrival = HousingService.arrival(home).subtract(base);
        int diameter = 2 * plot.radius() + 1;
        var walked = walk(level, base, arrival, new BlockPos(diameter, 8, diameter));
        int x = site.x() + plot.radius();
        int z = site.z() + plot.radius();
        long inside = walked.stream().filter(p -> p.getX() >= x + 3 && p.getX() < x + size.width() - 3
            && p.getZ() >= z + 3 && p.getZ() < z + size.depth() - 3).count();
        require(inside >= 10, "route from the home to " + extension + " only reaches " + inside + " positions");
        System.out.println("SHADOW_HOUSING_EXTENSION_WALK " + home.tier() + " " + extension + " visited=" + inside);
    }

    private static Set<BlockPos> walk(ServerLevel level, BlockPos origin, BlockPos start, BlockPos size) {
        var walked = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        require(walkable(level, origin.offset(start)), "arrival blocked at " + start);
        pending.add(start);
        walked.add(start);
        while (!pending.isEmpty()) {
            var point = pending.remove();
            for (var dir : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    var next = point.relative(dir).offset(0, dy, 0);
                    if (!inside(next, size) || walked.contains(next) || !walkable(level, origin.offset(next))) continue;
                    if (dy > 0 && !clear(level, origin.offset(point).above(2))) continue;
                    walked.add(next);
                    pending.add(next);
                }
            }
        }
        return walked;
    }

    private static boolean adjacent(Set<BlockPos> walked, BlockPos point) {
        for (var dir : Direction.Plane.HORIZONTAL) {
            if (walked.contains(point.relative(dir))) return true;
        }
        return false;
    }

    private static boolean inside(BlockPos p, BlockPos size) {
        return p.getX() >= 0 && p.getX() < size.getX() && p.getY() > 0 && p.getY() < size.getY()
            && p.getZ() >= 0 && p.getZ() < size.getZ();
    }

    private static boolean walkable(ServerLevel level, BlockPos position) {
        var state = level.getBlockState(position);
        if (!state.getFluidState().isEmpty() || !clear(level, position.above())) return false;
        boolean steps = state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM;
        var support = level.getBlockState(position.below()).getCollisionShape(level, position.below());
        return steps || clear(level, position) && !support.isEmpty() && support.max(Direction.Axis.Y) <= 1;
    }

    private static boolean clear(ServerLevel level, BlockPos position) {
        var state = level.getBlockState(position);
        var shape = state.getCollisionShape(level, position);
        return state.getBlock() instanceof DoorBlock || shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.125;
    }

    private static void require(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }
}
