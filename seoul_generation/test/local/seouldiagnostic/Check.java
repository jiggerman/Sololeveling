package local.seouldiagnostic;

import java.util.HashSet;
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
        System.out.println("SEOUL_CHECK_PASS 8 boundaries, four chunks, 39/40 columns and different elevations");
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}
