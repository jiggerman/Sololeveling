package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.CityPainter;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.StreetStyle;
import local.seoulfacades.FacadePaint;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CityPainter.class, remap = false)
abstract class CityPainterMixin {
    @Shadow
    static BlockState surface(CityLayout layout, StreetStyle style, Sample sample, int x, int z) {
        throw new AssertionError();
    }

    @Redirect(method = "column(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/net/CityLayout;Lcom/monarchslegacy/worldgen/city/net/StreetStyle;II)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/net/CityPainter;surface(Lcom/monarchslegacy/worldgen/city/net/CityLayout;Lcom/monarchslegacy/worldgen/city/net/StreetStyle;Lcom/monarchslegacy/worldgen/city/net/Sample;II)Lnet/minecraft/world/level/block/state/BlockState;"),
        require = 1, allow = 1)
    private static BlockState seoulfacades$paving(CityLayout layout, StreetStyle style, Sample sample, int x, int z) {
        return FacadePaint.roadSurface(layout, style, sample, x, z, surface(layout, style, sample, x, z));
    }

    @Redirect(method = "paint(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/net/CityLayout;JIIIII)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/DistrictPainter;emit(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/city/Canvas;Lcom/monarchslegacy/worldgen/city/Frame;IIIIIII)V"),
        require = 1, allow = 1)
    private static void seoulfacades$parcel(DistrictPainter.Sink sink, Canvas canvas, Frame frame,
                                           int x, int z, int y, int x0, int z0, int x1, int z1,
                                           DistrictPainter.Sink original, CityLayout layout) {
        FacadePaint.parcel(layout, canvas, frame, () -> DistrictPainter.emit(sink, canvas, frame, x, z, y, x0, z0, x1, z1));
    }
}
