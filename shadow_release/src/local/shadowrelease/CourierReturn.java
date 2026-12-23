package local.shadowrelease;

import com.monarchslegacy.core.quest.QuestDefinition;
import com.monarchslegacy.core.quest.QuestInstance;
import com.monarchslegacy.core.quest.district.DistrictObjective;
import com.monarchslegacy.network.payload.DistrictBoardPayload.Target;
import com.monarchslegacy.worldgen.city.DistrictKind;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class CourierReturn {
    private static final ResourceLocation QUEST = ResourceLocation.parse("monarchslegacy:district_downtown_courier");
    public static final String COURIER = "monarchslegacy:citizen_courier";
    public static final Optional<DistrictKind> DISTRICT = Optional.of(DistrictKind.DOWNTOWN);

    private CourierReturn() {}

    public static boolean accepts(Optional<UUID> giver, UUID candidate, boolean downtownCourier) {
        return giver.map(candidate::equals).orElse(downtownCourier);
    }

    public static Target locate(Target original, Optional<BlockPos> giver, Optional<BlockPos> courier) {
        // Keep the meeting point while the destination chunks are unloaded.
        return giver.or(() -> courier).map(pos -> new Target(original.quest(), Optional.of(pos), original.labelKey()))
            .orElse(original);
    }

    public static boolean applies(QuestInstance quest, QuestDefinition definition, int step) {
        return QUEST.equals(quest.quest().location()) && step >= 0 && step == definition.objectives().size() - 1
            && definition.objectives().get(step) instanceof DistrictObjective.NpcTalk talk
            && talk.to().equals("#civilian") && talk.district().equals(DISTRICT);
    }
}
