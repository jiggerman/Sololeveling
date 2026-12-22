package local.seoultraffic;

import com.mojang.logging.LogUtils;
import com.monarchslegacy.core.region.Regions;
import com.monarchslegacy.entity.VehicleEntity;
import com.monarchslegacy.worldgen.city.SeoulCity;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@Mod(value = "seoultraffic", dist = Dist.CLIENT)
public final class TrafficClient {
    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec CONFIG;
    private static boolean dependencyReady;
    private static boolean visualsLoaded;
    private static MethodHandle visualsBrake;
    private static boolean probeActive = true;
    private static volatile LocalSeoul localSeoul;
    private static ClientLevel lastLevel;
    private static boolean lastEnabled;

    static {
        var builder = new ModConfigSpec.Builder();
        ENABLED = builder.comment("Использовать модели Blue Seoul для городского транспорта Сеула.")
            .define("blueSeoul", true);
        CONFIG = builder.build();
    }

    public TrafficClient(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CONFIG);
        dependencyReady = ModList.get().isLoaded("mts") && ModList.get().isLoaded("blue_seoul_vehicles");
        visualsLoaded = ModList.get().isLoaded("seoulvisuals");
        if (dependencyReady) {
            if (visualsLoaded) {
                try {
                    var client = Class.forName("local.seoulvisuals.StreetClient", false,
                        TrafficClient.class.getClassLoader());
                    visualsBrake = MethodHandles.publicLookup().findStatic(client, "brakeLights",
                        MethodType.methodType(boolean.class, VehicleEntity.class));
                } catch (ReflectiveOperationException | LinkageError failure) {
                    LogUtils.getLogger().warn("Seoul traffic: SOL-02 brake hook unavailable", failure);
                }
            }
            bus.addListener(TrafficClient::registerReload);
            NeoForge.EVENT_BUS.addListener(TrafficClient::clientTick);
            NeoForge.EVENT_BUS.addListener(TrafficClient::localServerStarted);
            NeoForge.EVENT_BUS.addListener(TrafficClient::localServerStopped);
        }
    }

    private static void clientTick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        boolean active = enabled();
        if (lastLevel != level || (lastEnabled && !active)) Fleet.releaseOpaqueBuffers();
        lastLevel = level;
        lastEnabled = active;
    }

    private static void localServerStarted(ServerStartedEvent event) {
        var server = event.getServer();
        if (server.isDedicatedServer()) return;
        localSeoul = SeoulCity.locate(server).map(city -> new LocalSeoul(server, city)).orElse(null);
    }

    private static void localServerStopped(ServerStoppedEvent event) {
        localSeoul = null;
    }

    public static boolean inSeoul(VehicleEntity vehicle) {
        var region = Regions.at(vehicle);
        if (region.isPresent()) return region.get().id().equals("seoul");
        var local = localSeoul;
        return local != null && local.server() == Minecraft.getInstance().getSingleplayerServer()
            && vehicle.level().dimension() == Level.OVERWORLD && local.city().contains(vehicle.blockPosition());
    }

    static boolean brakeLights(VehicleEntity vehicle, boolean lowLight) {
        if (!lowLight) return false;
        if (!visualsLoaded) return Math.abs(vehicle.travelled(1F) - vehicle.travelled(0F)) < 0.075F;
        if (visualsBrake == null) return false;
        try {
            return (boolean) visualsBrake.invokeExact(vehicle);
        } catch (Error error) {
            throw error;
        } catch (Throwable failure) {
            visualsBrake = null;
            LogUtils.getLogger().warn("Seoul traffic: SOL-02 brake hook failed", failure);
            return false;
        }
    }

    private record LocalSeoul(MinecraftServer server, SeoulCity.Located city) {}

    public static boolean enabled() {
        return probeActive && dependencyReady && CONFIG.isLoaded() && ENABLED.get();
    }

    public static void probeEnabled(boolean active) {
        if (!ModList.get().isLoaded("sol04probe")) throw new IllegalStateException("Synthetic probe required");
        probeActive = active;
    }

    private static void registerReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> Fleet.clear());
    }
}
