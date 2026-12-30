package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceWorks;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import local.shadowrelease.housing.ResidenceBlueprints;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = HousingService.class, remap = false)
abstract class ResidencePreservationMixin {
    @Redirect(method = "prepare", at = @At(value = "INVOKE", target = "Ljava/util/Optional;equals(Ljava/lang/Object;)Z"))
    private static boolean shadowrelease$preserveExisting(Optional<?> installed, Object requested,
            ServerLevel level, ResidenceData data, UUID owner, ResidenceData.Home home, HousingRules.Plot plot) {
        if (!(requested instanceof Optional<?> next) || !(next.orElse(null) instanceof ResourceLocation building)) {
            return installed.equals(requested);
        }
        if (installed.isEmpty()) return home.built() > 0;
        return installed.orElse(null) instanceof ResourceLocation saved && ResidenceBlueprints.sameBuilding(saved, building);
    }

    @Redirect(method = "prepare", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/housing/ResidenceRepair;repair(Lnet/minecraft/server/level/ServerLevel;Lcom/monarchslegacy/core/housing/ResidenceData$Home;Lcom/monarchslegacy/core/housing/ResidenceData$Placed;Ljava/util/List;)V"))
    private static void shadowrelease$preserveEdits(ServerLevel level, ResidenceData.Home home,
            ResidenceData.Placed placed, List<ResidenceWorks.Placement> extensions) {
        // Template air and missing furniture cannot be distinguished from owner edits on an existing plot.
    }
}
