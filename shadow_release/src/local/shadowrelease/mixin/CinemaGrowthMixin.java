package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.ResidenceGrowth;
import com.monarchslegacy.core.housing.ResidenceLayout;
import com.monarchslegacy.core.housing.ResidenceWorks;
import local.shadowrelease.housing.CinemaTerrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value=ResidenceGrowth.class,remap=false)
abstract class CinemaGrowthMixin {
    @ModifyVariable(method="ring(Lcom/monarchslegacy/core/housing/ResidenceLayout$Reader;Lcom/monarchslegacy/core/housing/ResidenceLayout$Sink;IIIILcom/monarchslegacy/core/housing/ResidenceWorks$Reserved;I)I",
        at=@At("HEAD"),argsOnly=true)
    private static ResidenceLayout.Sink shadow$expansionSoil(ResidenceLayout.Sink sink, ResidenceLayout.Reader reader,
            ResidenceLayout.Sink original, int from, int to, int cursor, int end, ResidenceWorks.Reserved reserved, int plan) {
        return plan >= CinemaTerrain.PLAN ? CinemaTerrain.withSoil(sink, reader) : sink;
    }
}
