package local.seoulvisualprobe;

import com.monarchslegacy.core.travel.TravelNetwork;
import com.monarchslegacy.worldgen.city.DistrictKind;
import com.monarchslegacy.worldgen.city.Core;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.SeoulCity;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

final class WorldChecks {
    private WorldChecks() {}

    static void survey(ServerLevel level, SeoulCity.Located city) {
        var known = new LinkedHashMap<String, BlockPos>();
        known.put("association", city.association());
        known.put("hospital", city.centres(DistrictKind.HOSPITAL).getFirst());
        known.put("trade", city.centres(DistrictKind.COMMERCIAL).getFirst());
        known.put("homes", city.centres(DistrictKind.RESIDENTIAL).getFirst());
        city.net().ifPresent(layout -> {
            var buildings = SeoulQuarters.audit(layout).stream().filter(SeoulQuarters.Placed::street).toList();
            var cafes = buildings.stream().filter(building -> building.shops().stream().map(s -> s.toLowerCase(Locale.ROOT))
                .anyMatch(s -> s.contains("cafe") || s.contains("coffee"))).toList();
            var homes = SeoulQuarters.audit(layout).stream()
                .filter(b -> b.building().startsWith("APARTMENT/") || b.building().startsWith("MODERN_VILLA/")
                    || b.building().startsWith("MIXED_USE/")
                        && layout.islet(b.islet()).map(i -> i.quarter().startsWith("residential#")).orElse(false))
                .toList();
            System.out.printf("VISUAL_PLAN streetside=%d cafes=%d homes=%d keys=%s%n", buildings.size(), cafes.size(),
                homes.size(), buildings.stream().map(b -> b.building().split("/", 2)[0]).distinct().toList());
            locations("cafe", known.get("trade"), cafes, layout, known);
            locations("home", known.get("homes"), homes, layout, known);
            locations("night", known.get("trade"), buildings.stream()
                .filter(b -> b.building().startsWith("HONGDAE_")).toList(), layout, known);
            var stops = TravelNetwork.seoul(level.getServer()).orElseThrow().stops();
            for (var stop : stops.stream()
                     .sorted(Comparator.comparingDouble(s -> horizontal(s.arrival(), known.get("homes")))).limit(3).toList()) {
                System.out.printf("VISUAL_STOP pos=%s id=%s line=%s facing=%.0f%n",
                    stop.arrival().toShortString(), stop.id(), stop.line(), stop.yaw());
            }
            if (!stops.isEmpty()) known.put("stop", stops.stream()
                .min(Comparator.comparingDouble(s -> horizontal(s.arrival(), known.get("homes"))))
                .orElseThrow().arrival());
            known.put("outside", new BlockPos(layout.bounds().minX() - 150, layout.ground(), layout.bounds().minZ() - 150));
        });
        boolean expectDecor = Boolean.getBoolean("seoulvisualprobe.expectDecor");
        int total = 0;
        for (var point : known.entrySet()) {
            BlockPos center = point.getValue();
            System.out.printf("VISUAL_ANCHOR %s %s%n", point.getKey(), center.toShortString());
            total += scan(level, point.getKey(), center, true);
        }
        require(expectDecor ? total > 0 : total == 0, "Generated decoration coverage");
        city.net().flatMap(layout -> layout.parcel("hospital")).ifPresent(parcel -> pedestrianRoute(level, parcel));
        registry(level);
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        return (double)(a.getX() - b.getX()) * (a.getX() - b.getX())
            + (double)(a.getZ() - b.getZ()) * (a.getZ() - b.getZ());
    }

    private static void locations(String kind, BlockPos near, List<SeoulQuarters.Placed> buildings,
                                  com.monarchslegacy.worldgen.city.net.CityLayout layout, Map<String, BlockPos> known) {
        var sorted = new ArrayList<>(buildings);
        sorted.sort(Comparator.comparingDouble(b -> horizontal(new BlockPos(b.x(), 0, b.z()), near)));
        for (var place : sorted.stream().limit(6).toList()) {
            Frame frame = new Frame(place.x(), place.z(), place.sizeX(), place.sizeZ(), place.front());
            int x = frame.x(frame.width() / 2, 0);
            int z = frame.z(frame.width() / 2, 0);
            BlockPos anchor = new BlockPos(x, layout.groundY(x, z) + 1, z);
            System.out.printf("VISUAL_SITE %s at=%s front=%s width=%d shops=%s quarter=%s%n",
                kind, anchor.toShortString(), place.front().getName(), frame.width(), place.shops(),
                layout.islet(place.islet()).map(islet -> islet.quarter()).orElse("?"));
            known.putIfAbsent(kind, anchor);
        }
    }

    static void scene(ServerLevel level, String name, BlockPos center) {
        scan(level, name, center, false);
    }

