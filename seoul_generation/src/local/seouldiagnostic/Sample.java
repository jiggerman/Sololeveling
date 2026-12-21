package local.seouldiagnostic;

import com.monarchslegacy.worldgen.city.Core;
import com.monarchslegacy.worldgen.city.DistrictKind;
import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.SeoulCity;
import com.monarchslegacy.worldgen.city.net.Parcel;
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
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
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

    private static final int CAPTURE_TICK = 200;
    private static final int REBUILD_DELAY = 120;

    private boolean started;
    private boolean cameraMoved;
    private volatile boolean pictureSaved;
    private volatile List<WatchBlock> watchedFacade = List.of();
    private volatile List<WatchBlock> watchedCamera = List.of();
    private volatile boolean sampled;
    private int stopAfter;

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
            finish(client);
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
            registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                .getOptional(ResourceLocation.parse("monarchslegacy:seoul")).orElseThrow().createWorldDimensions(),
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
        var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
        System.out.printf("SEOUL_WORLD %d %s %s %s %s%n", level.getSeed(), level.dimension().location(), city.era(), city.site(), generator.generatorSettings().unwrapKey().orElseThrow().location());
        var targets = new LinkedHashMap<String, BlockPos>();
        targets.put("association", city.association());
        for (var kind : new DistrictKind[]{DistrictKind.HOSPITAL, DistrictKind.COMMERCIAL, DistrictKind.RESIDENTIAL, DistrictKind.RIVER}) {
            var points = city.centres(kind);
            System.out.printf("SEOUL_CENTRES %s %s%n", kind, points.stream().limit(5).map(BlockPos::toShortString).toList());
            points.stream().findFirst().ifPresent(pos -> targets.put(kind.name(), pos));
        }
        city.net().ifPresent(net -> net.parcels().stream()
            .filter(p -> p.key().contains("hospital") || p.key().contains("association"))
            .forEach(p -> System.out.printf("SEOUL_PARCEL %s %s %d %d %s%n", p.key(), p.frontMiddle().toShortString(), p.sizeX(), p.sizeZ(), p.front())));
        var order = new LinkedHashSet<ChunkPos>();
        for (var target : targets.entrySet()) {
            var chunk = new ChunkPos(target.getValue());
            System.out.printf("SEOUL_ANCHOR %s %s %s%n", target.getKey(), target.getValue().toShortString(), chunk);
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) order.add(new ChunkPos(chunk.x + dx, chunk.z + dz));
            }
        }
        var parcels = city.net().stream().flatMap(net -> net.parcels().stream())
            .filter(p -> p.key().equals("hospital") || p.key().equals("association") ||
                         p.key().equals("association_plaza")).toList();
        for (var parcel : parcels) {
            var a = new ChunkPos(BlockPos.containing(parcel.x() - 16, 0, parcel.z() - 16));
            var b = new ChunkPos(BlockPos.containing(parcel.x() + parcel.sizeX() + 15, 0, parcel.z() + parcel.sizeZ() + 15));
            ChunkPos.rangeClosed(a, b).forEach(order::add);
        }
        var route = new ArrayList<>(order);
        if (Boolean.getBoolean("seouldiagnostic.reverse")) Collections.reverse(route);
        var suspended = new HashSet<BlockPos>();
        long startedAt = System.nanoTime();
        var stateIds = new IdentityHashMap<BlockState, byte[]>();
        for (var pos : route) {
            var chunk = level.getChunk(pos.x, pos.z);
            var watched = new BlockPos.MutableBlockPos();
            var hash = sha256();
            int candidates = 0;
            int stairs = 0;
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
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
            System.out.printf("SEOUL_CHUNK %d %d %s %s stairs=%d suspended=%d starts=%s%n",
                pos.x, pos.z, chunk.getPersistedStatus(), HexFormat.of().formatHex(hash.digest()), stairs, candidates, designs);
        }
        for (var parcel : parcels) {
            checkParcel(level, parcel);
            if (parcel.key().equals("hospital")) {
                checkHospitalRoute(level, parcel);
                watchedFacade = watchFacade(level, parcel);
            }
        }
        reportSuspended(city, suspended, order);
        System.out.printf("SEOUL_SAMPLE_PASS chunks=%d parcels=%d columns=%d elapsed_ms=%d%n",
            route.size(), parcels.size(), suspended.size(), (System.nanoTime() - startedAt) / 1_000_000);
        server.saveEverything(true, true, true);
        sampled = true;
    }

    private void finish(Minecraft client) {
        ++stopAfter;
        String camera = System.getProperty("seouldiagnostic.camera", "");
        if (!camera.isEmpty()) {
            if (!cameraMoved) {
                cameraMoved = true;
                var values = camera.split(",");
                var server = client.getSingleplayerServer();
                if (server == null) throw new IllegalStateException("Expected an integrated test server");
                client.options.hideGui = true;
                int fov = client.options.fov().get();
                double aspect = (double) client.getMainRenderTarget().width / client.getMainRenderTarget().height;
                server.execute(() -> moveCamera(server, values, fov, aspect));
            }
            String stage = Boolean.getBoolean("seouldiagnostic.reload") ? "reload" : "fresh";
            if (stopAfter == CAPTURE_TICK) capture(client, stage, false);
            if (stopAfter == CAPTURE_TICK + 1) client.levelRenderer.allChanged();
            if (stopAfter == CAPTURE_TICK + REBUILD_DELAY) capture(client, stage + "-rebuild", true);
        }
        if ((camera.isEmpty() && stopAfter >= 200 || pictureSaved)
                && !Boolean.getBoolean("seouldiagnostic.stay")) client.stop();
    }

    private void capture(Minecraft client, String stage, boolean last) {
        var view = client.gameRenderer.getMainCamera();
        System.out.printf(java.util.Locale.ROOT, "SEOUL_CAMERA %s %s %.2f %.2f%n",
            stage, view.getPosition(), view.getYRot(), view.getXRot());
        for (var watch : java.util.stream.Stream.concat(watchedFacade.stream(), watchedCamera.stream()).toList()) {
            var pos = watch.position();
            var chunk = new ChunkPos(pos);
            if (client.level.hasChunk(chunk.x, chunk.z)) {
                var actual = client.level.getBlockState(pos);
                System.out.printf("SEOUL_CLIENT %s case=%s xyz=[%s] expected=%s actual=%s compiled=%s%n",
                    stage, watch.label(), pos.toShortString(), watch.state(), actual, client.levelRenderer.isSectionCompiled(pos));
            } else {
                System.out.printf("SEOUL_CLIENT %s case=%s xyz=[%s] expected=%s chunk_absent=%s%n",
                    stage, watch.label(), pos.toShortString(), watch.state(), chunk);
            }
        }
        var filename = "seoul-" + stage + ".png";
        int width = client.getMainRenderTarget().width;
        int height = client.getMainRenderTarget().height;
        Screenshot.grab(client.gameDirectory, filename, client.getMainRenderTarget(), result -> {
            System.out.printf("SEOUL_SCREEN %s %dx%d%n", filename, width, height);
            if (last) pictureSaved = true;
        });
    }

    private static List<WatchBlock> watchFacade(ServerLevel level, Parcel parcel) {
        var blocks = new ArrayList<WatchBlock>();
        for (int u : new int[]{3, parcel.lot().canvas().width - 4}) {
            for (int y : new int[]{4, 17, 25}) {
                var point = parcel.point(u, y, 9);
                blocks.add(new WatchBlock("facade", point, level.getBlockState(point)));
            }
        }
        return List.copyOf(blocks);
    }

    private record WatchBlock(String label, BlockPos position, BlockState state) {}

    private void moveCamera(MinecraftServer server, String[] values, int fov, double aspect) {
        var player = server.getPlayerList().getPlayers().getFirst();
        var level = server.overworld();
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        player.setGameMode(GameType.SPECTATOR);
        float yaw = Float.parseFloat(values[3]);
        float pitch = Float.parseFloat(values[4]);
        player.teleportTo(level, Double.parseDouble(values[0]), Double.parseDouble(values[1]),
            Double.parseDouble(values[2]), yaw, pitch);

        // Trace a few points in the left half of the same view that the client will capture.
        Vec3 eye = player.getEyePosition();
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(forward).normalize();
        double scale = Math.tan(Math.toRadians(fov) / 2);
        var hits = new ArrayList<WatchBlock>();
        for (double[] point : new double[][]{{-0.88, 0.28}, {-0.75, 0.28}, {-0.64, 0.18}}) {
            Vec3 ray = forward.add(right.scale(point[0] * scale * aspect)).add(up.scale(point[1] * scale)).normalize();
            var hit = level.clip(new ClipContext(eye, eye.add(ray.scale(80)), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                var pos = hit.getBlockPos();
                hits.add(new WatchBlock("camera-left", pos, level.getBlockState(pos)));
            }
        }
        watchedCamera = List.copyOf(hits);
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

    private void checkParcel(ServerLevel level, Parcel parcel) {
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
                finalNonAir++;
                BlockState actual = level.getBlockState(new BlockPos(x, y, z));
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
