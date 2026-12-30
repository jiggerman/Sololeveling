package local.shadowrelease.housing;

import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceExtensions;
import com.monarchslegacy.core.housing.ResidenceTier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

public final class CinemaAnnexes {
    private static final int GAP = 2;

    private CinemaAnnexes() {}

    public record Bounds(int minX, int minZ, int maxX, int maxZ) {
        public int radius() {
            return Math.max(Math.max(Math.abs(minX), Math.abs(maxX)), Math.max(Math.abs(minZ), Math.abs(maxZ)));
        }

        boolean tooClose(ResidenceExtension candidate) {
            return candidate.anchorX() <= maxX + GAP && candidate.anchorX() + candidate.width() - 1 >= minX - GAP
                && candidate.anchorZ() <= maxZ + GAP && candidate.anchorZ() + candidate.depth() - 1 >= minZ - GAP;
        }
    }

    public static Optional<Bounds> installed(RegistryAccess access, ResidenceData.Home home) {
        return home.placed().flatMap(placed -> {
            var source = CinemaFronts.source(placed.building());
            String path = source.getPath();
            if (!source.getNamespace().equals("shadowrelease") || !path.startsWith("cinema/")) return Optional.empty();
            return CinemaFronts.originalTier(access, CinemaEstates.id(path.substring("cinema/".length())))
                .map(tier -> CinemaFronts.oriented(placed.building()) ? CinemaFronts.compact(tier) : tier)
                .flatMap(ResidenceTier::size)
                .map(size -> new Bounds(placed.origin().getX(), placed.origin().getZ(),
                    placed.origin().getX() + size.getX() - 1, placed.origin().getZ() + size.getZ() - 1));
        });
    }

    public static Map<ResourceLocation, ResidenceExtension> sites(ResidenceData.Home home, Optional<ResidenceTier> tier,
            Map<ResourceLocation, ResidenceExtension> catalogue) {
        var result = new LinkedHashMap<ResourceLocation, ResidenceExtension>();
        for (var id : home.extensions()) {
            var extension = catalogue.get(id);
            if (extension == null) continue;
            Optional<ResidenceExtension> placed = home.site(id).map(site -> anchor(extension, site.x(), site.z()))
                .or(() -> ResidenceExtensions.legacySite(tier, id, extension));
            placed.ifPresent(site -> result.put(id, site));
        }
        return result;
    }

    public static Map<ResourceLocation, ResidenceExtension> offers(ResourceLocation lot, ResidenceTier prospective,
            Optional<Bounds> installed, Map<ResourceLocation, ResidenceExtension> catalogue,
            Map<ResourceLocation, ResidenceExtension> sites, Predicate<ResourceLocation> owned) {
        var bounds = new ArrayList<Bounds>();
        prospective.footprint().ifPresent(footprint -> bounds.add(new Bounds(footprint[0], footprint[1], footprint[2], footprint[3])));
        installed.filter(box -> !bounds.contains(box)).ifPresent(bounds::add);
        sites.values().forEach(site -> bounds.add(new Bounds(site.anchorX(), site.anchorZ(),
            site.anchorX() + site.width() - 1, site.anchorZ() + site.depth() - 1)));
        var offers = new LinkedHashMap<ResourceLocation, ResidenceExtension>();
        catalogue.forEach((id, extension) -> {
            if (owned.test(id)) {
                offers.put(id, sites.getOrDefault(id, extension));
            } else if (CinemaEstates.extension(lot, id)) {
                nearest(extension, bounds).ifPresent(site -> offers.put(id, site));
            }
        });
        return offers;
    }

    public static ResidenceExtension anchor(ResidenceExtension extension, int x, int z) {
        return new ResidenceExtension(extension.order(), extension.price(), x, z,
            extension.width(), extension.depth(), extension.height(), extension.base());
    }

    private static Optional<ResidenceExtension> nearest(ResidenceExtension extension, List<Bounds> reserved) {
        int w = extension.width();
        int d = extension.depth();
        var xs = new ArrayList<>(List.of(-w / 2, -w - GAP, GAP + 1));
        var zs = new ArrayList<>(List.of(-d / 2, extension.anchorZ()));
        for (var box : reserved) {
            xs.add(box.minX() - GAP - w);
            xs.add(box.maxX() + GAP + 1);
            zs.add(box.minZ() - GAP - d);
            zs.add(box.maxZ() + GAP + 1);
        }
        ResidenceExtension best = null;
        int bestRadius = ResidenceTier.MAX_RADIUS;
        long bestDistance = Long.MAX_VALUE;
        for (int z : zs) {
            for (int x : xs) {
                var candidate = anchor(extension, x, z);
                int radius = candidate.requiredRadius();
                if (radius > bestRadius || candidate.covers(0, 0)
                    || reserved.stream().anyMatch(box -> box.tooClose(candidate))) continue;
                // Keep a direct lawn approach from the exit, preferring the smallest expansion.
                long dx = 2L * x + w - 1;
                long dz = 2L * z + d - 1 - 10;
                long distance = dx * dx + dz * dz;
                if (radius < bestRadius || distance < bestDistance) {
                    best = candidate;
                    bestRadius = radius;
                    bestDistance = distance;
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
