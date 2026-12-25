package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceBuildings;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.Optional;
import local.shadowrelease.housing.ResidenceBlueprints;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ResidenceBuildings.class, remap = false)
abstract class ResidenceBuildingsMixin {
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
}
