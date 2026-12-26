package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.HousingScreen;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import local.shadowrelease.housing.CinemaEstates;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HousingScreen.class,remap=false)
abstract class CinemaEstateScreenMixin {
    @Shadow @Final private String owned;

    @Inject(method="ownedTier",at=@At("RETURN"),cancellable=true)
    private void shadow$existingTier(CallbackInfoReturnable<Optional<ResidenceTier>> callback) {
        var level=Minecraft.getInstance().level;
        var id=ResourceLocation.tryParse(owned);
        if (!owned.isEmpty() && level!=null && id!=null && callback.getReturnValue().isEmpty())
            callback.setReturnValue(HousingService.tier(level.registryAccess(),id));
    }

    @Inject(method="upgrades",at=@At("RETURN"),cancellable=true)
    private void shadow$upgrades(CallbackInfoReturnable<Map<String,ResidenceUpgrade>> callback) {
        var level=Minecraft.getInstance().level;
        if (level!=null) callback.setReturnValue(CinemaEstates.upgradesFor(
            level.registryAccess(),ResourceLocation.tryParse(owned),callback.getReturnValue()));
    }

    @Inject(method="extensions",at=@At("RETURN"),cancellable=true)
    private void shadow$extensions(CallbackInfoReturnable<Map<ResourceLocation,ResidenceExtension>> callback) {
        var tier=ResourceLocation.tryParse(owned);
        if (!CinemaEstates.lot(tier)) return;
        var eligible=new LinkedHashMap<ResourceLocation,ResidenceExtension>();
        callback.getReturnValue().forEach((id,extension) -> {
            if (CinemaEstates.extension(tier,id)) eligible.put(id,extension);
        });
        callback.setReturnValue(eligible);
    }
}
