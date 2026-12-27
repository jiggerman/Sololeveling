package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceShowroom;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.Optional;
import local.shadowrelease.housing.CinemaFronts;
import local.shadowrelease.housing.ResidenceBlueprints;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ResidenceShowroom.class, remap = false)
abstract class ResidenceShowroomMixin {
    @Redirect(method = "start", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/housing/ResidenceBuildings;template(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private static Optional<StructureTemplate> shadowrelease$showroomTemplate(ServerLevel level, ResourceLocation id,
            ServerPlayer visitor, ResidenceTier tier) {
        return ResidenceBlueprints.forPlacement(level, id, tier);
    }

    @ModifyArg(method = "start", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;placeInWorld(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;Lnet/minecraft/util/RandomSource;I)Z"),
        index = 5)
    private static int shadowrelease$showroomPlacementFlags(int flags) {
        return flags | Block.UPDATE_KNOWN_SHAPE;
    }

    @Redirect(method="start",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private static boolean shadowrelease$showroomSoil(ServerLevel level, BlockPos at, BlockState state, int flags,
            ServerPlayer player, ResidenceTier tier) {
        if (tier.building().filter(CinemaFronts::oriented).isPresent() && level.isEmptyBlock(at.below())) {
            level.setBlock(at.below(), Blocks.DIRT.defaultBlockState(), flags);
        }
        return level.setBlock(at, state, flags);
    }
}
