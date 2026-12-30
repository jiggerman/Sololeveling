package local.shadowrelease.mixin;

import local.shadowrelease.housing.ResidenceBlueprints;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = {"com.monarchslegacy.core.housing.ResidenceTemplates",
    "com.monarchslegacy.core.housing.ResidenceExtensions"}, remap = false)
abstract class ResidenceLegacyStatesMixin {
    @Redirect(method = {"read", "template"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/nbt/NbtUtils;readBlockState(Lnet/minecraft/core/HolderGetter;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState shadowrelease$registeredState(HolderGetter<Block> blocks, CompoundTag state) {
        return ResidenceBlueprints.legacyState(blocks, state);
    }
}
