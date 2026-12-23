package local.seoulvisuals;

import net.minecraft.core.BlockPos;

public final class Check {
    public static void main(String[] args) {
        int dusk = 0;
        int day = 0;
        int late = 0;
        for (int i = 0; i < 80; i++) {
            long seed = 170079L;
            BlockPos pos = new BlockPos(-1024 + i * 4, 78 + i % 3 * 4, 108);
            if (LightSchedule.lit(14200, seed, pos, true)) dusk++;
            if (LightSchedule.lit(6000, seed, pos, true)) day++;
            if (LightSchedule.lit(17000, seed, pos, true)) late++;
            if (LightSchedule.lit(14200, seed, pos, true) != LightSchedule.lit(38200, seed, pos, true)) {
                throw new AssertionError("Windows drift across days");
            }
            if (!LightSchedule.lit(22000, seed, pos, false) || LightSchedule.lit(6000, seed, pos, false)) {
                throw new AssertionError("Entrance hours");
            }
            int delay = LightSchedule.delay(seed, pos);
            if (delay < 160 || delay > 260) throw new AssertionError("Light tick delay");
        }
        if (dusk == 0 || dusk == 80 || day != 0 || late != 80) throw new AssertionError("Windows change in lockstep");
        System.out.printf("VISUAL_SCHEDULE_PASS dusk=%d/80 day=%d/80 late=%d/80%n", dusk, day, late);
    }
}
