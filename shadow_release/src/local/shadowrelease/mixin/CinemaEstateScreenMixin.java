package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.HousingScreen;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import com.monarchslegacy.network.payload.HousingOpenPayload;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import local.shadowrelease.housing.CinemaAnnexes;
import local.shadowrelease.housing.CinemaEstates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value=HousingScreen.class,remap=false)
abstract class CinemaEstateScreenMixin {
    @Shadow @Final private String owned;
    @Shadow @Final private HousingOpenPayload payload;
    @Shadow private ResourceLocation chosenExtension;
    @Shadow private void renderVisual(GuiGraphics graphics, String kind, ResourceLocation id) { throw new AssertionError(); }
    @Shadow private void renderDescription(GuiGraphics graphics, Component description) { throw new AssertionError(); }
    @Unique private Set<ResourceLocation> shadowrelease$annexSites = Set.of();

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
        var offers = HousingService.tier(level.registryAccess(), lot)
            .map(tier -> CinemaAnnexes.offers(lot, tier, installed, catalogue, sites, id -> payload.has(id.toString())))
            .orElseGet(Map::of);
        shadowrelease$annexSites = offers.keySet();
        var visible = new LinkedHashMap<>(catalogue);
        visible.putAll(offers);
        callback.setReturnValue(visible);
    }

    @Unique
    private boolean shadow$lockedAnnex(ResourceLocation id) {
        return id != null && CinemaEstates.lot(ResourceLocation.tryParse(owned))
            && !payload.has(id.toString()) && !shadowrelease$annexSites.contains(id);
    }

    @Inject(method="extensionRefusal",at=@At("HEAD"),cancellable=true)
    private void shadow$refuseLockedAnnex(ResidenceExtension extension,
            CallbackInfoReturnable<Optional<HousingRules.ExtensionRefusal>> callback) {
        if (shadow$lockedAnnex(chosenExtension)) callback.setReturnValue(Optional.of(HousingRules.ExtensionRefusal.BLOCKED));
    }

    @ModifyArgs(method="entries",at=@At(value="INVOKE",ordinal=2,
        target="Lcom/monarchslegacy/client/screen/HousingScreen$Entry;<init>(Ljava/lang/String;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;IZ)V"))
    private void shadow$labelLockedAnnex(Args args) {
        String id = args.get(0);
        if (!shadow$lockedAnnex(ResourceLocation.tryParse(id))) return;
        args.set(2, Component.translatable("screen.shadowrelease.housing.annex_locked"));
        args.set(3, -11905950);
    }

    @Inject(method="renderExtension",at=@At("HEAD"),cancellable=true)
    private void shadow$explainLockedAnnex(GuiGraphics graphics, Optional<ResidenceTier> tier, Optional<HousingRules.Plot> plot,
            CallbackInfo callback) {
        if (!shadow$lockedAnnex(chosenExtension) || chosenExtension.equals(ResidenceButler.SERVICE)) return;
        renderVisual(graphics, "extension", chosenExtension);
        var lot = ResourceLocation.tryParse(owned);
        Component reason;
        if (CinemaEstates.extension(lot, chosenExtension)) {
            reason = Component.translatable("screen.shadowrelease.housing.annex_no_site");
        } else {
            reason = CinemaEstates.requiredLot(chosenExtension)
                .map(required -> Component.translatable("screen.shadowrelease.housing.annex_requires_lot",
                    Component.translatable(HousingService.tierKey(required))))
                .orElseGet(() -> Component.translatable("housing.shadowrelease.extension_wrong_lot"));
        }
        renderDescription(graphics, reason);
        callback.cancel();
    }

    @ModifyArg(method="renderExtension",at=@At(value="INVOKE",
        target="Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
    private String shadow$extensionLocation(String key) {
        return key.endsWith(".where") && CinemaEstates.lot(ResourceLocation.tryParse(owned))
            ? "housing.shadowrelease.extension_site" : key;
    }
}
