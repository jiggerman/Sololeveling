package local.shadowrelease.housing;

import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import java.util.ArrayList;
import com.monarchslegacy.item.SGDataComponents;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class CinemaEstates {
    public static final List<String> ORDER = List.of("hongdae","seongsu","yeouido","yeonnam","hangang","cinema_tower","bukchon");
    private static final String NAMESPACE = "shadowrelease";
    private static final String KEY_TIER = "shadowrelease_estate";
    private static final String KEY_SLOT = "shadowrelease_estate_slot";
    private static final Map<String,Set<String>> EXTENSIONS = Map.of(
        "hongdae",Set.of("vegetable"),
        "seongsu",Set.of("library"),
        "yeouido",Set.of("garage"),
        "yeonnam",Set.of("garden"),
        "hangang",Set.of("pool"),
        "cinema_tower",Set.of("dojo"),
        "bukchon",Set.of("koi_pond"));

    private CinemaEstates() {}

    public static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE,key);
    }

    public static boolean lot(ResourceLocation key) {
        return key != null && key.getNamespace().equals(NAMESPACE) && EXTENSIONS.containsKey(key.getPath());
    }

    public static boolean active(RegistryAccess access) {
        return ORDER.stream().allMatch(key -> HousingService.tier(access,id(key)).isPresent());
    }

    public static Map<ResourceLocation,ResidenceTier> catalog(Map<ResourceLocation,ResidenceTier> registered) {
        if (!ORDER.stream().map(CinemaEstates::id).allMatch(registered::containsKey)) return registered;
        Map<ResourceLocation,ResidenceTier> ordered=new LinkedHashMap<>();
        for (String key:ORDER) ordered.put(id(key),registered.get(id(key)));
        return ordered;
    }

    public static boolean extension(ResourceLocation tier,ResourceLocation extension) {
        return !lot(tier) || ("monarchslegacy".equals(extension.getNamespace())
            && EXTENSIONS.get(tier.getPath()).contains(extension.getPath()));
    }

    public static Map<String,ResidenceUpgrade> upgrades(ResidenceTier tier,Map<String,ResidenceUpgrade> existing) {
        var result = new LinkedHashMap<String,ResidenceUpgrade>();
        for (var entry : existing.entrySet()) {
            String track = entry.getKey();
            ResidenceUpgrade defaults = entry.getValue();
            int base = switch (track) {
                case "radius" -> tier.radius();
                case "height" -> tier.height();
                case "depth" -> tier.depth();
                default -> 0;
            };
            if (base == 0) { result.put(track,defaults); continue; }
            int step = track.equals("radius") ? 16 : track.equals("height") ? 12 : 8;
            var levels = new ArrayList<ResidenceUpgrade.Level>();
            for (var previous : defaults.levels()) {
                levels.add(new ResidenceUpgrade.Level(base+step*(levels.size()+1),previous.price()));
            }
            result.put(track,new ResidenceUpgrade(defaults.order(),levels));
        }
        return result;
    }

    public static Map<String,ResidenceUpgrade> upgradesFor(RegistryAccess access,ResourceLocation id,
            Map<String,ResidenceUpgrade> defaults) {
        if (!lot(id)) return defaults;
        return HousingService.tier(access,id).map(tier -> upgrades(tier,defaults)).orElse(defaults);
    }

    public static void bind(ServerPlayer player,ItemStack stack) {
        HousingService.home(player).filter(home -> lot(home.tier())).ifPresent(home -> {
            var current = stack.get(DataComponents.CUSTOM_DATA);
            CompoundTag data = current == null ? new CompoundTag() : current.copyTag();
            data.putString(KEY_TIER,home.tier().toString());
            data.putInt(KEY_SLOT,home.slot());
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            stack.set(DataComponents.CUSTOM_NAME,Component.translatable("housing.shadowrelease.estate_key",
                Component.translatable(HousingService.tierKey(home.tier()))));
        });
    }

    public static boolean wrongLot(ServerPlayer player,ItemStack stack) {
        if (!stack.has(SGDataComponents.RESIDENCE_KEY.get())) return false;
        var value=stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag data=value==null?new CompoundTag():value.copyTag();
        var owned=HousingService.home(player);
        if (owned.isEmpty() || !lot(owned.get().tier())) return data.contains(KEY_TIER);
        var home=owned.get();
        return !data.getString(KEY_TIER).equals(home.tier().toString())
            || !data.contains(KEY_SLOT) || data.getInt(KEY_SLOT)!=home.slot();
    }
}
