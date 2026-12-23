package local.seouldiagnostic;

import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.entity.street.Driver;
import com.monarchslegacy.entity.street.LaneNet;
import com.monarchslegacy.entity.street.StreetAtlas;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

final class PavingTraffic {
    private final ServerLevel level;
    private final BlockPos center;
    private final boolean control;
    private final Set<Integer> usedLanes = new LinkedHashSet<>();
    private final ArrayList<Drive> drives = new ArrayList<>();
    private final long start;
    private volatile boolean done;

    PavingTraffic(ServerPlayer player, BlockPos center, boolean control) {
        level = player.serverLevel();
        this.center = center;
        this.control = control;
        start = level.getGameTime();
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, center.getX() + .5, center.getY() + 5, center.getZ() + .5, 0, 25);
    }

    ServerLevel level() {
        return level;
    }

    boolean done() {
        return done;
    }

    void tick() {
        if (done) return;
        long elapsed = level.getGameTime() - start;
        if (elapsed < 80) return;
        drives.removeIf(drive -> drive.stalled(level.getGameTime()));
        if (drives.size() < 2 && elapsed % 40 == 0) {
            var areas = new LinkedHashSet<StreetAtlas.Area>();
            for (int z = -64; z <= 64; z += 64) {
                for (int x = -64; x <= 64; x += 64) {
                    StreetAtlas.at(level, center.getX() + .5 + x, center.getZ() + .5 + z).ifPresent(areas::add);
                }
            }
            if (drives.stream().noneMatch(d -> d.vehicle.kind() == Driver.Kind.TAXI)) {
                spawn(areas, Driver.Kind.TAXI, VehicleEntity.TAXI);
            }
            if (drives.stream().noneMatch(d -> d.vehicle.kind() == Driver.Kind.BUS)) {
                spawn(areas, Driver.Kind.BUS, VehicleEntity.BUS_PAINTS[0]);
            }
        }
        for (Drive drive : drives) drive.sample(level, road());
        boolean pass = drives.size() == 2 && drives.stream().allMatch(Drive::passed);
        if (elapsed < 960 && !pass) return;
        for (Drive drive : drives) {
            System.out.printf(Locale.ROOT, "SEOUL_PAVING_DRIVE kind=%s lane=%s distance=%.2f start=%s end=%s surfaces=%s%n",
                drive.vehicle.kind(), drive.lane, drive.onRoad, drive.first, drive.last, drive.surfaces);
        }
        System.out.printf("SEOUL_PAVING_TRAFFIC_%s control=%s elapsed=%d%n", pass ? "PASS" : "FAIL", control, elapsed);
        done = true;
    }

    private ResourceLocation road() {
        return ResourceLocation.parse(control ? "minecraft:gray_concrete" : "urbanforma_neo:8002");
    }

    private void spawn(Set<StreetAtlas.Area> areas, Driver.Kind kind, int paint) {
        var slots = new ArrayList<Slot>();
        var target = road();
        int near = 0;
        for (var area : areas) {
            for (var lane : area.lanes.spawnLanes()) {
                if (usedLanes.contains(lane.id) || lane.turn) continue;
                for (float position = kind.half + 1; position < lane.length() - kind.half; position += 2) {
                    double x = area.minX + lane.x(position), z = area.minZ + lane.z(position);
                    double dx = x - center.getX(), dz = z - center.getZ();
                    double distance = dx * dx + dz * dz;
                    if (distance > 44 * 44) continue;
                    ++near;
                    var floor = BlockPos.containing(x, area.laneY(lane, position), z).below();
                    if (!level.isLoaded(floor) || !surface(level, floor).equals(target)) continue;
                    slots.add(new Slot(area, lane, position, distance));
                }
            }
        }
        slots.sort(Comparator.comparingDouble(Slot::distance)
            .thenComparingInt(slot -> slot.lane.id).thenComparingDouble(Slot::position));
        for (Slot slot : slots) {
            var vehicle = VehicleEntity.create(level, slot.area, kind, slot.lane.id, slot.position, paint);
            if (vehicle == null || !level.noCollision(vehicle, vehicle.getBoundingBox()) || !level.addFreshEntity(vehicle)) continue;
            usedLanes.add(slot.lane.id);
            drives.add(new Drive(vehicle, slot.lane.name, level.getGameTime()));
            return;
        }
        System.out.printf("SEOUL_PAVING_TRAFFIC_SLOTS kind=%s areas=%d nearby=%d surfaced=%d%n",
            kind, areas.size(), near, slots.size());
    }

    private static ResourceLocation surface(ServerLevel level, BlockPos floor) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(floor).getBlock());
    }

    private record Slot(StreetAtlas.Area area, LaneNet.Lane lane, float position, double distance) {}

    private static final class Drive {
        final VehicleEntity vehicle;
        final String lane;
        final Set<ResourceLocation> surfaces = new LinkedHashSet<>();
        final Vec3 first;
        Vec3 last;
        double onRoad;
        long lastMove;

        Drive(VehicleEntity vehicle, String lane, long tick) {
            this.vehicle = vehicle;
            this.lane = lane;
            last = first = vehicle.position();
            lastMove = tick;
        }

        boolean passed() {
            return onRoad >= 12;
        }

        boolean stalled(long tick) {
            if (passed() || !vehicle.isRemoved() && tick - lastMove < 140) return false;
            System.out.printf(Locale.ROOT, "SEOUL_PAVING_TRAFFIC_RETRY kind=%s lane=%s distance=%.2f%n",
                vehicle.kind(), lane, onRoad);
            if (!vehicle.isRemoved()) vehicle.discard();
            return true;
        }

        void sample(ServerLevel level, ResourceLocation road) {
            if (passed() || vehicle.isRemoved()) return;
            Vec3 at = vehicle.position();
            double distance = Math.hypot(at.x - last.x, at.z - last.z);
            if (distance > .01) lastMove = level.getGameTime();
            last = at;
            var floor = BlockPos.containing(at).below();
            if (!level.isLoaded(floor)) return;
            var actual = surface(level, floor);
            surfaces.add(actual);
            if (actual.equals(road)) onRoad += distance;
            if (passed()) vehicle.discard();
        }
    }
}
