package local.shadowrelease;

import local.shadowrelease.DungeonWaves.Wave;
import java.util.function.IntFunction;

final class DungeonWavesTest {
    private static final Wave OFF = new Wave(0, 0, 0, 0, 0);

    static void run() {
        range("trial", DungeonWaves::trial, 0, 4, OFF);
        range("trial", DungeonWaves::trial, 5, 59, new Wave(4, 1, 360, 12, 0));
        range("trial", DungeonWaves::trial, 60, 119, new Wave(5, 1, 320, 16, 0));
        range("trial", DungeonWaves::trial, 120, 179, new Wave(7, 2, 300, 20, 0));
        range("trial", DungeonWaves::trial, 180, 299, new Wave(8, 2, 280, 24, 0));
        range("trial", DungeonWaves::trial, 300, 359, new Wave(10, 3, 240, 28, 0));
        range("trial", DungeonWaves::trial, 360, 399, new Wave(11, 3, 240, 30, 0));
        range("trial", DungeonWaves::trial, 400, 420, OFF);

        range("penalty", DungeonWaves::penalty, 0, 7, OFF);
        range("penalty", DungeonWaves::penalty, 8, 119, new Wave(2, 0, 400, 6, 0));
        range("penalty", DungeonWaves::penalty, 120, 239, new Wave(3, 0, 360, 8, 0));
        range("penalty", DungeonWaves::penalty, 240, 359, new Wave(3, 0, 340, 9, 0));
        range("penalty", DungeonWaves::penalty, 360, 479, new Wave(4, 0, 320, 10, 0));
        range("penalty", DungeonWaves::penalty, 480, 599, new Wave(5, 0, 300, 12, 0));
        range("penalty", DungeonWaves::penalty, 600, 601, OFF);

        for (int floor = 1; floor <= 100; floor++) {
            Wave expected = switch (floor) {
                case 1, 50, 75, 90, 100 -> OFF;
                default -> switch (floor / 10) {
                    case 0 -> new Wave(2, 0, 80, 8, 5);
                    case 1 -> new Wave(3, 0, 80, 10, 8);
                    case 2 -> new Wave(3, 0, 70, 12, 10);
                    case 3 -> new Wave(4, 0, 70, 14, 12);
                    case 4 -> new Wave(4, 0, 60, 16, 15);
                    case 5 -> new Wave(5, 0, 60, 18, 18);
                    case 6 -> new Wave(5, 0, 60, 20, 20);
                    case 7, 8 -> floor < 75 ? new Wave(6, 0, 60, 22, 22) : new Wave(6, 0, 50, 23, 25);
                    case 9 -> new Wave(7, 0, 50, 25, 30);
                    default -> throw new AssertionError(floor);
                };
            };
            range("castle", DungeonWaves::castle, floor, floor, expected);
        }
        for (int invalid : new int[]{Integer.MIN_VALUE, -1, Integer.MAX_VALUE}) {
            if (!DungeonWaves.castle(invalid).equals(OFF) || !DungeonWaves.trial(invalid).equals(OFF)
                    || !DungeonWaves.penalty(invalid).equals(OFF)) throw new AssertionError(invalid);
        }
        range("castle", DungeonWaves::castle, 101, 102, OFF);
        System.out.println("PASS: solo wave stages, special floors and remaining capacity");
    }

    private static void range(String name, IntFunction<Wave> rules, int first, int last, Wave expected) {
        for (int i = first; i <= last; i++) {
            Wave wave = rules.apply(i);
            if (!expected.equals(wave)) throw new AssertionError(name + " " + i + ": " + wave);
            for (int alive = -1; alive <= expected.maxAlive() + 1; alive++) {
                int free = alive < 0 ? 0 : Math.max(0, expected.maxAlive() - alive);
                if (wave.allowed(alive) != Math.min(expected.count(), free))
                    throw new AssertionError(name + " " + i + " alive=" + alive);
            }
        }
    }
}
