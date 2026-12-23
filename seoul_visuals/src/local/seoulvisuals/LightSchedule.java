package local.seoulvisuals;

import net.minecraft.core.BlockPos;

final class LightSchedule {
    private LightSchedule() {}

    static boolean lit(long time, long seed, BlockPos pos, boolean window) {
        long offset = phase(seed, pos);
        int now = (int) Math.floorMod(time, 24000L);
        if (window) {
            long start = 12800 + offset % 3800;
            long end = 20900 + offset % 1900;
            return now >= start && now < end;
        }
        return now >= 11900 + offset % 650 || now < 450 + offset % 470;
    }

    static int delay(long seed, BlockPos pos) {
        return 160 + (int) (phase(seed, pos) % 101);
    }

    private static long phase(long seed, BlockPos pos) {
        long value = seed ^ (pos.getX() * 341873128712L) ^ (pos.getZ() * 132897987541L) ^ (pos.getY() * 42317861L);
        value ^= value >>> 21;
        return (value ^ value >>> 35) & Long.MAX_VALUE;
    }
}
