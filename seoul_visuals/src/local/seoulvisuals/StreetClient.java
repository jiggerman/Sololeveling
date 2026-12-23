package local.seoulvisuals;

import com.monarchslegacy.entity.VehicleEntity;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SeoulVisuals.ID, dist = Dist.CLIENT)
public final class StreetClient {
    private static final ModConfigSpec.BooleanValue AUDIO;
    private static final ModConfigSpec.BooleanValue BRAKES;
    private static final ModConfigSpec CONFIG;
    private static ClientLevel town;
    private static long lastPulse;
    private static int district;
    private final Map<Integer, StreetLoop> tyres = new HashMap<>();
    private Set<Integer> dwelling = Set.of();
    private StreetLoop bed;
    private int calm;
    private boolean wet;

    static {
        var options = new ModConfigSpec.Builder();
        AUDIO = options.define("cityAudio", true);
        BRAKES = options.define("brakeLights", true);
        CONFIG = options.build();
    }

    public StreetClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CONFIG);
        StreetPulse.client = this::receive;
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::crossingSound);
    }

    private void crossingSound(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound == null || !sound.getLocation().equals(SeoulVisuals.CROSSING.get().getLocation())) return;
        var client = Minecraft.getInstance();
        if (!AUDIO.get() || !inTown(client.level) || calm > 0 || client.player == null || client.screen != null
            || !client.level.canSeeSky(client.player.blockPosition())) event.setSound(null);
    }

    public static boolean brakeLights(VehicleEntity vehicle) {
        if (!BRAKES.get() || !inTown(vehicle.level())) return false;
        int hour = (int) Math.floorMod(vehicle.level().getDayTime(), 24000L);
        return (hour >= 11700 || hour <= 700 || vehicle.level().isRaining())
            && vehicle.travelled(1F) - vehicle.travelled(0F) < 0.075F;
    }

    private static boolean inTown(Level level) {
        return level != null && level == town && district != 0 && level.getGameTime() - lastPulse <= 50;
    }

    private void receive(StreetPulse pulse) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || level.dimension() != Level.OVERWORLD) return;
        boolean continued = inTown(level);
        town = level;
        lastPulse = level.getGameTime();
        district = pulse.district();
        var current = new HashSet<Integer>();
        for (int id : new int[]{pulse.bus1(), pulse.bus2(), pulse.bus3()}) {
            if (id < 0) continue;
            current.add(id);
            if (continued && district != 0 && AUDIO.get() && calm == 0 && client.screen == null
                && !dwelling.contains(id) && level.getEntity(id) instanceof VehicleEntity vehicle) {
                var player = client.player;
                if (player != null && level.canSeeSky(player.blockPosition())) {
                    level.playLocalSound(vehicle.getX(), vehicle.getY(), vehicle.getZ(), SeoulVisuals.BUS_STOP.get(),
                        SoundSource.AMBIENT, 0.34F, 1F, false);
                }
            }
        }
        dwelling = current;
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || !AUDIO.get() || !inTown(client.level)) {
            clear();
            return;
        }
        if (player.hurtTime > 0 || player.swinging || client.screen != null) calm = 50;
        else calm = Math.max(0, calm - 1);
        if (client.level.getGameTime() % 8 != 0) return;

        var sounds = client.getSoundManager();
        float cover = client.level.canSeeSky(player.blockPosition()) ? 1F : 0.24F;
        float priority = calm > 0 ? 0.12F : 1F;
        if (bed == null || bed.expired(client)) {
            bed = new StreetLoop(SeoulVisuals.CITY.get(), client.level, null);
            sounds.play(bed);
        }
        bed.target = cover * priority * (district == 1 ? 0.12F : 0.28F);

        boolean raining = client.level.isRaining();
        if (wet != raining) {
            tyres.values().forEach(StreetLoop::end);
            tyres.clear();
            wet = raining;
        }
        var vehicles = client.level.getEntitiesOfClass(VehicleEntity.class, player.getBoundingBox().inflate(25, 6, 25),
            v -> v.travelled(1F) - v.travelled(0F) > 0.04F);
        vehicles.sort(Comparator.comparingDouble(player::distanceToSqr));
        var nearest = new HashSet<Integer>();
        for (var vehicle : vehicles.subList(0, Math.min(3, vehicles.size()))) {
            int id = vehicle.getId();
            nearest.add(id);
            var loop = tyres.get(id);
            if (loop == null || loop.expired(client)) {
                if (loop == null && tyres.size() >= 3) continue;
                loop = new StreetLoop(wet ? SeoulVisuals.TYRES_WET.get() : SeoulVisuals.TYRES.get(), client.level, vehicle);
                tyres.put(id, loop);
                sounds.play(loop);
            }
            loop.fading = false;
            loop.target = (wet ? 0.25F : 0.18F) * cover * priority;
        }
        tyres.entrySet().removeIf(entry -> {
            if (nearest.contains(entry.getKey())) return false;
            entry.getValue().fade();
            return entry.getValue().expired(client);
        });
    }

    private void clear() {
        if (bed != null) bed.end();
        bed = null;
        tyres.values().forEach(StreetLoop::end);
        tyres.clear();
        dwelling = Set.of();
        calm = 0;
    }

    private static final class StreetLoop extends AbstractTickableSoundInstance {
        private final ClientLevel level;
        private final VehicleEntity vehicle;
        private int age;
        private float target;
        private boolean fading;

        StreetLoop(SoundEvent sound, ClientLevel level, VehicleEntity vehicle) {
            super(sound, SoundSource.AMBIENT, net.minecraft.util.RandomSource.create());
            this.level = level;
            this.vehicle = vehicle;
            looping = true;
            relative = vehicle == null;
            volume = 0F;
            if (relative) attenuation = Attenuation.NONE;
            position();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            age++;
            if (!inTown(level) || !AUDIO.get() || (vehicle != null && vehicle.isRemoved())) {
                stop();
                return;
            }
            position();
            volume = Mth.lerp(0.18F, volume, target);
            if (fading && volume < 0.003F) stop();
        }

        private void position() {
            if (vehicle == null) return;
            x = vehicle.getX();
            y = vehicle.getY() + 0.35;
            z = vehicle.getZ();
            pitch = Mth.clamp(0.80F + (vehicle.travelled(1F) - vehicle.travelled(0F)) * 0.9F, 0.80F, 1.22F);
        }

        void fade() {
            target = 0F;
            fading = true;
        }

        void end() {
            stop();
        }

        boolean expired(Minecraft client) {
            return isStopped() || age > 20 && !client.getSoundManager().isActive(this);
        }
    }
}
