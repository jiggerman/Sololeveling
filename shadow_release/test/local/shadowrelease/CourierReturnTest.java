package local.shadowrelease;

import com.monarchslegacy.core.quest.*;
import com.monarchslegacy.core.quest.district.DistrictObjective.NpcTalk;
import com.monarchslegacy.core.quest.district.DistrictRules;
import com.monarchslegacy.network.payload.DistrictBoardPayload.Target;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import static local.shadowrelease.Check.require;

final class CourierReturnTest {
    static void run() {
        var registry = ResourceKey.<QuestDefinition>createRegistryKey(ResourceLocation.parse("test:quests"));
        var id = ResourceLocation.parse("monarchslegacy:district_downtown_courier");
        var talk = new NpcTalk("#civilian", CourierReturn.DISTRICT, 1, Optional.empty(), "return");
        var two = new NpcTalk("#civilian", Optional.empty(), 2, Optional.empty(), "prior");
        var def = new QuestDefinition("test", Optional.empty(), QuestCategory.DISTRICT, 0, 0,
            List.of(two, two, talk), List.of(), List.of());
        var q = new QuestInstance(ResourceKey.create(registry, id), 0, 0, 0,
            List.of(2L, 2L, 0L), List.of(0L, 0L, 0L), 0);
        require(!CourierReturn.applies(q, def, 1));
        require(CourierReturn.applies(q, def, DistrictRules.current(q, def)));
        var done = DistrictRules.advance(q, def, 2, 1);
        require(DistrictRules.current(done, def) == -1 && done.progressAt(2) == 1);
        require(!CourierReturn.applies(done, def, -1));

        var giver = UUID.randomUUID();
        var other = UUID.randomUUID();
        require(CourierReturn.accepts(Optional.of(giver), giver, false));
        require(!CourierReturn.accepts(Optional.of(giver), other, true));
        require(CourierReturn.accepts(Optional.empty(), other, true));
        require(!CourierReturn.accepts(Optional.empty(), other, false));
        var old = new Target(id, Optional.of(BlockPos.ZERO), "courier");
        var moved = Optional.of(new BlockPos(12, 64, 30));
        var nearby = Optional.of(new BlockPos(17, 64, 26));
        require(CourierReturn.locate(old, moved, nearby).equals(new Target(id, moved, "courier")));
        require(CourierReturn.locate(old, Optional.empty(), nearby).pos().equals(nearby));
        require(CourierReturn.locate(old, Optional.empty(), Optional.empty()).equals(old));
        System.out.println("PASS: courier return, moved giver and downtown replacement");
    }
}
