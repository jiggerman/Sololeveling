package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.net.BlockFiller;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import local.seoulfacades.FacadePaint;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SeoulQuarters.class, remap = false)
abstract class SeoulQuartersMixin {
    @Redirect(method = "fill(Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;Lcom/monarchslegacy/worldgen/city/net/Polygon;Lcom/monarchslegacy/worldgen/city/seoul/fill/SeoulQuarters$Genre;)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/net/BlockFiller$Ctx;emit(Lcom/monarchslegacy/worldgen/city/Canvas;IILnet/minecraft/core/Direction;I)V"),
        require = 1, allow = 1)
    private static void seoulfacades$quarter(BlockFiller.Ctx context, Canvas canvas, int x, int z, Direction front, int y) {
        FacadePaint.quarter(context.layout(), context.id(), canvas, x, z, front,
            () -> context.emit(canvas, x, z, front, y));
    }
}
