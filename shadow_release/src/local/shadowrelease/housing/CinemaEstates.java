package local.shadowrelease.housing;

import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceUpgrade;
import com.monarchslegacy.item.SGDataComponents;
import com.monarchslegacy.network.payload.HousingOpenPayload;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class CinemaEstates {
    private static final List<Lot> LOTS = List.of(
        new Lot("hongdae", "vegetable"),
        new Lot("seongsu", "library"),
        new Lot("yeouido", "garage"),
        new Lot("yeonnam", "garden"),
        new Lot("hangang", "pool"),
        new Lot("cinema_tower", "dojo"),
        new Lot("bukchon", "koi_pond")
    );
    public static final List<String> ORDER = LOTS.stream().map(Lot::key).toList();
    public static final String LEGACY_PLOT = "shadowrelease:legacy_plot";
    public static final String BUILT_RADIUS = "shadowrelease:built_radius";
    public static final String HOUSE_MIN = "shadowrelease:house_min";
    public static final String HOUSE_MAX = "shadowrelease:house_max";
    private static final String NAMESPACE = "shadowrelease";
    private static final String KEY_TIER = "shadowrelease_estate";
    private static final String KEY_SLOT = "shadowrelease_estate_slot";

    private record Lot(String key, String extension) {}

    private CinemaEstates() {}

    public static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE,key);
    }

    public static boolean lot(ResourceLocation key) {
        return key != null && key.getNamespace().equals(NAMESPACE) && ORDER.contains(key.getPath());
    }

    public static boolean active(RegistryAccess access) {
        return ORDER.stream().allMatch(key -> HousingService.tier(access,id(key)).isPresent());
    }

    public static Map<ResourceLocation,ResidenceTier> catalog(Map<ResourceLocation,ResidenceTier> registered) {
        if (!ORDER.stream().map(CinemaEstates::id).allMatch(registered::containsKey)) return registered;
        Map<ResourceLocation,ResidenceTier> ordered=new LinkedHashMap<>();
        for (String key:ORDER) ordered.put(id(key),CinemaFronts.compact(registered.get(id(key))));
        return ordered;
    }

    public static Optional<ResourceLocation> requiredLot(ResourceLocation extension) {
        if (!"monarchslegacy".equals(extension.getNamespace())) return Optional.empty();
        return LOTS.stream().filter(lot -> lot.extension().equals(extension.getPath()))
            .map(lot -> id(lot.key())).findFirst();
    }

    public static boolean extension(ResourceLocation tier, ResourceLocation extension) {
        if (!lot(tier)) return true;
        int current = ORDER.indexOf(tier.getPath());
        return requiredLot(extension).filter(required -> ORDER.indexOf(required.getPath()) <= current).isPresent();
    }

    public static Map<String,ResidenceUpgrade> upgrades(ResidenceTier tier,Map<String,ResidenceUpgrade> existing) {
        return upgrades(tier, existing, 0, 0);
    }

    public static Map<String, ResidenceUpgrade> upgrades(ResidenceTier tier, Map<String, ResidenceUpgrade> existing,
            int radiusLevel, int builtRadius) {
        var result = new LinkedHashMap<String,ResidenceUpgrade>();
        for (var entry : existing.entrySet()) {
            String track = entry.getKey();
            ResidenceUpgrade defaults = entry.getValue();
            int base = switch (track) {
                case "radius" -> Math.max(tier.radius(), builtRadius - 16 * radiusLevel);
                case "height" -> tier.height();
                case "depth" -> tier.depth();
                default -> 0;
            };
            if (base == 0) { result.put(track,defaults); continue; }
            int step = track.equals("radius") ? 16 : track.equals("height") ? 12 : 8;
            var levels = new ArrayList<ResidenceUpgrade.Level>();
            for (var previous : defaults.levels()) {
                int limit = track.equals("radius") ? ResidenceTier.MAX_RADIUS : track.equals("height")
                    ? ResidenceTier.MAX_HEIGHT : ResidenceTier.MAX_DEPTH;
                int value = Math.min(limit, base + step * (levels.size() + 1));
                levels.add(new ResidenceUpgrade.Level(value,previous.price()));
            }
            result.put(track,new ResidenceUpgrade(defaults.order(),levels));
        }
        return result;
    }

    public static boolean legacyPlot(ResidenceData.Home home) {
        return home.plan() < CinemaTerrain.PLAN && (home.built() > 0 || home.placed().isPresent() || !home.sites().isEmpty());
    }

    public static Optional<ResidenceTier> plotTier(RegistryAccess access, ResourceLocation id, boolean legacy) {
        return legacy ? CinemaFronts.originalTier(access, id) : HousingService.tier(access, id);
    }

    public static Optional<HousingRules.Plot> plot(RegistryAccess access, ResidenceData.Home home) {
        int radius = reservedRadius(access, home);
        return plotTier(access, home.tier(), legacyPlot(home)).map(tier -> {
            var grown = HousingRules.Plot.of(tier, home.levels(),
                upgrades(tier, HousingService.upgrades(access), home.level("radius"), radius));
            return preserveRadius(grown, radius);
        });
    }

    public static HousingRules.Plot preserveRadius(HousingRules.Plot plot, int reservedRadius) {
        return new HousingRules.Plot(Math.max(plot.radius(), reservedRadius), plot.height(), plot.depth());
    }

    private static int reservedRadius(RegistryAccess access, ResidenceData.Home home) {
        int house = CinemaAnnexes.installed(access, home).map(bounds -> bounds.radius() + 2).orElse(0);
        int radius = Math.max(home.built(), house);
        if (home.extensions().isEmpty()) return radius;
        int works = CinemaAnnexes.sites(home, plotTier(access, home.tier(), legacyPlot(home)), HousingService.extensions(access))
            .values().stream().mapToInt(site -> site.requiredRadius()).max().orElse(0);
        return Math.max(radius, works);
    }

    public static Map<String, ResidenceUpgrade> upgradesFor(RegistryAccess access, ResidenceData.Home home,
            Map<String, ResidenceUpgrade> defaults) {
        if (!lot(home.tier())) return defaults;
        return plotTier(access, home.tier(), legacyPlot(home))
            .map(tier -> upgrades(tier, defaults, home.level("radius"), reservedRadius(access, home))).orElse(defaults);
    }

    public static HousingOpenPayload withPlot(HousingOpenPayload payload, RegistryAccess access, ResidenceData.Home home) {
        var levels = new ArrayList<>(payload.levels());
        levels.add(LEGACY_PLOT + ":" + (legacyPlot(home) ? 1 : 0));
        levels.add(BUILT_RADIUS + ":" + reservedRadius(access, home));
        var sites = new ArrayList<>(payload.extensions());
        var catalogue = HousingService.extensions(access);
        CinemaAnnexes.sites(home, plotTier(access, home.tier(), legacyPlot(home)), catalogue).forEach((id, site) -> {
            if (home.site(id).isEmpty()) sites.add(HousingOpenPayload.site(id.toString(), site.anchorX(), site.anchorZ(), 0));
        });
        CinemaAnnexes.installed(access, home).ifPresent(box -> {
            sites.add(HousingOpenPayload.site(HOUSE_MIN, box.minX(), box.minZ(), 0));
            sites.add(HousingOpenPayload.site(HOUSE_MAX, box.maxX(), box.maxZ(), 0));
        });
        return new HousingOpenPayload(payload.vendor(), payload.factor(), payload.district(), payload.owned(), levels, sites);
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
