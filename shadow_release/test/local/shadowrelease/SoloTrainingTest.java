package local.shadowrelease;

import com.monarchslegacy.core.quest.*;
import java.util.List;
import java.util.OptionalLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import static local.shadowrelease.Check.require;

final class SoloTrainingTest {
    private static void runDistance() {
        var registry = ResourceKey.<QuestDefinition>createRegistryKey(ResourceLocation.parse("test:quests"));
        var key = ResourceKey.create(registry, ResourceLocation.parse("monarchslegacy:strength_training"));
        var def = new QuestDefinition("test", java.util.Optional.empty(), QuestCategory.DAILY, 1, 0,
            List.of(new QuestObjective.Jump(100, "squats"), new QuestObjective.Run(10000, "run")),
            List.of(), List.of());
        var start = QuestInstance.start(key, 25, 1000, 90000, List.of(10L, 0L));
        var first = SoloTraining.track(start, def, new long[]{11, 1}, 1);
        require(first.progressAt(0) == 1 && first.progressAt(1) == 2);
        require(SoloTraining.track(first, def, new long[]{11, 1}, 1).equals(first));
        require(SoloTraining.track(first, def, new long[]{-1, -1}, 1).equals(first));
        var almost = SoloTraining.track(first, def, new long[]{110, 4999}, 1);
        require(almost.progressAt(1) == 9998 && !almost.isComplete(def));
        var done = SoloTraining.track(almost, def, new long[]{110, 5000}, 1);
        require(done.progressAt(1) == 10000 && done.isComplete(def));
        require(SoloTraining.track(done, def, new long[]{110, 5010}, 1).equals(done));
        var existing = QuestRules.track(start, def, new long[]{10, 2301}, 1);
        require(SoloTraining.track(existing, def, new long[]{10, 2302}, 1).progressAt(1) == 2303);
        var other = QuestInstance.start(ResourceKey.create(registry, ResourceLocation.parse("test:other")),
            25, 1000, 90000, List.of(10L, 500L));
        require(SoloTraining.track(other, def, new long[]{10, 501}, 1).progressAt(1) == 1);
        System.out.println("PASS: daily run 5000 m -> 10000 m, existing credit and unrelated counters");
    }

    static void run() {
        runDistance();
        var id = ResourceKey.<QuestDefinition>createRegistryKey(ResourceLocation.parse("test:quests"));
        var key = ResourceKey.create(id, ResourceLocation.parse("test:training"));
        var data = new CompoundTag();
        var empty = new QuestRules.Plan(List.of(), OptionalLong.empty());
        var log = QuestLog.EMPTY;
        require(SoloTraining.plan(empty, log, k -> null, data, 100, 25, false).isEmpty());
        require(SoloTraining.plan(empty, log, k -> null, data, 100, 25, true).dailyDay().orElseThrow() == 25);
        long end = SoloTraining.start(data, 100, 1000);
        require(end == 3601000);
        var q = new QuestInstance(key, 25, 1000, end, List.of(42L), List.of(10L), 1);
        var active = log.with(q).withDailyDay(25);
        var failure = new QuestRules.Closing(q, QuestRecord.Outcome.FAILED);
        var midnight = new QuestRules.Plan(List.of(failure), OptionalLong.of(26));
        var saved = data.copy();
        var projected = SoloTraining.project(q, saved, 120, 900000000);
        require(projected.remainingMillis(900000000) == 3599000);
        require(projected.progressAt(0) == 42 && projected.baselineAt(0) == 10 && projected.warned() == 1);
        require(SoloTraining.plan(midnight, active, k -> QuestCategory.DAILY, saved, 72099, 26, true).isEmpty());
        var late = SoloTraining.plan(empty, active, k -> QuestCategory.DAILY, saved, 72100, 25, true);
        require(late.closings().equals(List.of(failure)) && late.dailyDay().isEmpty());
        var done = log.withDailyDay(25);
        require(SoloTraining.plan(empty, done, k -> null, saved, 72099, 26, true).isEmpty());
        require(SoloTraining.plan(empty, done, k -> null, saved, 72100, 25, true).dailyDay().isPresent());
        require(SoloTraining.plan(empty, active, k -> QuestCategory.PENALTY, saved, 73000, 25, true).isEmpty());
        require(SoloTraining.plan(midnight, active, k -> null, saved, 73000, 25, true).closings().equals(List.of(failure)));
        require(SoloTraining.plan(midnight, active, k -> QuestCategory.DAILY, new CompoundTag(), 80000, 26, true).isEmpty());
        require(SoloTraining.plan(empty, done, k -> null, new CompoundTag(), 80000, 25, true).isEmpty());
        System.out.println("PASS: solo training awakening, migration, reload, midnight, penalty, 72000 ticks");
    }
}
