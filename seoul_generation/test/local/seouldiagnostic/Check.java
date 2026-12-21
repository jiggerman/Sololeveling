package local.seouldiagnostic;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

public final class Check {
    public static void main(String[] args) {
        for (int boundary : new int[]{-512, -128, -16, 0, 16, 32, 128, 512}) {
            var candidates = new HashSet<BlockPos>();
            for (int x = boundary - 4; x < boundary + 4; x++) {
                for (int z = boundary - 2; z < boundary + 3; z++) {
                    var position = new BlockPos(x, 87, z);
                    var chunk = new ChunkPos(position);
                    require(chunk.getMinBlockX() + Math.floorMod(x, 16) == x, "X chunk");
                    require(chunk.getMinBlockZ() + Math.floorMod(z, 16) == z, "Z chunk");
                    candidates.add(position);
                }
            }
            var nonAdjacent = new BlockPos(boundary, 88, boundary);
            candidates.add(nonAdjacent);
            var patches = Sample.patches(candidates);
            require(patches.size() == 1, "touching four chunks");
            require(patches.getFirst().size() == 40, "40 columns at one Y");
            require(!patches.getFirst().contains(nonAdjacent), "different elevation");
            candidates.remove(new BlockPos(boundary - 4, 87, boundary - 2));
            require(Sample.patches(candidates).isEmpty(), "39 columns below threshold");
        }
        var area = Sample.surveyChunks(List.of(), List.of(new int[]{16, 0, -1, -1}));
        require(area.size() == 6 && area.contains(new ChunkPos(-1, -1)) && area.contains(new ChunkPos(1, 0)),
            "inclusive reversed rectangle across zero");
        var neighborhood = Sample.surveyChunks(List.of(new int[]{-1, 80, 16}), List.of());
        require(neighborhood.size() == 9 && neighborhood.contains(new ChunkPos(-2, 0)), "point and its neighbors");
        require(CameraCapture.nextStableTicks(39, false, 5, 5, true) == 0, "camera still moving");
        require(CameraCapture.nextStableTicks(39, true, 4, 5, true) == 0, "one section unfinished");
        require(CameraCapture.nextStableTicks(39, true, 5, 5, false) == 0, "render work pending");
        require(CameraCapture.nextStableTicks(39, true, 0, 0, true) == 0, "empty viewport sample");
        require(CameraCapture.nextStableTicks(39, true, 5, 5, true) == CameraCapture.READY_TICKS, "stable viewport");
        System.out.println("SEOUL_CHECK_PASS chunk boundaries, footprints, suspended ground and camera readiness");
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}
