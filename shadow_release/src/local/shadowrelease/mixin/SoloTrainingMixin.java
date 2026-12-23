package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.core.quest.*;
import java.util.function.Function;
import local.shadowrelease.SoloTraining;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = QuestService.class, remap = false)
public abstract class SoloTrainingMixin {
    @Redirect(method = {"track", "refreshStates"}, require = 2, at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/quest/QuestRules;track(Lcom/monarchslegacy/core/quest/QuestInstance;Lcom/monarchslegacy/core/quest/QuestDefinition;[JI)Lcom/monarchslegacy/core/quest/QuestInstance;"))
    private static QuestInstance shadowrelease$runDistance(QuestInstance quest, QuestDefinition definition,
            long[] counters, int level) {
        return SoloTraining.track(quest, definition, counters, level);
    }

    @Unique
    private static boolean shadowrelease$solo(ServerPlayer p) {
        return p.server.isSingleplayerOwner(p.getGameProfile()) && !p.server.isPublished();
    }

    @Unique
    private static CompoundTag shadowrelease$timer(ServerPlayer p) {
        var root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    @Redirect(method = "update", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/quest/QuestRules;plan(Lcom/monarchslegacy/core/quest/QuestLog;Ljava/util/function/Function;JLcom/monarchslegacy/core/quest/QuestClock;JZJ)Lcom/monarchslegacy/core/quest/QuestRules$Plan;"))
    private static QuestRules.Plan shadowrelease$training(QuestLog log,
            Function<ResourceKey<QuestDefinition>, QuestDefinition> definitions, long now,
            QuestClock clock, long session, boolean offline, long window, ServerPlayer p, long updateTime) {
        var original = QuestRules.plan(log, definitions, now, clock, session, offline, window);
        if (!shadowrelease$solo(p)) return original;
        return SoloTraining.plan(original, log, key -> {
            var def = definitions.apply(key);
            return def == null ? null : def.category();
        }, shadowrelease$timer(p), p.server.overworld().getGameTime(), clock.day(now),
                SGAttachments.progression(p).isAwakened());
    }

    @Redirect(method = "update", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/quest/QuestClock;end(J)J"))
    private static long shadowrelease$begin(QuestClock clock, long day, ServerPlayer p, long now) {
        return shadowrelease$solo(p)
                ? SoloTraining.start(shadowrelease$timer(p), p.server.overworld().getGameTime(), now)
                : clock.end(day);
    }

    @Shadow
    private static QuestInstance warn(ServerPlayer player, QuestInstance q, QuestDefinition d, long now) {
        throw new AssertionError();
    }

    @Redirect(method = "track", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/quest/QuestService;warn(Lnet/minecraft/server/level/ServerPlayer;Lcom/monarchslegacy/core/quest/QuestInstance;Lcom/monarchslegacy/core/quest/QuestDefinition;J)Lcom/monarchslegacy/core/quest/QuestInstance;"))
    private static QuestInstance shadowrelease$countdown(ServerPlayer p, QuestInstance q, QuestDefinition d, long now) {
        if (d.category() == QuestCategory.DAILY && shadowrelease$solo(p)) {
            q = SoloTraining.project(q, shadowrelease$timer(p), p.server.overworld().getGameTime(), now);
        }
        return warn(p, q, d, now);
    }

    @Redirect(method = "warn", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/quest/QuestRules;remind(Lcom/monarchslegacy/core/quest/QuestInstance;J[J)Lcom/monarchslegacy/core/quest/QuestRules$Reminder;"))
    private static QuestRules.Reminder shadowrelease$warnings(QuestInstance q, long now, long[] defaults,
            ServerPlayer p, QuestInstance tracked, QuestDefinition d, long time) {
        return QuestRules.remind(q, now, shadowrelease$solo(p) ? new long[]{900000L, 300000L} : defaults);
    }
}
