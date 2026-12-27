package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceExtensions;
import com.monarchslegacy.core.housing.ResidenceGrowth;
import com.monarchslegacy.core.housing.ResidenceLayout;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import com.monarchslegacy.core.housing.ResidenceWorks;
import com.monarchslegacy.network.payload.HousingOpenPayload;
import com.monarchslegacy.worldgen.city.Canvas;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import local.shadowrelease.housing.CinemaAnnexes;
import local.shadowrelease.housing.CinemaEstates;
import local.shadowrelease.housing.CinemaFronts;
import local.shadowrelease.housing.CinemaTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HousingService.class,remap=false)
abstract class CinemaEstateServiceMixin {
    @Inject(method="tiers",at=@At("RETURN"),cancellable=true)
    private static void shadow$catalog(RegistryAccess access,CallbackInfoReturnable<Map<ResourceLocation,ResidenceTier>> callback) {
        callback.setReturnValue(CinemaEstates.catalog(callback.getReturnValue()));
    }

    @Inject(method="tier",at=@At("RETURN"),cancellable=true)
    private static void shadow$compactTier(RegistryAccess access, ResourceLocation id,
            CallbackInfoReturnable<Optional<ResidenceTier>> callback) {
        if (CinemaEstates.lot(id)) callback.setReturnValue(callback.getReturnValue().map(CinemaFronts::compact));
    }

    @Inject(method="order",at=@At("HEAD"),cancellable=true)
    private static void shadow$restrictOrder(ServerPlayer player,int action,ResourceLocation id,boolean confirm,CallbackInfo callback) {
        if ((action==0 || action==4) && CinemaEstates.active(player.registryAccess()) && !CinemaEstates.lot(id)) {
            callback.cancel();
        }
        if (action==3 && HousingService.home(player).filter(home -> !CinemaEstates.extension(home.tier(),id)).isPresent()) {
            player.displayClientMessage(Component.translatable("housing.shadowrelease.extension_wrong_lot"),false);
            callback.cancel();
        }
    }

    @Inject(method="plot",at=@At("RETURN"),cancellable=true)
    private static void shadow$plot(RegistryAccess access,ResidenceData.Home home,
            CallbackInfoReturnable<Optional<HousingRules.Plot>> callback) {
        if (!CinemaEstates.lot(home.tier())) return;
        callback.setReturnValue(CinemaEstates.plot(access, home));
    }

