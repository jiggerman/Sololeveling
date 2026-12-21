package local.seouldiagnostic;

import com.monarchslegacy.worldgen.city.CampusBuilder;
import com.monarchslegacy.worldgen.city.Core;
import com.monarchslegacy.worldgen.city.DistrictKind;
import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.SeoulCity;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Parcel;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.seoul.SeoulNetPiece;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@Mod(value = "seouldiagnostic", dist = Dist.CLIENT)
public class Sample {
    private static final int AIR_BELOW = 12;
    private static final int MIN_PATCH_AREA = 40;
    private static final Comparator<BlockPos> POSITION = Comparator.comparingInt((BlockPos pos) -> pos.getY())
        .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ);

    private final CameraCapture capture = new CameraCapture(System.getProperty("seouldiagnostic.camera", ""));
    private boolean started;
    private volatile boolean sampled;
    private int settledTicks;

    public Sample() {
        if (!Boolean.getBoolean("seouldiagnostic.enabled")
                || !Files.isRegularFile(Path.of("seoul-test-profile"))) return;
        NeoForge.EVENT_BUS.addListener(this::createWorld);
        NeoForge.EVENT_BUS.addListener(this::initializeEra);
        NeoForge.EVENT_BUS.addListener(this::sample);
    }

    private void createWorld(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (started && client.screen instanceof BackupConfirmScreen screen
                && client.getLevelSource().levelExists("SeoulTest")) {
            for (var child : screen.children()) {
                if (child instanceof Button button
                        && button.getMessage().getContents() instanceof TranslatableContents text
                        && text.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    button.onPress();
                    return;
                }
            }
        }
        if (sampled && client.player != null && client.screen == null) {
            boolean finished = capture.requested() ? capture.tick(client) : ++settledTicks >= 200;
            if (finished && !Boolean.getBoolean("seouldiagnostic.stay")) client.stop();
        }
        if (started || !(client.screen instanceof TitleScreen title)) return;
        started = true;
        if (client.getLevelSource().levelExists("SeoulTest")) {
            client.createWorldOpenFlows().openWorld("SeoulTest", () -> client.setScreen(title));
            return;
        }
        client.createWorldOpenFlows().createFreshLevel("SeoulTest",
            new LevelSettings("SeoulTest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT),
            new WorldOptions(Long.getLong("seouldiagnostic.seed", 170079L), true, false),
            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getOptional(ResourceLocation.parse(
                System.getProperty("seouldiagnostic.preset", "monarchslegacy:seoul"))).orElseThrow().createWorldDimensions(),
            title);
    }

    private void initializeEra(ServerAboutToStartEvent event) {
        if (!Boolean.getBoolean("seouldiagnostic.legacy") || Boolean.getBoolean("seouldiagnostic.reload")) return;
        var dataDir = event.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        var eraFile = dataDir.resolve("monarchslegacy_seoul_era.dat");
        if (Files.exists(eraFile)) throw new IllegalStateException("Expected a fresh synthetic world for LEGACY");
        var data = new CompoundTag();
        data.putString("era", "legacy");
        var root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        try {
            Files.createDirectories(dataDir);
            NbtIo.writeCompressed(root, eraFile);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void sample(ServerStartedEvent event) {
        var server = event.getServer();
        var level = server.overworld();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "sg seoul");
        var city = SeoulCity.locate(server).orElseThrow();
        if (city.era().id().equals("legacy") != Boolean.getBoolean("seouldiagnostic.legacy")) {
            throw new IllegalStateException("Unexpected Seoul era " + city.era());
        }
        if (Boolean.getBoolean("seouldiagnostic.preservation")) checkPreservation(level, city.association());
        var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
        System.out.printf("SEOUL_WORLD %d %s %s %s %s%n", level.getSeed(), level.dimension().location(), city.era(), city.site(), generator.generatorSettings().unwrapKey().orElseThrow().location());
        System.out.printf("SEOUL_MODS seoulgenfix=%s shadowrelease=%s%n", version("seoulgenfix"), version("shadowrelease"));
        CityLayout layout = city.net().orElse(null);
        var points = positions("point");
        var areas = positions("area");
        var order = surveyChunks(points, areas);
        boolean targeted = !order.isEmpty();
        var targets = new LinkedHashMap<String, BlockPos>();
        targets.put("association", city.association());
        for (var kind : new DistrictKind[]{DistrictKind.HOSPITAL, DistrictKind.COMMERCIAL, DistrictKind.RESIDENTIAL, DistrictKind.RIVER}) {
            var centres = city.centres(kind);
            System.out.printf("SEOUL_CENTRES %s %s%n", kind, centres.stream().limit(5).map(BlockPos::toShortString).toList());
            centres.stream().findFirst().ifPresent(pos -> targets.put(kind.name(), pos));
        }
        city.net().ifPresent(net -> net.parcels().stream()
            .filter(p -> p.key().contains("hospital") || p.key().contains("association"))
            .forEach(p -> System.out.printf("SEOUL_PARCEL %s %s %d %d %s%n", p.key(), p.frontMiddle().toShortString(), p.sizeX(), p.sizeZ(), p.front())));
        for (var target : targets.entrySet()) {
            var chunk = new ChunkPos(target.getValue());
            System.out.printf("SEOUL_ANCHOR %s %s %s%n", target.getKey(), target.getValue().toShortString(), chunk);
            if (!targeted) addNearby(order, chunk);
        }
        var parcels = city.net().stream().flatMap(net -> net.parcels().stream())
            .filter(p -> targeted ? order.stream().anyMatch(chunk -> overlaps(p, chunk)) :
                p.key().equals("hospital") || p.key().equals("association") || p.key().equals("association_plaza"))
            .toList();
        if (!targeted) {
            for (var parcel : parcels) {
                var a = new ChunkPos(new BlockPos(parcel.x() - 16, 0, parcel.z() - 16));
                var b = new ChunkPos(new BlockPos(parcel.x() + parcel.sizeX() + 15, 0, parcel.z() + parcel.sizeZ() + 15));
                ChunkPos.rangeClosed(a, b).forEach(order::add);
            }
        }
        var route = new ArrayList<>(order);
        if (Boolean.getBoolean("seouldiagnostic.reverse")) Collections.reverse(route);
        var suspended = new HashSet<BlockPos>();
        long startedAt = System.nanoTime();
        var stateIds = new IdentityHashMap<BlockState, byte[]>();
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var pos : route) {
            var chunk = level.getChunk(pos.x, pos.z);
            var watched = new BlockPos.MutableBlockPos();
            var hash = sha256();
            int candidates = 0;
            int stairs = 0;
            int floorAir = 0;
            String firstFloorAir = "-";
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
                    if (targeted && layout != null) {
                        var plan = layout.sample(x, z);
                        if (isDryFloor(plan.kind()) && chunk.getBlockState(watched.set(x, plan.y(), z)).isAir()) {
                            if (++floorAir == 1) firstFloorAir = "[" + watched.toShortString() + "] " + plan.kind();
                        }
                    }
                    int highest = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, Math.floorMod(x, 16), Math.floorMod(z, 16));
                    int bottom = chunk.getMinBuildHeight();
                    hash.update((bottom + ":" + highest + "\n").getBytes(StandardCharsets.UTF_8));
                    for (int y = bottom; y <= highest; y++) {
                        var state = chunk.getBlockState(watched.set(x, y, z));
                        hash.update(stateIds.computeIfAbsent(state, s -> (s + "\n").getBytes(StandardCharsets.UTF_8)));
                        if (state.getBlock() instanceof StairBlock) stairs++;
                        if (y - AIR_BELOW < bottom || (!state.is(Blocks.DIRT) && !state.is(Blocks.GRASS_BLOCK))) continue;
                        boolean air = true;
                        for (int d = 1; d <= AIR_BELOW && air; d++) {
                            air = chunk.getBlockState(watched.set(x, y - d, z)).isAir();
                        }
                        if (air) {
                            candidates++;
                            suspended.add(watched.set(x, y, z).immutable());
                        }
                    }
                }
            }
            var designs = chunk.getAllStarts().values().stream().flatMap(start -> start.getPieces().stream())
                .filter(SeoulNetPiece.class::isInstance).map(p -> ((SeoulNetPiece)p).design()).toList();
            var references = chunk.getAllReferences().entrySet().stream().filter(entry -> !entry.getValue().isEmpty())
                .map(entry -> structures.getKey(entry.getKey())).filter(key -> key != null && key.getPath().startsWith("seoul_"))
                .sorted().toList();
            System.out.printf("SEOUL_CHUNK %d %d %s %s stairs=%d suspended=%d starts=%s seoul_refs=%s floor_air=%d first=%s%n",
                pos.x, pos.z, chunk.getPersistedStatus(), HexFormat.of().formatHex(hash.digest()), stairs, candidates, designs,
                references, floorAir, firstFloorAir);
        }
        for (var parcel : parcels) {
            checkParcel(level, parcel, order);
            if (!targeted && parcel.key().equals("hospital")) checkHospitalRoute(level, parcel);
            if (parcel.key().equals("campus")) TemplateAudit.report(level, parcel, CampusBuilder.Grounds.CAMPUS, order);
            if (parcel.key().equals("palace")) TemplateAudit.report(level, parcel, CampusBuilder.Grounds.PALACE, order);
        }
        for (int[] point : points) {
            reportPoint(level, city, layout, new BlockPos(point[0], point[1], point[2]));
        }
        reportSuspended(city, suspended, order);
        System.out.printf("SEOUL_SAMPLE_PASS chunks=%d parcels=%d columns=%d elapsed_ms=%d%n",
            route.size(), parcels.size(), suspended.size(), (System.nanoTime() - startedAt) / 1_000_000);
        server.saveEverything(true, true, true);
        sampled = true;
    }

    private static List<int[]> positions(String name) {
        String text = System.getProperty("seouldiagnostic." + name, "");
        if (text.isEmpty()) return List.of();
        return Arrays.stream(text.split(";"))
            .map(row -> Arrays.stream(row.split(",")).mapToInt(Integer::parseInt).toArray()).toList();
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion().toString()).orElse("-");
    }

    static Set<ChunkPos> surveyChunks(List<int[]> points, List<int[]> areas) {
        var order = new LinkedHashSet<ChunkPos>();
        for (int[] point : points) addNearby(order, new ChunkPos(new BlockPos(point[0], point[1], point[2])));
        for (int[] area : areas) {
            var first = new ChunkPos(new BlockPos(Math.min(area[0], area[2]), 0, Math.min(area[1], area[3])));
            var last = new ChunkPos(new BlockPos(Math.max(area[0], area[2]), 0, Math.max(area[1], area[3])));
            ChunkPos.rangeClosed(first, last).forEach(order::add);
        }
        return order;
    }

    private static void addNearby(Set<ChunkPos> order, ChunkPos center) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) order.add(new ChunkPos(center.x + dx, center.z + dz));
        }
    }

    private static boolean overlaps(Parcel parcel, ChunkPos chunk) {
        return parcel.x() <= chunk.getMaxBlockX() && parcel.x() + parcel.sizeX() > chunk.getMinBlockX()
            && parcel.z() <= chunk.getMaxBlockZ() && parcel.z() + parcel.sizeZ() > chunk.getMinBlockZ();
    }

    private static boolean isDryFloor(SurfaceKind kind) {
        return kind != SurfaceKind.NONE && kind != SurfaceKind.EDGE && kind != SurfaceKind.WATER && kind != SurfaceKind.BRIDGE;
    }

    private static void reportPoint(ServerLevel level, SeoulCity.Located city, CityLayout layout, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, Math.floorMod(pos.getX(), 16), Math.floorMod(pos.getZ(), 16));
        String type = city.quarterAt(pos.getX(), pos.getZ()).orElse("-");
        var planned = layout == null ? null : layout.sample(pos.getX(), pos.getZ());
        var column = new LinkedHashMap<Integer, BlockState>();
        BlockState previous = null;
        for (int y = Math.max(chunk.getMinBuildHeight(), height - 32); y <= height; y++) {
            BlockState current = chunk.getBlockState(pos.atY(y));
            if (current != previous) column.put(y, current);
            previous = current;
        }
        System.out.printf("SEOUL_POINT xyz=[%s] chunk=%s status=%s quarter=%s point=%s surface=%d plan=%s transitions=%s%n",
            pos.toShortString(), chunk.getPos(), chunk.getPersistedStatus(), type, chunk.getBlockState(pos), height,
            planned == null ? "-" : planned.kind() + "/" + planned.y(), column);
    }

    private static void checkPreservation(ServerLevel level, BlockPos association) {
        var anchor = association.atY(level.getMaxBuildHeight() - 12);
        var sign = anchor.above();
        var chest = anchor.east(3);
        String text = "SOL-01 контроль";
        if (!Boolean.getBoolean("seouldiagnostic.reload")) {
            level.setBlockAndUpdate(anchor, Blocks.GOLD_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(sign, Blocks.OAK_SIGN.defaultBlockState());
            level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            var board = (SignBlockEntity) level.getBlockEntity(sign);
            board.setText(board.getFrontText().setMessage(0, Component.literal(text)), true);
            ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.STICK, 7));
        }
        if (!level.getBlockState(anchor).is(Blocks.GOLD_BLOCK)
                || !(level.getBlockEntity(sign) instanceof SignBlockEntity board)
                || !board.getFrontText().getMessage(0, false).getString().equals(text)
                || !(level.getBlockEntity(chest) instanceof ChestBlockEntity container)
                || !container.getItem(0).is(Items.STICK) || container.getItem(0).getCount() != 7) {
            throw new IllegalStateException("Synthetic block, sign or chest contents did not survive at " + anchor);
        }
        System.out.printf("SEOUL_PRESERVATION_PASS reload=%s xyz=[%s]%n",
            Boolean.getBoolean("seouldiagnostic.reload"), anchor.toShortString());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<Set<BlockPos>> patches(Set<BlockPos> candidates) {
        var remaining = new HashSet<>(candidates);
        var patches = new ArrayList<Set<BlockPos>>();
        while (!remaining.isEmpty()) {
            var first = remaining.iterator().next();
            remaining.remove(first);
            var queue = new ArrayDeque<BlockPos>();
            var patch = new HashSet<BlockPos>();
            queue.add(first);
            while (!queue.isEmpty()) {
                var point = queue.removeFirst();
                patch.add(point);
                for (var adjacent : List.of(point.north(), point.south(), point.west(), point.east())) {
                    if (remaining.remove(adjacent)) queue.addLast(adjacent);
                }
            }
            if (patch.size() >= MIN_PATCH_AREA) patches.add(patch);
        }
        patches.sort(Comparator.comparing(patch -> Collections.min(patch, POSITION), POSITION));
        return patches;
    }

    private void reportSuspended(SeoulCity.Located city, Set<BlockPos> candidates, Set<ChunkPos> observed) {
        for (var patch : patches(candidates)) {
            var first = Collections.min(patch, POSITION);
            var box = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(patch).orElseThrow();
            long count = patch.stream().map(ChunkPos::new).distinct().count();
            boolean touchesUnknown = patch.stream().anyMatch(p -> List.of(p.north(), p.south(), p.west(), p.east())
                .stream().anyMatch(neighbour -> !observed.contains(new ChunkPos(neighbour))));
            String surface = city.net().map(net -> net.sample(first.getX(), first.getZ()).kind().name()).orElse("-");
            String parcel = city.net().flatMap(net -> net.parcels().stream()
                .filter(p -> p.contains(first.getX(), first.getZ())).findFirst()).map(Parcel::key).orElse("-");
            System.out.printf("SEOUL_SUSPENDED size=%d xyz=%s bounds=%s chunks=%d partial=%s plan=%s parcel=%s%n",
                patch.size(), first.toShortString(), box, count, touchesUnknown, surface, parcel);
        }
    }

    private static void checkHospitalRoute(ServerLevel level, Parcel parcel) {
        var canvas = parcel.lot().canvas();
        var street = parcel.frontMiddle().relative(parcel.front(), 2);
        var entrance = new BlockPos(street.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            street.getX(), street.getZ()), street.getZ());
        var villager = EntityType.VILLAGER.create(level);
        if (villager == null) throw new IllegalStateException("Could not create walking test entity");
        villager.setOnGround(true);
        var staff = canvas.staff().stream().findFirst();
        if (staff.isPresent()) {
            var post = staff.orElseThrow();
            var point = parcel.point(post.u(), post.y(), post.v());
            reportPath(villager, entrance, point, "entrance-to-staff", 1);
        }

        // HospitalBuilder puts the core three blocks north of the centre of the facade rectangle.
        int coreU = (canvas.width - 1) / 2;
        int coreV = (9 + canvas.depth - 3) / 2 - 3;
        int[] doorstep = Core.doorstep(coreU, coreV, Direction.NORTH, 2);
        var lower = parcel.point(doorstep[0], 1, doorstep[1]);
        var upper = parcel.point(doorstep[0], 6, doorstep[1]);
        reportPath(villager, lower, upper, "stairwell-to-upper-floor", 0);
    }

    private static void reportPath(net.minecraft.world.entity.npc.Villager villager,
                                   BlockPos from, BlockPos to, String name, int tolerance) {
        villager.setPos(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        var path = villager.getNavigation().createPath(to, tolerance);
        System.out.printf("SEOUL_PATH %s from=[%s] to=[%s] reachable=%s nodes=%d%n", name,
            from.toShortString(), to.toShortString(), path != null && path.canReach(),
            path == null ? 0 : path.getNodeCount());
    }

    private void checkParcel(ServerLevel level, Parcel parcel, Set<ChunkPos> observed) {
        var canvas = parcel.lot().canvas();
        class Compare implements DistrictPainter.Sink {
            int finalNonAir;
            int missing;
            int other;
            final java.util.Map<String, Integer> missingKinds = new java.util.TreeMap<>();
            @Override
            public int surface(int x, int z) { return 0; }
            @Override
            public BlockState get(int x, int y, int z) { return Blocks.AIR.defaultBlockState(); }
            @Override
            public void set(int x, int y, int z, BlockState expected) {
                if (expected.isAir()) return;
                var point = new BlockPos(x, y, z);
                if (!observed.contains(new ChunkPos(point))) return;
                finalNonAir++;
                BlockState actual = level.getBlockState(point);
                if (actual.getBlock() == expected.getBlock()) return;
                if (actual.isAir()) {
                    missing++;
                    missingKinds.merge(expected.getBlock().toString(), 1, Integer::sum);
                    if (missing <= 12) System.out.printf("SEOUL_FIRST_MISSING %s %d %d %d %s %s%n", parcel.key(), x, y, z, expected, actual);
                } else {
                    other++;
                }
            }
        }
        var sink = new Compare();
        DistrictPainter.emit(sink, canvas, parcel.frame(), 0, 0, parcel.y(), parcel.x(), parcel.z(),
            parcel.x() + parcel.sizeX() - 1, parcel.z() + parcel.sizeZ() - 1);
        System.out.printf("SEOUL_PARCEL_COMPARE %s %s total=%d missing=%d changed=%d missing_kinds=%s%n",
            parcel.key(), parcel.frontMiddle().toShortString(), sink.finalNonAir, sink.missing, sink.other, sink.missingKinds);
    }
}
