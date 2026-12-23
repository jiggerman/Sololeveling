package local.shadowrelease;

import com.monarchslegacy.core.quest.*;
import java.util.ArrayList;
import java.util.OptionalLong;
import java.util.function.Function;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;

public final class SoloTraining {
    public static final long PERIOD = 3L * 24000;
    private static final String END = "shadowrelease_training_end_tick";

    private SoloTraining() {}

    public static long start(CompoundTag data, long tick, long now) {
        data.putLong(END, tick + PERIOD);
        return now + PERIOD * 50;
    }

    // The client expects an epoch timestamp. Never feed it back into the tick clock.
    public static QuestInstance project(QuestInstance q, CompoundTag data, long tick, long now) {
        long left = Math.clamp(data.getLong(END) - tick, 0L, PERIOD);
        long deadline = now + left * 50;
        if (Math.abs(q.deadline() - deadline) < 200 && left != 0) return q;
        return new QuestInstance(q.quest(), q.day(), q.assignedAt(), deadline,
                q.progress(), q.baseline(), q.warned());
    }

    public static QuestRules.Plan plan(QuestRules.Plan original, QuestLog log,
            Function<ResourceKey<QuestDefinition>, QuestCategory> category,
            CompoundTag data, long tick, long today, boolean awake) {
        var close = new ArrayList<QuestRules.Closing>();
        for (var c : original.closings()) {
            if (category.apply(c.instance().quest()) != QuestCategory.DAILY) close.add(c);
        }
        boolean active = false;
        boolean blocked = !awake;
        for (var q : log.active()) {
            var kind = category.apply(q.quest());
            if (kind == QuestCategory.PENALTY) blocked = true;
            if (kind != QuestCategory.DAILY) continue;
            active = true;
            // Adopt an existing training with its counters intact, even after midnight.
            if (!data.contains(END)) data.putLong(END, tick + PERIOD);
            if (tick >= data.getLong(END)) close.add(new QuestRules.Closing(q, QuestRecord.Outcome.FAILED));
        }
        if (!active && !data.contains(END) && log.dailyDay() == today) {
            // Already completed under the old calendar. Avoid a second reward on upgrade.
            data.putLong(END, tick + PERIOD);
        }
        boolean due = !active && !blocked && tick >= data.getLong(END)
                && close.stream().noneMatch(QuestRules.Closing::penalize);
        return new QuestRules.Plan(java.util.List.copyOf(close),
                due ? OptionalLong.of(today) : OptionalLong.empty());
    }
}
