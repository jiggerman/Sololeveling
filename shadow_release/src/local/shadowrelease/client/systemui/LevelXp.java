package local.shadowrelease.client.systemui;

public final class LevelXp {
    private LevelXp() {}

    public static long remaining(long earned, long target) {
        return target <= 0 ? 0 : target - Math.clamp(earned, 0L, target);
    }

    public static boolean fits(int width, int progressWidth, int remainingWidth) {
        return progressWidth + 8 + remainingWidth <= width;
    }
}