    @Inject(method="grant",at=@At("RETURN"))
    private static void shadow$startCompactPlot(ServerPlayer player, ResourceLocation id, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue() || !CinemaEstates.lot(id)) return;
        HousingService.home(player).filter(home -> home.plan() < CinemaTerrain.PLAN && !CinemaEstates.legacyPlot(home))
            .ifPresent(home -> ResidenceData.get(player.getServer()).put(player.getUUID(), home.withPlan(CinemaTerrain.PLAN)));
    }

    @ModifyVariable(method="prepare",at=@At("HEAD"),argsOnly=true)
    private static ResidenceData.Home shadow$prepareCompactPlot(ResidenceData.Home home) {
        if (CinemaEstates.lot(home.tier()) && home.plan() < CinemaTerrain.PLAN && !CinemaEstates.legacyPlot(home)) {
            return home.withPlan(CinemaTerrain.PLAN);
        }
        return home;
    }

    @Redirect(method="prepare",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/ResidenceLayout;plot(Lcom/monarchslegacy/core/housing/ResidenceLayout$Sink;Lcom/monarchslegacy/core/housing/ResidenceLayout$Reader;IILcom/monarchslegacy/core/housing/ResidenceWorks$Reserved;I)I"))
    private static int shadow$prepareSubsoil(ResidenceLayout.Sink sink, ResidenceLayout.Reader reader, int from, int to,
            ResidenceWorks.Reserved reserved, int plan, ServerLevel level, ResidenceData data, UUID owner,
            ResidenceData.Home home, HousingRules.Plot plot) {
        if (CinemaEstates.lot(home.tier())) sink = CinemaTerrain.withSoil(sink, reader);
        return ResidenceLayout.plot(sink, reader, from, to, reserved, plan);
    }

    @Redirect(method="prepare",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/ResidenceGrowth;start(Lnet/minecraft/server/level/ServerLevel;Ljava/util/UUID;Lcom/monarchslegacy/core/housing/ResidenceData$Home;ILcom/monarchslegacy/core/housing/ResidenceWorks$Reserved;)V"))
    private static void shadow$growWithSoil(ServerLevel level, UUID owner, ResidenceData.Home home, int radius,
            ResidenceWorks.Reserved reserved) {
        var layout = CinemaEstates.lot(home.tier()) ? home.withPlan(CinemaTerrain.PLAN) : home;
        ResidenceGrowth.start(level, owner, layout, radius, reserved);
    }

    @Inject(method="prepare",at=@At("RETURN"))
    private static void shadow$supportRelocatedHome(ServerLevel level, ResidenceData data, UUID owner, ResidenceData.Home home,
            HousingRules.Plot before, CallbackInfoReturnable<ResidenceData.Home> callback) {
        var placed = callback.getReturnValue();
        if (!CinemaEstates.lot(placed.tier()) || placed.placed().equals(home.placed())) return;
        var access = level.registryAccess();
        int radius = HousingService.plot(access, placed).orElseThrow().radius();
        if (radius <= before.radius()) return;
        var works = ResidenceWorks.placements(HousingService.tier(access, placed.tier()), HousingService.extensions(access), placed);
        shadow$growWithSoil(level, owner, placed, radius, ResidenceWorks.reserved(works));
    }

    @Redirect(method="refresh",at=@At(value="INVOKE",
        target="Lnet/neoforged/neoforge/network/PacketDistributor;sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private static void shadow$sendPlot(ServerPlayer player, CustomPacketPayload payload, CustomPacketPayload[] additional) {
        if (payload instanceof HousingOpenPayload open) {
            var home = HousingService.home(player);
            if (home.filter(value -> CinemaEstates.lot(value.tier())).isPresent()) {
                payload = CinemaEstates.withPlot(open, player.registryAccess(), home.get());
            }
        }
        PacketDistributor.sendToPlayer(player, payload, additional);
    }

    @Redirect(method="orderExtension",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/HousingService;extension(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private static Optional<ResidenceExtension> shadow$offeredSite(RegistryAccess access, ResourceLocation id,
            ServerPlayer player, @Coerce Object visit, ResidenceData data, Optional<ResidenceData.Home> home,
            ResourceLocation target, boolean card) {
        if (home.isEmpty() || !CinemaEstates.lot(home.get().tier())) return HousingService.extension(access, id);
        var owner = home.get();
        var tier = HousingService.tier(access, owner.tier());
        var catalogue = HousingService.extensions(access);
        var sites = CinemaAnnexes.sites(owner, CinemaEstates.plotTier(access, owner.tier(), CinemaEstates.legacyPlot(owner)), catalogue);
        return tier.flatMap(value -> Optional.ofNullable(CinemaAnnexes.offers(owner.tier(), value,
            CinemaAnnexes.installed(access, owner), catalogue, sites, owner::hasExtension).get(id)));
    }

    @Redirect(method="orderExtension",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/ResidenceExtensions;blockers(Lcom/monarchslegacy/core/housing/ResidenceLayout$Reader;Lcom/monarchslegacy/core/housing/ResidenceExtension;Lcom/monarchslegacy/worldgen/city/Canvas;)Ljava/util/List;"))
    private static List<int[]> shadow$replaceableSubsoil(ResidenceLayout.Reader reader, ResidenceExtension extension, Canvas canvas,
            ServerPlayer player, @Coerce Object visit, ResidenceData data, Optional<ResidenceData.Home> home,
            ResourceLocation target, boolean card) {
        if (home.filter(value -> CinemaEstates.lot(value.tier())).isPresent()) reader = CinemaTerrain.extensionGround(reader);
        return ResidenceExtensions.blockers(reader, extension, canvas);
    }

    @Redirect(method="orderExtension",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/ResidenceExtensions;pose(Lcom/monarchslegacy/core/housing/ResidenceLayout$Sink;Lcom/monarchslegacy/core/housing/ResidenceExtension;Lcom/monarchslegacy/worldgen/city/Canvas;)I"))
    private static int shadow$supportPurchasedSite(ResidenceLayout.Sink sink, ResidenceExtension extension, Canvas canvas,
            ServerPlayer player, @Coerce Object visit, ResidenceData data, Optional<ResidenceData.Home> home,
            ResourceLocation target, boolean card) {
        home.filter(value -> CinemaEstates.lot(value.tier())).ifPresent(value -> {
            var level = player.getServer().getLevel(com.monarchslegacy.core.gate.SGDimensions.RESIDENCE);
            var plot = HousingService.plot(player.registryAccess(), value).orElseThrow();
            CinemaTerrain.supportExtension(level, value, extension, plot.radius());
        });
        return ResidenceExtensions.pose(sink, extension, canvas);
    }

    @Redirect(method="orderExtension",at=@At(value="INVOKE",
        target="Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent shadow$extensionLocation(String key,
            ServerPlayer player, @Coerce Object visit, ResidenceData data, Optional<ResidenceData.Home> home,
            ResourceLocation target, boolean card) {
        return Component.translatable(key.endsWith(".where") && home.filter(value -> CinemaEstates.lot(value.tier())).isPresent()
            ? "housing.shadowrelease.extension_site" : key);
    }

    @Redirect(method="orderUpgrade",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/HousingService;upgrades(Lnet/minecraft/core/RegistryAccess;)Ljava/util/Map;"))
    private static Map<String,ResidenceUpgrade> shadow$priceUpgrade(RegistryAccess access,ServerPlayer player,
            @Coerce Object visit,ResidenceData data,Optional<ResidenceData.Home> home,String track,boolean confirm) {
        var defaults = HousingService.upgrades(access);
        return home.map(value -> CinemaEstates.upgradesFor(access, value, defaults)).orElse(defaults);
    }

    @Redirect(method="order",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/HousingService;grant(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/resources/ResourceLocation;)Z"))
    private static boolean shadow$reissueOnUpgrade(ServerPlayer player,ResourceLocation id) {
        boolean reissue = CinemaEstates.lot(id) && HousingService.home(player).isPresent();
        boolean granted = HousingService.grant(player,id);
        if (granted && reissue) {
            ItemStack replacement=HousingService.key(player);
            boolean inserted=false;
            var inventory=player.getInventory();
            for (int i=0;i<inventory.getContainerSize();i++) {
                var held=inventory.getItem(i);
                var old=held.get(com.monarchslegacy.item.SGDataComponents.RESIDENCE_KEY.get());
                if (old==null || !old.owner().equals(player.getUUID())) continue;
                inventory.setItem(i,replacement);
                inserted=true;
                break;
            }
            if (!inserted && !inventory.add(replacement)) player.drop(replacement,false);
        }
        return granted;
    }

    @Inject(method="key",at=@At("RETURN"))
    private static void shadow$bind(ServerPlayer player,CallbackInfoReturnable<ItemStack> callback) {
        CinemaEstates.bind(player,callback.getReturnValue());
    }

    @Inject(method="useKey",at=@At("HEAD"),cancellable=true)
    private static void shadow$ownKey(ServerPlayer player,ItemStack stack,CallbackInfo callback) {
        rejectWrongLot(player,stack,callback);
    }

    @Inject(method="useDoor",at=@At("HEAD"),cancellable=true)
    private static void shadow$ownDoorKey(ServerPlayer player,BlockPos position,ItemStack stack,CallbackInfo callback) {
        rejectWrongLot(player,stack,callback);
    }

    private static void rejectWrongLot(ServerPlayer player,ItemStack stack,CallbackInfo callback) {
        if (!CinemaEstates.wrongLot(player,stack)) return;
        player.displayClientMessage(Component.translatable("housing.shadowrelease.key_wrong_lot"),false);
        callback.cancel();
    }
}
