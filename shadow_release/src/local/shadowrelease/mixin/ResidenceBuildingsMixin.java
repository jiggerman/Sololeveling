package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceBuildings;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.Optional;
import local.shadowrelease.housing.CinemaEstates;
import local.shadowrelease.housing.CinemaFronts;
import local.shadowrelease.housing.CinemaTerrain;
import local.shadowrelease.housing.ResidenceBlueprints;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ResidenceBuildings.class, remap = false)
abstract class ResidenceBuildingsMixin {
    @Shadow static void clear(ServerLevel level, BlockPos origin, Vec3i size) { throw new AssertionError(); }

    @Inject(method="template",at=@At("HEAD"),cancellable=true)
    private static void shadowrelease$cinemaFront(ServerLevel level, ResourceLocation building,
            CallbackInfoReturnable<Optional<StructureTemplate>> callback) {
        if (CinemaFronts.oriented(building)) callback.setReturnValue(CinemaFronts.template(level, building));
    }

    @Redirect(method = "place", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lcom/monarchslegacy/core/housing/ResidenceBuildings;template(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private static Optional<StructureTemplate> shadowrelease$ownedTemplate(ServerLevel level, ResourceLocation id,
            ServerLevel originalLevel, ResidenceData.Home home, ResidenceTier tier) {
        return ResidenceBlueprints.forPlacement(level, id, tier);
    }

    @ModifyArg(method = "place", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;placeInWorld(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;Lnet/minecraft/util/RandomSource;I)Z"),
        index = 5)
    private static int shadowrelease$ownedPlacementFlags(int flags) {
        return flags | Block.UPDATE_KNOWN_SHAPE;
    }

    @Redirect(method="place",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/ResidenceBuildings;clear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Vec3i;)V"))
    private static void shadowrelease$restoreSurface(ServerLevel level, BlockPos origin, Vec3i size,
            ServerLevel originalLevel, ResidenceData.Home home, ResidenceTier tier) {
        clear(level, origin, size);
        if (CinemaEstates.lot(home.tier())) {
            CinemaTerrain.restore(level, home, origin, size, HousingService.plot(level.registryAccess(), home).orElseThrow().radius());
        }
    }

    @Inject(method="place",at=@At("RETURN"))
    private static void shadowrelease$supportFront(ServerLevel level, ResidenceData.Home home, ResidenceTier tier,
            CallbackInfoReturnable<Optional<ResidenceData.Placed>> callback) {
        callback.getReturnValue().filter(placed -> CinemaFronts.oriented(placed.building())).ifPresent(placed -> {
            var plot = HousingService.plot(level.registryAccess(), home.withPlaced(Optional.of(placed))).orElseThrow();
            var origin = HousingRules.centre(home.slot()).offset(placed.origin());
            CinemaTerrain.supportBuilding(level, home, origin, tier.size().orElseThrow(), plot.radius());
        });
    }
}
