package local.seoulvisuals;

import com.monarchslegacy.core.travel.Destination;
import com.monarchslegacy.core.travel.TransitLines;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.seoul.SeoulBus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;

final class StopBoards {
    private StopBoards() {}

    static Map<Long, List<Board>> forLayout(CityLayout layout) {
        Map<String, SeoulBus.Stop> byId = new HashMap<>();
        List<Destination> stops = new ArrayList<>();
        for (var stop : SeoulBus.stops(layout)) {
            byId.put(stop.id(), stop);
            var position = new BlockPos(stop.x(), layout.sample(stop.x(), stop.z()).y() + 1, stop.z());
            stops.add(new Destination(stop.id(), "", Destination.Kind.STOP, position, stop.facing().toYRot(), false, ""));
        }
        List<Destination> assigned = TransitLines.busNet(layout.streets(), stops,
            destination -> SeoulBus.edgeOf(layout, byId.get(destination.id())));
        Map<String, List<Destination>> lines = new LinkedHashMap<>();
        for (var stop : assigned) {
            if (!stop.line().isBlank()) lines.computeIfAbsent(stop.line(), ignored -> new ArrayList<>()).add(stop);
        }

        Map<Long, List<Board>> result = new HashMap<>();
        for (var line : lines.entrySet()) {
            var members = line.getValue();
            if (members.size() < 2) continue;
            for (var stop : members) {
                var facing = byId.get(stop.id()).facing();
                BlockPos sign = stop.arrival().relative(facing.getOpposite()).above();
                var board = new Board(sign, facing, line.getKey(),
                    members.getFirst().arrival(), members.getLast().arrival(), stop.arrival());
                result.computeIfAbsent(ChunkPos.asLong(sign), ignored -> new ArrayList<>()).add(board);
            }
        }
        return result;
    }

    record Board(BlockPos pos, Direction facing, String number, BlockPos first, BlockPos last, BlockPos stop) {
        void place(DecorationWindow window) {
            if (!window.at(pos.above()).is(Blocks.SMOOTH_STONE_SLAB)) return;
            var state = Blocks.BIRCH_HANGING_SIGN.defaultBlockState()
                .setValue(CeilingHangingSignBlock.ROTATION, facing.get2DDataValue() * 4)
                .setValue(CeilingHangingSignBlock.ATTACHED, true);
            Component a = heading(stop, first);
            Component b = heading(stop, last);
            window.sign(state, pos, pos.above(),
                Component.translatable("sign.seoulvisuals.route", number), a, b);
        }
    }

    private static Component heading(BlockPos origin, BlockPos endpoint) {
        int dx = endpoint.getX() - origin.getX();
        int dz = endpoint.getZ() - origin.getZ();
        if (dx == 0 && dz == 0) return Component.translatable("sign.seoulvisuals.end");
        String side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
        int distance = (int) Math.round(Math.hypot(dx, dz));
        return Component.translatable("sign.seoulvisuals." + side, distance);
    }
}
