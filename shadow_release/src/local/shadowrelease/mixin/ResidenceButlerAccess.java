package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.entity.HunterEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ResidenceButler.class, remap = false)
public interface ResidenceButlerAccess {
    @Invoker("find")
    static Optional<HunterEntity> shadowrelease$find(ServerLevel level, UUID owner, ResidenceData.Home home) {
        throw new AssertionError();
    }

    @Invoker("owner")
    static Optional<UUID> shadowrelease$owner(Entity entity) {
        throw new AssertionError();
    }

    @Invoker("dishes")
    static List<Item> shadowrelease$dishes() {
        throw new AssertionError();
    }
}
