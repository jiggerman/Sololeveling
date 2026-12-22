package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.CityPainter;
import local.seoulfacades.FacadePaint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CityPainter.class, remap = false)
abstract class CityPainterMixin {
    @Redirect(method = "paint(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/net/CityLayout;JIIIII)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/DistrictPainter;emit(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/Canvas;Lcom/monarchslegacy/worldgen/city/Frame;IIIIIII)V"),
        require = 1, allow = 1)
    private static void seoulfacades$parcel(DistrictPainter.Sink sink, Canvas canvas, Frame frame,
                                           int x, int z, int y, int x0, int z0, int x1, int z1,
                                           DistrictPainter.Sink original, CityLayout layout) {
        FacadePaint.parcel(layout, canvas, frame, () -> DistrictPainter.emit(sink, canvas, frame, x, z, y, x0, z0, x1, z1));
    }
}
