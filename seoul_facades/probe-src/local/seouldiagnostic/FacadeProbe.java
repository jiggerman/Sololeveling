package local.seouldiagnostic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.monarchslegacy.worldgen.city.SeoulCity;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = "seouldiagnostic", value = Dist.CLIENT)
public final class FacadeProbe {
    private static final JsonObject OPTIONS = options();
    private static volatile boolean surveyFinished;
    private static int cameraIndex;
    private static int spawnTicks;
    private static int savedCameras;
    private static CameraCapture capture;

    private FacadeProbe() {}

    @SubscribeEvent
    public static void survey(ServerStartedEvent event) {
        if (OPTIONS == null) return;
        var server = event.getServer();
        if (OPTIONS.get("stand").getAsBoolean()) FacadeStand.build(server.overworld());
        var city = SeoulCity.locate(server);
        city.flatMap(SeoulCity.Located::net).ifPresent(layout -> {
            for (var parcel : layout.parcels()) {
                System.out.printf("SEOUL_FACADE_PARCEL\t%s\t%d\t%d\t%d\t%d\t%d\t%s%n",
                    parcel.key(), parcel.x(), parcel.y(), parcel.z(), parcel.sizeX(), parcel.sizeZ(), parcel.front());
            }
            for (var plot : SeoulQuarters.audit(layout)) {
                System.out.printf("SEOUL_FACADE_PLOT\t%s\t%d\t%d\t%d\t%d\t%s\t%s\t%s%n",
                    plot.islet(), plot.x(), plot.z(), plot.sizeX(), plot.sizeZ(), plot.front(), plot.building(), plot.shops());
            }
        });
        surveyFinished = true;
    }

    @SubscribeEvent
    public static void inventory(PlayerEvent.PlayerLoggedInEvent event) {
        if (OPTIONS == null || !OPTIONS.get("preservation").getAsBoolean()
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        var fixture = new ItemStack(Items.AMETHYST_SHARD, 7);
        fixture.set(DataComponents.CUSTOM_NAME, Component.literal("Контроль SOL-03"));
        boolean reopening = OPTIONS.get("reopen").getAsBoolean();
        if (!reopening) player.getInventory().setItem(8, fixture);
        if (ItemStack.matches(fixture, player.getInventory().getItem(8))) {
            System.out.printf("SEOUL_FACADE_INVENTORY_PASS reload=%s slot=8 count=7%n", reopening);
        }
    }

    @SubscribeEvent
    public static void capture(ClientTickEvent.Post event) {
        if (!surveyFinished) return;
        var cameras = OPTIONS.getAsJsonArray("cameras");
        if (cameraIndex >= cameras.size()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.screen != null) return;
        if (spawnTicks < 30) {
            spawnTicks++;
            return;
        }
        String file = "facade-%02d.png".formatted(cameraIndex + 1);
        if (capture == null) {
            capture = new CameraCapture(cameras.get(cameraIndex).getAsString(), file,
                OPTIONS.get("time").getAsInt(), OPTIONS.get("weather").getAsString().equals("rain"));
        }
        if (!capture.tick(client)) return;
        capture = null;
        try {
            if (Files.isRegularFile(Path.of("screenshots", file))) savedCameras++;
            if (++cameraIndex == cameras.size()) {
                if (savedCameras == cameraIndex) {
                    Files.writeString(Path.of("facades-cameras.ok"), Integer.toString(cameraIndex));
                }
                client.stop();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject options() {
        if (!Files.isRegularFile(Path.of("seoul-test-profile"))) return null;
        var file = Path.of("facades-probe.json");
        if (!Files.isRegularFile(file)) return null;
        try (var reader = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
