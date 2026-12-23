package local.seoulvisualprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class FrameTiming {
    private final long interval;
    private final ArrayList<Long> frames = new ArrayList<>();
    private long start;
    private long previous;

    FrameTiming(int seconds) {
        interval = 1_000_000_000L * seconds;
    }

    boolean complete(Runnable onStart) {
        if (interval == 0) return true;
        if (start == 0) {
            start = System.nanoTime();
            onStart.run();
        }
        return System.nanoTime() - start >= interval;
    }

    void frame() {
        if (start == 0) return;
        long now = System.nanoTime();
        if (previous != 0 && now - start <= interval) frames.add(now - previous);
        previous = now;
    }

    void report(String scene) {
        if (interval == 0 || frames.isEmpty()) return;
        Collections.sort(frames);
        var runtime = Runtime.getRuntime();
        System.out.printf(Locale.ROOT, "VISUAL_TIMING %s seconds=%.0f frames=%d median_fps=%.1f p95_ms=%.2f max_ms=%.2f heap_mib=%d%n",
            scene, interval / 1e9, frames.size(), 1e9 / frames.get(frames.size() / 2),
            frames.get((int) Math.ceil(frames.size() * .95) - 1) / 1e6,
            frames.getLast() / 1e6, (runtime.totalMemory() - runtime.freeMemory()) >> 20);
        frames.clear();
        start = 0;
        previous = 0;
    }
}
