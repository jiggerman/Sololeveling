package local.shadowrelease.mixin;

import com.monarchslegacy.core.quest.QuestDefinition;
import com.monarchslegacy.core.quest.QuestInstance;
import com.monarchslegacy.core.quest.district.*;
import com.monarchslegacy.core.shadow.Shadows;
import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.network.payload.DistrictBoardPayload.Target;
import com.monarchslegacy.worldgen.city.DistrictKind;
import java.util.Optional;
import local.shadowrelease.CourierReturn;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DistrictQuestService.class, remap = false)
public abstract class CourierReturnMixin {
    @Shadow
    private static Optional<HunterEntity> nearest(ServerPlayer player, String to, Optional<DistrictKind> district) {
        throw new AssertionError();
    }

    @Unique
    private static Optional<HunterEntity> shadowrelease$giver(ServerLevel level, DistrictLedger ledger, QuestInstance quest) {
        var entity = ledger.giver(quest.quest().location().getPath()).map(g -> level.getEntity(g.entity())).orElse(null);
        return entity instanceof HunterEntity npc && npc.isAlive() && npc.identity().isPresent() && !Shadows.isShadow(npc)
            ? Optional.of(npc) : Optional.empty();
    }

    @Inject(method = "isPerson", at = @At("RETURN"), cancellable = true)
    private static void shadowrelease$courierTalk(DistrictLedger ledger, QuestInstance quest, QuestDefinition definition,
            int step, DistrictObjective.Person person, HunterEntity npc, CallbackInfoReturnable<Boolean> result) {
        if (!CourierReturn.applies(quest, definition, step) || !(npc.level() instanceof ServerLevel level)) return;
        var giver = shadowrelease$giver(level, ledger, quest);
        result.setReturnValue(CourierReturn.accepts(giver.map(HunterEntity::getUUID), npc.getUUID(),
            giver.isEmpty() && DistrictQuestService.matches(npc, CourierReturn.COURIER, CourierReturn.DISTRICT)));
    }

    @Inject(method = "target", at = @At("RETURN"), cancellable = true)
    private static void shadowrelease$courierTarget(ServerPlayer player, DistrictLedger ledger, QuestInstance quest,
            QuestDefinition definition, CallbackInfoReturnable<Optional<Target>> result) {
        var target = result.getReturnValue();
        if (target.isEmpty() || !CourierReturn.applies(quest, definition, DistrictRules.current(quest, definition))) return;
        var giver = shadowrelease$giver(player.serverLevel(), ledger, quest);
        Optional<HunterEntity> courier = giver.isPresent() ? Optional.empty()
            : nearest(player, CourierReturn.COURIER, CourierReturn.DISTRICT);
        result.setReturnValue(Optional.of(CourierReturn.locate(target.get(),
            giver.map(HunterEntity::blockPosition), courier.map(HunterEntity::blockPosition))));
    }
}
