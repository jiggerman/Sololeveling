package local.seoulgenfix.mixin;

import com.monarchslegacy.worldgen.city.CampusBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = CampusBuilder.class, remap = false)
abstract class CampusBuilderMixin {
    @ModifyArg(
        method = "read(Ljava/lang/String;)Lcom/monarchslegacy/worldgen/city/CampusBuilder$Tile;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtUtils;readBlockState(Lnet/minecraft/core/HolderGetter;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/block/state/BlockState;"),
        index = 1
    )
    private static CompoundTag seoulgenfix$resolveTemplateBlock(CompoundTag paletteEntry) {
        var oldId = ResourceLocation.tryParse(paletteEntry.getString("Name"));
        if (oldId == null || !oldId.getNamespace().equals("shadowguild") || BuiltInRegistries.BLOCK.containsKey(oldId)) {
            return paletteEntry;
        }
        var currentId = ResourceLocation.fromNamespaceAndPath("monarchslegacy", oldId.getPath());
        if (!BuiltInRegistries.BLOCK.containsKey(currentId)) return paletteEntry;

        // The bundled templates still use the mod's former namespace.
        CompoundTag mapped = paletteEntry.copy();
        mapped.putString("Name", currentId.toString());
        return mapped;
    }
}
