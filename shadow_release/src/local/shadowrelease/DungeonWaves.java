package local.shadowrelease;

/** Solo wave parameters only. The caller owns the encounter clock and spawn scheduling. */
public final class DungeonWaves {
    private static final Wave NONE = new Wave(0, 0, 0, 0, 0);

    private static final Stage[] TRIAL = new Stage[]{
        new Stage(5, 59, new Wave(4, 1, 360, 12, 0)),
        new Stage(60, 119, new Wave(5, 1, 320, 16, 0)),
        new Stage(120, 179, new Wave(7, 2, 300, 20, 0)),
        new Stage(180, 299, new Wave(8, 2, 280, 24, 0)),
        new Stage(300, 359, new Wave(10, 3, 240, 28, 0)),
        new Stage(360, 399, new Wave(11, 3, 240, 30, 0))
    };

    private static final Stage[] PENALTY = new Stage[]{
        new Stage(8, 119, new Wave(2, 0, 400, 6, 0)),
        new Stage(120, 239, new Wave(3, 0, 360, 8, 0)),
        new Stage(240, 359, new Wave(3, 0, 340, 9, 0)),
        new Stage(360, 479, new Wave(4, 0, 320, 10, 0)),
        new Stage(480, 599, new Wave(5, 0, 300, 12, 0))
    };

    private static final Stage[] CASTLE = new Stage[]{
        new Stage(2, 9, new Wave(2, 0, 80, 8, 5)),
        new Stage(10, 19, new Wave(3, 0, 80, 10, 8)),
        new Stage(20, 29, new Wave(3, 0, 70, 12, 10)),
        new Stage(30, 39, new Wave(4, 0, 70, 14, 12)),
        new Stage(40, 49, new Wave(4, 0, 60, 16, 15)),
        new Stage(51, 59, new Wave(5, 0, 60, 18, 18)),
        new Stage(60, 69, new Wave(5, 0, 60, 20, 20)),
        new Stage(70, 74, new Wave(6, 0, 60, 22, 22)),
        new Stage(76, 89, new Wave(6, 0, 50, 23, 25)),
        new Stage(91, 99, new Wave(7, 0, 50, 25, 30))
    };

    private DungeonWaves() {
    }

    public static Wave trial(int seconds) {
        return lookup(TRIAL, seconds);
    }

    public static Wave penalty(int seconds) {
        return lookup(PENALTY, seconds);
    }

    public static Wave castle(int floor) {
        return lookup(CASTLE, floor);
    }

    private static Wave lookup(Stage[] stages, int value) {
        for (Stage stage : stages) {
            if (value >= stage.first && value <= stage.last) {
                return stage.wave;
            }
        }
        return NONE;
    }

    private record Stage(int first, int last, Wave wave) {}

    /** Count includes mages. Zero elitePercent leaves periodic elites to the encounter logic. */
    public record Wave(int count, int mages, int intervalTicks, int maxAlive, int elitePercent) {
        public int allowed(int alive) {
            return alive < 0 || alive >= maxAlive ? 0 : Math.min(count, maxAlive - alive);
        }
    }
}
