package local.seoulvisualprobe;

import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.entity.street.Driver;
import com.monarchslegacy.entity.street.StreetSignal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

final class TrafficWatch {
    private final Set<Integer> moving = new HashSet<>();
    private final Set<Integer> people = new HashSet<>();
    private final Set<Integer> busStops = new HashSet<>();
    private final Map<Integer, Long> idle = new HashMap<>();
    private String scene;
    private AABB area;
    private long started;
    private long maxIdle;
    private int peakVehicles;

    void begin(ServerLevel level, String name, BlockPos center) {
        scene = name;
        area = new AABB(center).inflate(28, 8, 28);
        started = level.getGameTime();
        maxIdle = 0;
        peakVehicles = 0;
        moving.clear();
        people.clear();
        idle.clear();
        busStops.clear();
    }

    void tick(LevelTickEvent.Post event) {
        if (scene == null || !(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        long clock = level.getGameTime();
        if (clock % 5 != 0) return;
        Set<Integer> present = new HashSet<>();
        var vehicles = level.getEntitiesOfClass(VehicleEntity.class, area);
        peakVehicles = Math.max(peakVehicles, vehicles.size());
        for (var vehicle : vehicles) {
            var driver = vehicle.driver();
            if (driver == null) continue;
            int id = vehicle.getId();
            present.add(id);
            if (driver.speed() > 0.02F) {
                moving.add(id);
                idle.remove(id);
            } else {
                long since = idle.computeIfAbsent(id, ignored -> clock);
                maxIdle = Math.max(maxIdle, clock - since);
            }
            if (driver.kind == Driver.Kind.BUS && driver.dwelling()) busStops.add(id);
        }
        idle.keySet().retainAll(present);
        for (var pedestrian : level.getEntitiesOfClass(HunterEntity.class, area, HunterEntity::civilian)) {
            people.add(pedestrian.getId());
        }
    }

    void report(ServerLevel level) {
        if (scene == null) return;
        long ticks = level.getGameTime() - started;
        System.out.printf(Locale.ROOT,
            "VISUAL_TRAFFIC %s ticks=%d signal_periods=%.2f moving=%d per_game_minute=%.2f civilians=%d bus_dwell=%d peak_vehicles=%d max_idle_ticks=%d mspt=%.2f%n",
            scene, ticks, ticks / (double) StreetSignal.CYCLE, moving.size(), 1200.0 * moving.size() / Math.max(1, ticks),
            people.size(), busStops.size(), peakVehicles, maxIdle, level.getServer().getAverageTickTimeNanos() / 1e6);
        scene = null;
    }
}
