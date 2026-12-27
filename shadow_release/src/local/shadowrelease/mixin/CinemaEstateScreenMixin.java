package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.HousingScreen;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import com.monarchslegacy.network.payload.HousingOpenPayload;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import local.shadowrelease.housing.CinemaAnnexes;
import local.shadowrelease.housing.CinemaEstates;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HousingScreen.class,remap=false)
abstract class CinemaEstateScreenMixin {
    @Shadow @Final private String owned;
    @Shadow @Final private HousingOpenPayload payload;

    @Inject(method="ownedTier",at=@At("RETURN"),cancellable=true)
    private void shadow$existingTier(CallbackInfoReturnable<Optional<ResidenceTier>> callback) {
        var level=Minecraft.getInstance().level;
        var id=ResourceLocation.tryParse(owned);
        if (owned.isEmpty() || level==null || id==null) return;
        if (CinemaEstates.lot(id) && payload.level(CinemaEstates.LEGACY_PLOT) == 1) {
            callback.setReturnValue(CinemaEstates.plotTier(level.registryAccess(), id, true));
        } else if (callback.getReturnValue().isEmpty()) {
            callback.setReturnValue(HousingService.tier(level.registryAccess(),id));
        }
    }

    @Inject(method="upgrades",at=@At("RETURN"),cancellable=true)
    private void shadow$upgrades(CallbackInfoReturnable<Map<String,ResidenceUpgrade>> callback) {
        var level=Minecraft.getInstance().level;
        var id=ResourceLocation.tryParse(owned);
        if (level == null || !CinemaEstates.lot(id)) return;
        var defaults = callback.getReturnValue();
        CinemaEstates.plotTier(level.registryAccess(), id, payload.level(CinemaEstates.LEGACY_PLOT) == 1)
            .ifPresent(tier -> callback.setReturnValue(CinemaEstates.upgrades(tier, defaults,
                payload.level("radius"), payload.level(CinemaEstates.BUILT_RADIUS))));
    }

    @Inject(method="plot",at=@At("RETURN"),cancellable=true)
    private void shadow$preserveRadius(CallbackInfoReturnable<Optional<HousingRules.Plot>> callback) {
        if (CinemaEstates.lot(ResourceLocation.tryParse(owned))) {
            callback.setReturnValue(callback.getReturnValue().map(plot ->
                CinemaEstates.preserveRadius(plot, payload.level(CinemaEstates.BUILT_RADIUS))));
        }
    }

    @Inject(method="extensions",at=@At("RETURN"),cancellable=true)
    private void shadow$extensions(CallbackInfoReturnable<Map<ResourceLocation,ResidenceExtension>> callback) {
        var lot=ResourceLocation.tryParse(owned);
        var level=Minecraft.getInstance().level;
        if (!CinemaEstates.lot(lot) || level == null) return;
        var catalogue = callback.getReturnValue();
        var sites = new LinkedHashMap<ResourceLocation, ResidenceExtension>();
        catalogue.forEach((id, extension) -> payload.site(id.toString()).ifPresent(site ->
            sites.put(id, CinemaAnnexes.anchor(extension, site[0], site[1]))));
        Optional<CinemaAnnexes.Bounds> installed = payload.site(CinemaEstates.HOUSE_MIN).flatMap(min ->
            payload.site(CinemaEstates.HOUSE_MAX).map(max -> new CinemaAnnexes.Bounds(min[0], min[1], max[0], max[1])));
        HousingService.tier(level.registryAccess(), lot).ifPresent(tier ->
            callback.setReturnValue(CinemaAnnexes.offers(lot, tier, installed, catalogue, sites, id -> payload.has(id.toString()))));
    }

    @ModifyArg(method="renderExtension",at=@At(value="INVOKE",
        target="Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
    private String shadow$extensionLocation(String key) {
        return key.endsWith(".where") && CinemaEstates.lot(ResourceLocation.tryParse(owned))
            ? "housing.shadowrelease.extension_site" : key;
    }
}
