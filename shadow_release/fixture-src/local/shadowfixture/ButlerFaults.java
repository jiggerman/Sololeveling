package local.shadowfixture;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/** Fixture-only controls for failures that are otherwise dependent on timing or the transport. */
public final class ButlerFaults {
    private static Long hiddenChunk;
    private static final String FAIL_PAYOUT = "shadow_fixture_fail_next_payout";

    private ButlerFaults() {}

    public static void hide(BlockPos position) {
        hiddenChunk = position == null ? null : ChunkPos.asLong(position.getX() >> 4, position.getZ() >> 4);
    }

    public static boolean hidden(int x, int z) {
        return hiddenChunk != null && hiddenChunk == ChunkPos.asLong(x, z);
    }

    public static void failNextPayout(ServerPlayer player) {
        player.getPersistentData().putBoolean(FAIL_PAYOUT, true);
    }

    public static boolean consumePayoutFailure(ServerPlayer player) {
        if (!player.getPersistentData().getBoolean(FAIL_PAYOUT)) return false;
        player.getPersistentData().remove(FAIL_PAYOUT);
        return true;
    }
}
