package local.shadowrelease.client.systemui;

import com.monarchslegacy.core.stat.StatPreview;
import com.monarchslegacy.core.stat.StatType;

public enum StatAvailability {
    AVAILABLE, FIXED, UNMEASURED, NEEDS_CLASS, CAPPED, NO_POINTS, INSUFFICIENT;

    public static StatAvailability of(StatType stat, StatPreview.Preview preview,
                                      boolean earnsExperience, boolean measured, int points) {
        if (!stat.acceptsPoints()) return FIXED;
        if (!earnsExperience) return measured ? NEEDS_CLASS : UNMEASURED;
        if (preview.capped()) return CAPPED;
        if (points <= 0) return NO_POINTS;
        return points < preview.nextCost() ? INSUFFICIENT : AVAILABLE;
    }
}
