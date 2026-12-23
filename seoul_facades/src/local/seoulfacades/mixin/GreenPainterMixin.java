package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.net.BlockFiller;
import com.monarchslegacy.worldgen.city.net.GreenPainter;
import com.monarchslegacy.worldgen.city.net.Polygon;
import local.seoulfacades.FacadePaint;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = GreenPainter.class, remap = false)
abstract class GreenPainterMixin {
    // The pinned garden writer emits the path and plaza floor at these two calls.
    @Redirect(method = "garden(Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;Lcom/monarchslegacy/worldgen/city/net/Polygon;Z)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;set(IIILnet/minecraft/world/level/block/state/BlockState;)V", ordinal = 1),
        require = 1, allow = 1)
    private static void seoulfacades$path(BlockFiller.Ctx context, int x, int y, int z, BlockState original,
                                          BlockFiller.Ctx ignored, Polygon area, boolean plaza) {
        context.set(x, y, z, plaza ? FacadePaint.outdoorGround(context, true, x, y, z, original) : original);
    }

    @Redirect(method = "garden(Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;Lcom/monarchslegacy/worldgen/city/net/Polygon;Z)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;set(IIILnet/minecraft/world/level/block/state/BlockState;)V", ordinal = 6),
        require = 1, allow = 1)
    private static void seoulfacades$plaza(BlockFiller.Ctx context, int x, int y, int z, BlockState original,
                                           BlockFiller.Ctx ignored, Polygon area, boolean plaza) {
        context.set(x, y, z, plaza ? FacadePaint.outdoorGround(context, true, x, y, z, original) : original);
    }
}
