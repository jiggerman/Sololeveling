package local.seoulvisualprobe;

import com.mojang.blaze3d.platform.GlUtil;
import com.monarchslegacy.core.travel.TravelNetwork;
import com.monarchslegacy.worldgen.city.SeoulCity;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = "seoulvisualprobe", dist = Dist.CLIENT)
public final class VisualProbe {
    private static final String WORLD = "VisualTest";
    private final ArrayList<Shot> shots = new ArrayList<>();
    private final FrameTiming timing = new FrameTiming(Integer.getInteger("seoulvisualprobe.measure", 0));
    private final TrafficWatch traffic = new TrafficWatch();
    private final HashSet<ResourceLocation> soundEvents = new HashSet<>();
    private boolean open;
    private boolean finished;
    private boolean previewRequested;
    private volatile boolean surveyed;
    private volatile boolean saved;
    private int shotIndex;
    private int joinedTicks;
    private int elapsed;
    private int ready;
    private volatile BlockPos focus;

    public VisualProbe() {
        if (!Files.isRegularFile(Path.of("seoul-visuals-test"))) return;
        if (Files.exists(Path.of("shots.csv"))) {
            try {
                for (String line : Files.readAllLines(Path.of("shots.csv"))) {
                    if (!line.isBlank() && !line.startsWith("#")) shots.add(Shot.parse(line));
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::frame);
        NeoForge.EVENT_BUS.addListener(this::sound);
        NeoForge.EVENT_BUS.addListener(traffic::tick);
        NeoForge.EVENT_BUS.addListener(this::survey);
        NeoForge.EVENT_BUS.addListener(this::initEra);
    }

    private void sound(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound == null) return;
        var id = sound.getLocation();
        if (id.getNamespace().equals("seoulvisuals") && soundEvents.add(id)) {
            System.out.printf("VISUAL_AUDIO %s dispatched%n", id);
        }
    }

    private void frame(RenderFrameEvent.Post event) {
        timing.frame();
    }

    private void initEra(ServerAboutToStartEvent event) {
        if (!Boolean.getBoolean("seoulvisualprobe.legacy")) return;
        Path file = event.getServer().getWorldPath(LevelResource.ROOT).resolve("data/monarchslegacy_seoul_era.dat");
        if (Files.exists(file)) return;
        var data = new CompoundTag();
        data.putString("era", "legacy");
        var root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        try {
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(root, file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void survey(ServerStartedEvent event) {
        var server = event.getServer();
        var level = server.overworld();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "sg seoul");
        var city = SeoulCity.locate(server).orElseThrow();
        System.out.printf("VISUAL_WORLD seed=%d era=%s dimension=%s visuals=%s fix=%s shadow=%s%n",
            level.getSeed(), city.era(), level.dimension().location(), version("seoulvisuals"),
            version("seoulgenfix"), version("shadowrelease"));
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        if (Boolean.getBoolean("seoulvisualprobe.survey")) WorldChecks.survey(level, city);
        surveyed = true;
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(value -> value.getModInfo().getVersion().toString()).orElse("-");
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (!open && client.screen instanceof TitleScreen title) {
            open = true;
            if (Boolean.getBoolean("seoulvisualprobe.background")) GLFW.glfwHideWindow(client.getWindow().getWindow());
            if (client.getLevelSource().levelExists(WORLD)) {
                client.createWorldOpenFlows().openWorld(WORLD, () -> client.setScreen(title));
            } else {
                client.createWorldOpenFlows().createFreshLevel(WORLD,
                    new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true,
                        new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(Long.getLong("seoulvisualprobe.seed", 170079L), true, false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getOptional(ResourceLocation.parse("monarchslegacy:seoul")).orElseThrow().createWorldDimensions(),
                    title);
            }
            return;
        }
        if (open && client.screen instanceof BackupConfirmScreen screen && client.getLevelSource().levelExists(WORLD)) {
            for (var child : screen.children()) {
                if (child instanceof Button button
                    && button.getMessage().getContents() instanceof TranslatableContents text
                    && text.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    button.onPress();
                    return;
                }
            }
        }
        if (finished || !surveyed || client.player == null || client.screen != null) return;
        joinedTicks++;
        if (Boolean.getBoolean("seoulvisualprobe.preview") && !previewRequested) {
            previewRequested = true;
            var server = client.getSingleplayerServer();
            server.execute(() -> {
                var level = server.overworld();
                var site = SeoulCity.locate(server).orElseThrow().centres(com.monarchslegacy.worldgen.city.DistrictKind.HOSPITAL).getFirst();
                var player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.CREATIVE);
                level.setDayTime(15400);
                level.setWeatherParameters(12000, 0, false, false);
                player.teleportTo(level, site.getX() + 1.5, site.getY(), site.getZ() + 7.5, 180F, 0F);
                System.out.printf("VISUAL_PREVIEW player=%s time=%d%n", player.blockPosition().toShortString(), level.getDayTime());
            });
        }
        if (shots.isEmpty() || shotIndex == shots.size()) {
            if (shots.isEmpty() && !Boolean.getBoolean("seoulvisualprobe.stay") && joinedTicks < 160) return;
            finished = true;
            System.out.printf("VISUAL_HARDWARE %s %s%n", GlUtil.getCpuInfo(), GlUtil.getRenderer());
            System.out.println("VISUAL_PASS");
            client.options.hideGui = false;
            if (!Boolean.getBoolean("seoulvisualprobe.stay")) client.stop();
            return;
        }
        if (saved) {
            shotIndex++;
            elapsed = 0;
            ready = 0;
            focus = null;
            saved = false;
            return;
        }
        Shot shot = shots.get(shotIndex);
        var server = client.getSingleplayerServer();
        if (++elapsed == 1) {
            client.options.hideGui = true;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = server.overworld();
                level.setDayTime(shot.time());
                level.setWeatherParameters(shot.rain() ? 0 : 12000, 12000, shot.rain(), false);
                player.connection.send(new ClientboundGameEventPacket(shot.rain()
                    ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0F));
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE,
                    shot.rain() ? 1F : 0F));
                cameraMode(player);
                player.teleportTo(level, shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch());
                focus = player.blockPosition();
            });
        }
        if (elapsed < 0 || focus == null) return;
        var camera = client.gameRenderer.getMainCamera();
        boolean atCamera = Math.abs(camera.getPosition().x - shot.x()) < 0.1
            && Math.abs(camera.getPosition().z - shot.z()) < 0.1
            && Math.abs(camera.getPosition().y - client.player.getEyeY()) < 0.12
            && Math.abs(Mth.wrapDegrees(camera.getYRot() - shot.yaw())) < 0.1;
        if (!atCamera && elapsed % 80 == 0) {
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                cameraMode(player);
                player.teleportTo(server.overworld(), shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch());
            });
        }
        var eye = camera.getPosition();
        var aim = eye.add(net.minecraft.world.phys.Vec3.directionFromRotation(shot.pitch(), shot.yaw()).scale(48));
        var hit = client.level.clip(new ClipContext(eye, aim, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        boolean sceneReady = atCamera && (hit.getType() == HitResult.Type.MISS
            ? client.level.hasChunkAt(focus) : client.levelRenderer.isSectionCompiled(hit.getBlockPos()));
        ready = sceneReady ? ready + 1 : 0;
        if (elapsed % 200 == 0 && !sceneReady) {
            System.out.printf("VISUAL_WAIT %s ticks=%d at_camera=%b eye=%s hit=%s%n",
                shot.name(), elapsed, atCamera, eye, hit.getBlockPos());
        }
        float rainLevel = client.level.getRainLevel(1F);
        boolean weatherReady = shot.rain() ? rainLevel >= 0.9F : rainLevel <= 0.1F;
        if (ready >= 35 && elapsed >= 310 && weatherReady) {
            BlockPos center = focus;
            if (!timing.complete(() -> server.execute(() -> traffic.begin(server.overworld(), shot.name(), center)))) return;
            elapsed = Integer.MIN_VALUE;
            int width = client.getMainRenderTarget().width;
            int height = client.getMainRenderTarget().height;
            int fov = client.options.fov().get();
            server.execute(() -> {
                traffic.report(server.overworld());
                WorldChecks.scene(server.overworld(), shot.name(), center);
            });
            timing.report(shot.name());
            Screenshot.grab(client.gameDirectory, shot.name() + ".png", client.getMainRenderTarget(), result -> {
                System.out.printf(Locale.ROOT, "VISUAL_FRAME %s %dx%d scale=%s fov=%d eye=%s yaw=%.1f pitch=%.1f time=%d rain=%.2f%n",
                    shot.name(), width, height, client.getWindow().getGuiScale(), fov, eye, shot.yaw(), shot.pitch(), shot.time(), rainLevel);
                saved = true;
            });
        } else if (elapsed > 1800) {
            throw new IllegalStateException("Test scene did not become ready: " + shot.name());
        }
    }

    private static void cameraMode(net.minecraft.server.level.ServerPlayer player) {
        if (Integer.getInteger("seoulvisualprobe.measure", 0) == 0) {
            player.setGameMode(GameType.SPECTATOR);
        } else {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
    }

    private record Shot(String name, double x, double y, double z, float yaw, float pitch, long time, boolean rain) {
        static Shot parse(String line) {
            String[] fields = line.strip().split(",", -1);
            if (fields.length != 8 || !fields[0].matches("[a-z0-9-]+")) throw new IllegalArgumentException(line);
            return new Shot(fields[0], Double.parseDouble(fields[1]), Double.parseDouble(fields[2]),
                Double.parseDouble(fields[3]), Float.parseFloat(fields[4]), Float.parseFloat(fields[5]),
                Long.parseLong(fields[6]), Boolean.parseBoolean(fields[7]));
        }
    }
}
