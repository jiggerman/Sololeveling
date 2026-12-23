package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.Frame;
import local.seoulfacades.FacadePaint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = DistrictPainter.class, remap = false)
abstract class DistrictPainterMixin {
    @Redirect(method = "emit(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/Canvas;Lcom/monarchslegacy/worldgen/city/Frame;IIIIIII)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/Canvas;column(IILcom/monarchslegacy/worldgen/city/Canvas$CellVisitor;)V"),
        require = 1, allow = 1)
    private static void seoulfacades$column(Canvas canvas, int u, int v, Canvas.CellVisitor visitor,
                                           DistrictPainter.Sink sink, Canvas original, Frame frame,
                                           int x, int z, int baseY) {
        FacadePaint.column(canvas, u, v, visitor, frame, x, z, baseY);
    }
}
