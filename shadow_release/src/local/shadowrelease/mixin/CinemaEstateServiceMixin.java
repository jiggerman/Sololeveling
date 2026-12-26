package local.shadowrelease.mixin;

import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import java.util.Optional;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.Map;
import local.shadowrelease.housing.CinemaEstates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HousingService.class,remap=false)
abstract class CinemaEstateServiceMixin {
    @Inject(method="tiers",at=@At("RETURN"),cancellable=true)
    private static void shadow$catalog(RegistryAccess access,CallbackInfoReturnable<Map<ResourceLocation,ResidenceTier>> callback) {
        callback.setReturnValue(CinemaEstates.catalog(callback.getReturnValue()));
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
        callback.setReturnValue(HousingService.tier(access,home.tier()).map(tier ->
            HousingRules.Plot.of(tier,home.levels(),CinemaEstates.upgrades(tier,HousingService.upgrades(access)))));
    }

    @Redirect(method="orderUpgrade",at=@At(value="INVOKE",
        target="Lcom/monarchslegacy/core/housing/HousingService;upgrades(Lnet/minecraft/core/RegistryAccess;)Ljava/util/Map;"))
    private static Map<String,ResidenceUpgrade> shadow$priceUpgrade(RegistryAccess access,ServerPlayer player,
            @Coerce Object visit,ResidenceData data,Optional<ResidenceData.Home> home,String track,boolean confirm) {
        return CinemaEstates.upgradesFor(access,home.map(ResidenceData.Home::tier).orElse(null),HousingService.upgrades(access));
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
