package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.net.BlockFiller;
import local.seoulfacades.FacadePaint;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "com.monarchslegacy.worldgen.city.seoul.fill.SeoulGround", remap = false)
abstract class SeoulGroundMixin {
    @Redirect(method = "ground(Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;Lcom/monarchslegacy/worldgen/city/seoul/fill/SeoulCut;Lcom/monarchslegacy/worldgen/city/seoul/fill/SeoulQuarters$Genre;IIII)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;set(IIILnet/minecraft/world/level/block/state/BlockState;)V"),
        require = 1, allow = 1)
    private static void seoulfacades$courtyard(BlockFiller.Ctx context, int x, int y, int z, BlockState original) {
        context.set(x, y, z, FacadePaint.outdoorGround(context, false, x, y, z, original));
    }
}
