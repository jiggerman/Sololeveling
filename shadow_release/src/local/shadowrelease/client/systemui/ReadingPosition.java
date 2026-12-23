package local.shadowrelease.client.systemui;

import java.util.List;

public record ReadingPosition<T>(T entry, int line) {
    public static <T> int restore(List<ReadingPosition<T>> positions, ReadingPosition<T> anchor, int fallback) {
        if (anchor == null) return fallback;
        int last = -1;
        for (int i = 0; i < positions.size(); i++) {
            var line = positions.get(i);
            if (line.entry() != anchor.entry()) continue;
            last = i;
            if (line.line() >= anchor.line()) return i;
        }
        return last >= 0 ? last : fallback;
    }
}