    private static void pedestrianRoute(ServerLevel level, com.monarchslegacy.worldgen.city.net.Parcel parcel) {
        for (int z = (parcel.z() - 3) >> 4; z <= (parcel.z() + parcel.sizeZ() + 2) >> 4; z++) {
            for (int x = (parcel.x() - 3) >> 4; x <= (parcel.x() + parcel.sizeX() + 2) >> 4; x++) {
                level.getChunk(x, z);
            }
        }
        var villager = EntityType.VILLAGER.create(level);
        if (villager == null) throw new IllegalStateException("Could not create walking fixture");
        villager.setOnGround(true);
        var canvas = parcel.lot().canvas();
        var street = parcel.frontMiddle().relative(parcel.front(), 2);
        var start = street.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, street.getX(), street.getZ()));
        var staff = canvas.staff().getFirst();
        path(villager, "hospital-staff", start, parcel.point(staff.u(), staff.y(), staff.v()), 1);
        int[] step = Core.doorstep((canvas.width - 1) / 2, (9 + canvas.depth - 3) / 2 - 3, Direction.NORTH, 2);
        path(villager, "hospital-stairs", parcel.point(step[0], 1, step[1]), parcel.point(step[0], 6, step[1]), 0);
    }

    private static void path(Villager walker, String label, BlockPos from, BlockPos to, int tolerance) {
        walker.setPos(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        var path = walker.getNavigation().createPath(to, tolerance);
        boolean reachable = path != null && path.canReach();
        System.out.printf("VISUAL_PATH %s from=[%s] to=[%s] reachable=%b nodes=%d%n",
            label, from.toShortString(), to.toShortString(), reachable, path == null ? 0 : path.getNodeCount());
        require(reachable, label);
    }

    private static int scan(ServerLevel level, String name, BlockPos center, boolean load) {
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, BlockPos> examples = new HashMap<>();
        int chunks = 0;
        int chunkX = center.getX() >> 4;
        int chunkZ = center.getZ() >> 4;
        var pos = new BlockPos.MutableBlockPos();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - 8);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 38);
        for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
            for (int x = chunkX - 1; x <= chunkX + 1; x++) {
                ChunkAccess chunk = load ? level.getChunk(x, z) : level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                chunks++;
                for (int dz = 0; dz < 16; dz++) {
                    for (int dx = 0; dx < 16; dx++) {
                        for (int y = minY; y <= maxY; y++) {
                            pos.set((x << 4) + dx, y, (z << 4) + dz);
                            var state = chunk.getBlockState(pos);
                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                            if (id.getNamespace().equals("seoulvisuals")) {
                                String key = id.getPath();
                                if (state.getValue(BlockStateProperties.LIT)) key += ":lit";
                                counts.merge(key, 1, Integer::sum);
                                examples.putIfAbsent(key, pos.immutable());
                            } else if (state.is(Blocks.BIRCH_HANGING_SIGN) || state.is(Blocks.BIRCH_WALL_SIGN)) {
                                if (level.getBlockEntity(pos) instanceof SignBlockEntity sign && sign.isWaxed()
                                    && sign.getFrontText().getMessage(0, false).equals(sign.getBackText().getMessage(0, false))) {
                                    var message = sign.getFrontText().getMessage(0, false).getContents();
                                    if (message instanceof TranslatableContents text && text.getKey().startsWith("sign.seoulvisuals.")) {
                                        counts.merge(text.getKey(), 1, Integer::sum);
                                        examples.putIfAbsent(text.getKey(), pos.immutable());
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        System.out.printf("VISUAL_CENSUS %s chunks=%d counts=%s examples=%s%n", name, chunks, counts, new TreeMap<>(examples));
        if (name.equals("outside") && !counts.isEmpty()) throw new IllegalStateException("Decoration outside Seoul");
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    private static void registry(ServerLevel level) {
        var keys = BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.getNamespace().equals("seoulvisuals")).sorted().toList();
        if (keys.isEmpty()) return;
        BlockPos first = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 12);
        for (var id : keys) {
            var block = BuiltInRegistries.BLOCK.get(id);
            var state = block.defaultBlockState();
            BlockPos support = state.isAir() || id.getPath().equals("tactile_tile") || id.getPath().equals("window_blind")
                ? first.below() : first.south();
            if (!level.getBlockState(first).isAir() || !level.getBlockState(support).isAir()) throw new IllegalStateException("Fixture is occupied");
            level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(first, state);
            require(state.canSurvive(level, first), id + " attachment");
            require(state.getCollisionShape(level, first).isEmpty(), id + " collision");
            require(!state.getShape(level, first).isEmpty(), id + " selection");
            require(state.getFluidState().isEmpty(), id + " fluid");
            var drops = Block.getDrops(state, level, first, null);
            require(drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == 1, id + " drops");
            if (id.getPath().equals("entry_light") || id.getPath().equals("window_blind")) {
                level.setDayTime(17000);
                state.tick(level, first, level.random);
                require(level.getBlockState(first).getValue(BlockStateProperties.LIT), id + " night");
                level.setDayTime(6000);
                level.getBlockState(first).tick(level, first, level.random);
                require(!level.getBlockState(first).getValue(BlockStateProperties.LIT), id + " day");
            }
            level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
            require(level.getBlockState(first).isAir(), id + " support removal");
            require(level.getRecipeManager().byKey(id).isPresent(), id + " recipe");
            require(!new ItemStack(block).isEmpty(), id + " item");
        }
        System.out.printf("VISUAL_BLOCKS %d registered items, drops, attachment, light and recipes%n", keys.size());
    }

    private static void require(boolean valid, String label) {
        if (!valid) throw new IllegalStateException(label);
    }
}
