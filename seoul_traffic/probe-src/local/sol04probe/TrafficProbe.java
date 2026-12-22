package local.sol04probe;

import com.monarchslegacy.client.screen.TravelRideScreen;
import com.monarchslegacy.client.screen.TravelScreen;
import com.monarchslegacy.core.economy.Won;
import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.region.Regions;
import com.monarchslegacy.item.SeoulItems;
import com.monarchslegacy.network.payload.TravelGoPayload;
import com.monarchslegacy.network.payload.TravelOfferPayload;
import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.entity.street.Driver;
import com.monarchslegacy.entity.street.StreetAtlas;
import com.monarchslegacy.entity.street.StreetLife;
import com.monarchslegacy.worldgen.city.SeoulCity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import local.seoultraffic.TrafficSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

@Mod(value = "sol04probe", dist = Dist.CLIENT)
public final class TrafficProbe {
    private static final Vec3 STOP = new Vec3(-31, 81, -2071.5);
    private final Set<String> targets = Set.of(System.getProperty("sol04.targets", "SONATA").split(","));
    private final boolean baseline = Boolean.getBoolean("sol04.baseline");
    private final boolean measure = Boolean.getBoolean("sol04.measure");
    private final boolean ride = Boolean.getBoolean("sol04.ride");
    private final int fixtureAfter = Integer.getInteger("sol04.fixture", 0) * 20;
    private volatile UUID fixture;
    private int searchStart;
    private int fixtureAttempt;
    private final boolean fixedSample = Boolean.getBoolean("sol04.fixedSample");
    private boolean samplePositioned;
    private boolean measured;
    private boolean riding;
    private boolean rideScreen;
    private boolean rideDone;
    private boolean rideFailed;
    private int rideAge;
    private long paid;
    private long initialCash;
    private Vec3 rideOrigin;
    private final ArrayList<Long> frames = new ArrayList<>();
    private final HashSet<UUID> sampledTraffic = new HashSet<>();
    private long sampleStart;
    private long lastFrame;
    private int samplePhase;
    private int nextSample = 240;
    private final HashSet<String> seen = new HashSet<>();
    private boolean started;
    private int age;
    private int shotAge;
    private String subject;
    private UUID subjectId;
    private Vec3 anchor;
    private float yaw;
    private float pitch;

    public TrafficProbe() {
        if (Files.isRegularFile(Path.of("sol04-synthetic"))) {
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::frame);
        }
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (!started && client.screen instanceof TitleScreen title) {
            started = true;
            String name = "Sol04Traffic";
            client.createWorldOpenFlows().createFreshLevel(name,
                new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(170079L, true, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                    .getOptional(ResourceLocation.parse("monarchslegacy:seoul")).orElseThrow().createWorldDimensions(),
                title);
        }
        var server = client.getSingleplayerServer();
        if (client.player == null || client.level == null || server == null) return;
        age++;
        if (age == 1) {
            client.options.hideGui = true;
            server.execute(() -> {
                var level = server.overworld();
                var player = server.getPlayerList().getPlayers().getFirst();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "sg seoul");
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                level.setDayTime(measure ? 16000L : 6000L);
                level.setWeatherParameters(12000, 0, false, false);
                player.teleportTo(level, STOP.x, STOP.y, STOP.z, 90F, 0F);
                System.out.printf("SOL04_WORLD seed=%d era=%s mods=%s%n", level.getSeed(),
                    SeoulCity.locate(server).orElseThrow().era(), ModList.get().getMods().stream()
                        .map(mod -> mod.getModId() + "=" + mod.getVersion()).toList());
            });
        }
        if (measure && !measured) {
            if (fixedSample && !samplePositioned) positionSample(client, server);
            else benchmark(client, server);
            return;
        }
        if (riding) {
            rideTick(client, server);
            return;
        }
        if (subject != null) {
            shotAge++;
            if (shotAge == 12) shot(client, subject + "-stock");
            if (shotAge == 13 && !baseline) local.seoultraffic.TrafficClient.probeEnabled(true);
            if (shotAge == 25 && !baseline) {
                int renders = local.seoultraffic.Fleet.observedRenders();
                System.out.printf("SOL04_RENDERS %s count=%d%n", subject, renders);
                if (renders == 0) {
                    System.out.println("SOL04_FAIL No replacement rendered");
                    client.stop();
                    return;
                }
                shot(client, subject + "-blue");
            }
            if (shotAge == 26 && !baseline) server.execute(() -> server.overworld().setDayTime(16000L));
            if (shotAge == 52 && !baseline) shot(client, subject + "-night");
            if (shotAge == 55 && ride && subject.equals("TAXI") && !rideDone) {
                hailTaxi(client, server);
                return;
            }
            if (shotAge != 55) return;
            seen.add(subject);
            searchStart = age;
            if (subjectId.equals(fixture)) {
                UUID completed = fixture;
                fixture = null;
                server.execute(() -> {
                    var controlled = server.overworld().getEntity(completed);
                    if (controlled instanceof VehicleEntity vehicle) vehicle.discard();
                });
            }
            subject = null;
            if (baseline || seen.containsAll(targets)) {
                System.out.println((rideFailed ? "SOL04_INCOMPLETE " : "SOL04_PASS ") + seen);
                client.stop();
            } else {
                server.execute(() -> {
                    server.overworld().setDayTime(6000L);
                    server.tickRateManager().setFrozen(false);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.teleportTo(
                        server.overworld(), STOP.x, STOP.y, STOP.z, 90F, 0F);
                });
            }
            return;
        }
        if (age < 70 || age % 5 != 0) return;
        var vehicle = client.level.getEntitiesOfClass(VehicleEntity.class, client.player.getBoundingBox().inflate(50),
            car -> Math.abs(car.travelled(1F) - car.travelled(0F)) > 0.06F && !seen.contains(key(car))
                && (baseline ? key(car).equals("SEDAN") : targets.contains(key(car))) && (age > 1600 || levelRoad(car)))
                .stream().min(Comparator.comparingDouble(car -> car.distanceToSqr(client.player))).orElse(null);
        if (vehicle == null) {
            if (fixture != null && age - fixtureAttempt > 240) {
                UUID expired = fixture;
                fixture = null;
                server.execute(() -> {
                    var controlled = server.overworld().getEntity(expired);
                    if (controlled instanceof VehicleEntity car) car.discard();
                });
            }
            if (age % 200 == 0) {
                var nearby = client.level.getEntitiesOfClass(VehicleEntity.class, client.player.getBoundingBox().inflate(50));
                System.out.printf("SOL04_WAIT age=%d seen=%s nearby=%s%n", age, seen,
                    nearby.stream().map(this::key).toList());
            }
            if (fixtureAfter > 0 && age - searchStart >= fixtureAfter && age - fixtureAttempt > 140 && fixture == null) {
                fixtureAttempt = age;
                String missing = targets.stream().filter(name -> !seen.contains(name))
                    .filter(name -> !name.equals("TAXI")).sorted().findFirst().orElse(null);
                if (missing != null) server.execute(() -> fixture(server.overworld(), missing));
            }
            return;
        }
        subject = key(vehicle);
        subjectId = vehicle.getUUID();
        shotAge = 0;
        camera(vehicle);
        System.out.printf("SOL04_SUBJECT kind=%s uuid=%s fixture=%s travel=%f region=%s pos=%s%n",
            subject, subjectId, subjectId.equals(fixture),
            vehicle.travelled(1F) - vehicle.travelled(0F), Regions.at(vehicle).map(r -> r.id()), vehicle.position());
        if (!baseline) {
            local.seoultraffic.Fleet.observe(subjectId);
            local.seoultraffic.TrafficClient.probeEnabled(false);
        }
        server.execute(() -> {
            server.tickRateManager().setFrozen(true);
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(server.overworld(), anchor.x, anchor.y, anchor.z, yaw, pitch);
        });
    }

    private void camera(VehicleEntity vehicle) {
        var front = Vec3.directionFromRotation(0, vehicle.getYRot());
        var side = new Vec3(front.z, 0, -front.x);
        boolean bus = vehicle.kind() == Driver.Kind.BUS;
        double curbSide = bus ? -4.8 : 4;
        double ahead = bus ? 5.8 : 5;
        var center = vehicle.position().add(0, bus ? 1.2 : 0.8, 0);
        anchor = vehicle.position().add(front.scale(ahead)).add(side.scale(curbSide)).add(0, 0.5, 0);
        for (var candidate : new Vec3[]{
            anchor,
            vehicle.position().add(front.scale(ahead)).add(side.scale(-curbSide)).add(0, 0.5, 0),
            vehicle.position().add(front.scale(-ahead)).add(side.scale(-curbSide)).add(0, 0.8, 0),
            vehicle.position().add(front.scale(-ahead)).add(side.scale(curbSide)).add(0, 1.5, 0)}) {
            var eye = candidate.add(0, 1.62, 0);
            if (vehicle.level().clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, vehicle)).getType() == HitResult.Type.MISS) {
                anchor = candidate;
                break;
            }
        }
        var aim = center.subtract(anchor.add(0, 1.62, 0));
        yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
        pitch = (float) Math.toDegrees(-Math.atan2(aim.y, aim.horizontalDistance()));
    }

    private void positionSample(Minecraft client, net.minecraft.server.MinecraftServer server) {
        local.seoultraffic.TrafficClient.probeEnabled(false);
        if (age < 240 || age % 5 != 0) return;
        var selected = client.level.getEntitiesOfClass(VehicleEntity.class, client.player.getBoundingBox().inflate(40),
            car -> targets.contains(key(car))).stream()
            .min(Comparator.comparingDouble(car -> car.distanceToSqr(client.player))).orElse(null);
        if (selected == null) {
            if (fixtureAfter > 0 && age >= fixtureAfter && fixture == null && age - fixtureAttempt > 140) {
                fixtureAttempt = age;
                String requested = targets.stream().sorted().findFirst().orElseThrow();
                server.execute(() -> fixture(server.overworld(), requested));
            }
            return;
        }
        camera(selected);
        subjectId = selected.getUUID();
        samplePositioned = true;
        nextSample = age + 80;
        System.out.printf("SOL04_FIXED_SAMPLE kind=%s uuid=%s fixture=%s eye=%s yaw=%.1f pitch=%.1f%n",
            key(selected), subjectId, subjectId.equals(fixture), anchor.add(0, 1.62, 0), yaw, pitch);
        server.execute(() -> {
            server.tickRateManager().setFrozen(true);
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(server.overworld(), anchor.x, anchor.y, anchor.z, yaw, pitch);
        });
    }

    private void frame(RenderFrameEvent.Post event) {
        if (sampleStart == 0) return;
        long now = System.nanoTime();
        if (lastFrame != 0) frames.add(now - lastFrame);
        lastFrame = now;
    }

    private void benchmark(Minecraft client, net.minecraft.server.MinecraftServer server) {
        if (age == 1 && !baseline) local.seoultraffic.TrafficClient.probeEnabled(false);
        if (age < nextSample) return;
        long now = System.nanoTime();
        if (sampleStart == 0) {
            sampleStart = now;
            if (!baseline) local.seoultraffic.Fleet.measure(samplePhase == 1);
            System.out.printf("SOL04_SAMPLE_BEGIN phase=%d gpu=%s cpu=%s%n", samplePhase,
                com.mojang.blaze3d.platform.GlUtil.getRenderer(), com.mojang.blaze3d.platform.GlUtil.getCpuInfo());
        }
        if (age % 20 == 0) {
            var traffic = client.level.getEntitiesOfClass(VehicleEntity.class, client.player.getBoundingBox().inflate(32));
            for (var vehicle : traffic) sampledTraffic.add(vehicle.getUUID());
        }
        if (now - sampleStart < 60_000_000_000L || frames.isEmpty()) return;
        frames.sort(null);
        int n = frames.size();
        var runtime = Runtime.getRuntime();
        System.out.printf(Locale.ROOT,
            "SOL04_TIMING phase=%s frames=%d median_fps=%.1f p95_ms=%.2f mspt=%.2f heap_mib=%d nearby_vehicles=%d focused=%s%n",
            samplePhase == 0 ? "stock" : "blue", n, 1e9 / frames.get(n / 2),
            frames.get((int) Math.ceil(n * .95) - 1) / 1e6, server.getAverageTickTimeNanos() / 1e6,
            (runtime.totalMemory() - runtime.freeMemory()) >> 20, sampledTraffic.size(), client.isWindowActive());
        if (!baseline) {
            System.out.printf(Locale.ROOT, "SOL04_TIMING_RENDERS %s mean_cpu_ms=%.3f opaque_mib=%.2f%n",
                local.seoultraffic.Fleet.measuredRenders(), local.seoultraffic.Fleet.meanRenderMs(),
                local.seoultraffic.Fleet.opaqueBufferBytes() / 1048576.0);
        }
        if (fixedSample) shot(client, samplePhase == 0 ? "fixed-stock" : "fixed-blue");
        if (baseline || samplePhase == 1) {
            if (!baseline) local.seoultraffic.Fleet.measure(false);
            sampleStart = 0;
            measured = true;
            if (!ride && !fixedSample) {
                System.out.println("SOL04_PASS timing");
                client.stop();
            } else {
                searchStart = age;
                server.execute(() -> {
                    server.overworld().setDayTime(6000L);
                    server.tickRateManager().setFrozen(false);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.teleportTo(server.overworld(), STOP.x, STOP.y, STOP.z, 90F, 0F);
                });
            }
            return;
        }
        local.seoultraffic.TrafficClient.probeEnabled(true);
        samplePhase++;
        nextSample = age + 80;
        sampleStart = 0;
        lastFrame = 0;
        frames.clear();
        sampledTraffic.clear();
    }

    private void hailTaxi(Minecraft client, net.minecraft.server.MinecraftServer server) {
        UUID taxiId = subjectId;
        riding = true;
        server.execute(() -> {
            var level = server.overworld();
            var player = server.getPlayerList().getPlayers().getFirst();
            if (!(level.getEntity(taxiId) instanceof VehicleEntity taxi)) return;
            player.setGameMode(GameType.CREATIVE);
            var testNote = SeoulItems.wonNotes().get(Won.note(50_000L).orElseThrow());
            player.getInventory().add(new ItemStack(testNote, 4));
            var side = Vec3.directionFromRotation(0, taxi.getYRot() - 90).scale(2.2);
            var position = taxi.position().add(side).add(0, 0.1, 0);
            player.teleportTo(level, position.x, position.y, position.z, taxi.getYRot() + 90, 0);
            System.out.printf("SOL04_HAIL uuid=%s result=%s%n", taxiId, taxi.interact(player, InteractionHand.MAIN_HAND));
        });
        rideOrigin = client.player.position();
    }

    private void rideTick(Minecraft client, net.minecraft.server.MinecraftServer server) {
        if (++rideAge > 1000) {
            finishFailedRide(client, server, "Taxi did not complete");
            return;
        }
        if (paid == 0 && client.screen instanceof TravelScreen) {
            try {
                var current = TravelScreen.class.getDeclaredField("offer");
                current.setAccessible(true);
                var offer = (TravelOfferPayload) current.get(null);
                var entry = offer.entries().stream().filter(row -> row.state() == TravelOfferPayload.OPEN
                    && row.wons() > 0 && row.wons() <= offer.cash())
                    .min(Comparator.comparingLong(TravelOfferPayload.Entry::wons)).orElseThrow();
                rideOrigin = client.player.position();
                paid = entry.wons();
                initialCash = offer.cash();
                System.out.printf("SOL04_RIDE_REQUEST destination=%s price=%d cash=%d%n", entry.id(), paid, initialCash);
                server.execute(() -> server.tickRateManager().setFrozen(false));
                PacketDistributor.sendToServer(new TravelGoPayload(offer.mode(), entry.id(), TravelGoPayload.CASH));
            } catch (ReflectiveOperationException | RuntimeException error) {
                finishFailedRide(client, server, "Taxi offer: " + error);
            }
            return;
        }
        if (client.screen instanceof TravelRideScreen) rideScreen = true;
        if (rideScreen && client.screen == null && client.player.position().distanceTo(rideOrigin) > 20) {
            UUID playerId = client.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(playerId);
                long delta = initialCash - WonService.cash(player);
                System.out.printf("SOL04_RIDE_ARRIVED position=%s charge=%d expected=%d%n",
                    player.position(), delta, paid);
                if (delta == paid) {
                    rideDone = true;
                    client.execute(() -> {
                        riding = false;
                        shotAge = 54;
                    });
                } else {
                    client.execute(() -> finishFailedRide(client, server, "Unexpected taxi charge"));
                }
            });
            rideScreen = false;
        }
    }

    private void finishFailedRide(Minecraft client, net.minecraft.server.MinecraftServer server, String reason) {
        System.out.println("SOL04_FAIL " + reason);
        server.execute(() -> server.tickRateManager().setFrozen(false));
        client.setScreen(null);
        riding = false;
        rideDone = true;
        rideFailed = true;
        shotAge = 54;
    }

    private void fixture(net.minecraft.server.level.ServerLevel level, String target) {
        var kind = target.equals("BUS") || target.equals("COUNTY") ? Driver.Kind.BUS : Driver.Kind.SEDAN;
        var variant = TrafficSelection.valueOf(target);
        UUID id = null;
        for (int i = 0; i < 10_000 && id == null; i++) {
            var candidate = new UUID(170079L, i);
            if (TrafficSelection.select(kind.name(), candidate) == variant) id = candidate;
        }
        if (id == null) return;
        var area = StreetAtlas.at(level, STOP.x, STOP.z).orElse(null);
        if (area == null) return;
        for (var lane : area.lanes.spawnLanes()) {
            if (kind == Driver.Kind.BUS && !lane.curb) continue;
            for (float from = 6F; from < lane.length() - 3; from += 4F) {
                var point = StreetLife.worldPoint(area, lane.x(from), lane.z(from));
                double distance = Math.hypot(point[0] - STOP.x, point[1] - STOP.z);
                if (distance < 12 || distance > 36) continue;
                var vehicle = VehicleEntity.create(level, area, kind, lane.id, from, 0);
                if (!level.noCollision(vehicle, vehicle.getBoundingBox()) || !levelRoad(vehicle)) continue;
                if (fixedSample && !samplePositioned && age < 1400 && !level.getEntitiesOfClass(VehicleEntity.class,
                    vehicle.getBoundingBox().inflate(32)).isEmpty()) return;
                vehicle.setUUID(id);
                if (level.addFreshEntity(vehicle)) {
                    fixture = id;
                    System.out.printf("SOL04_FIXTURE variant=%s uuid=%s lane=%s pos=%s%n",
                        target, id, lane.name, vehicle.position());
                    return;
                }
            }
        }
    }

    private static boolean levelRoad(VehicleEntity car) {
        var front = Vec3.directionFromRotation(0, car.getYRot());
        double wheelbase = car.kind().name().equals("BUS") ? 2.4 : 1.15;
        for (int end : new int[]{-1, 1}) {
            var wheel = car.position().add(front.scale(end * wheelbase));
            var hit = car.level().clip(new ClipContext(wheel.add(0, 0.7, 0), wheel.add(0, -0.7, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car));
            if (hit.getType() == HitResult.Type.MISS || Math.abs(hit.getLocation().y - wheel.y) > 0.12) return false;
        }
        return true;
    }

    private String key(VehicleEntity entity) {
        return baseline ? entity.kind().name() : TrafficSelection.select(entity.kind().name(), entity.getUUID()).name();
    }

    private void shot(Minecraft client, String name) {
        Screenshot.grab(client.gameDirectory, name + ".png", client.getMainRenderTarget(),
            result -> System.out.printf("SOL04_FRAME %s uuid=%s %dx%d scale=%s %s%n", name, subjectId,
                client.getMainRenderTarget().width, client.getMainRenderTarget().height,
                client.getWindow().getGuiScale(), result.getString()));
    }
}
