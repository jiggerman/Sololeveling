package local.seouldiagnostic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Captures the test viewport after its observed sections are ready. */
final class CameraCapture {
    static final int READY_TICKS = 40;
    private static final int TIMEOUT_TICKS = 1800;
    private final String arguments;
    private final String filename;
    private final int dayTime;
    private final boolean rain;
    private final boolean batch;
    private int waited;
    private int stable;
    private boolean capturing;
    private volatile boolean pictureSaved;
    private volatile Scene scene;

    CameraCapture(String arguments) {
        this(arguments, "seoul-" + (Boolean.getBoolean("seouldiagnostic.reload") ? "reload" : "fresh") + ".png",
            6000, false, false);
    }

    CameraCapture(String arguments, String filename, int dayTime, boolean rain) {
        this(arguments, filename, dayTime, rain, true);
    }

    private CameraCapture(String arguments, String filename, int dayTime, boolean rain, boolean batch) {
        this.arguments = arguments;
        this.filename = filename;
        this.dayTime = dayTime;
        this.rain = rain;
        this.batch = batch;
    }

    boolean requested() {
        return !arguments.isEmpty();
    }

    boolean tick(Minecraft client) {
        if (capturing) return pictureSaved;
        if (batch) {
            client.mouseHandler.releaseMouse();
            KeyMapping.releaseAll();
        }
        ++waited;
        if (waited == 1 || batch && waited == 100 && !positionMatches(client, scene)) {
            var server = client.getSingleplayerServer();
            if (server == null) throw new IllegalStateException("Expected an integrated test server");
            client.options.hideGui = true;
            int fov = client.options.fov().get();
            double aspect = (double) client.getMainRenderTarget().width / client.getMainRenderTarget().height;
            double distance = Math.min(160, (client.options.getEffectiveRenderDistance() - 1) * 16);
            server.execute(() -> prepare(server, fov, aspect, distance));
        }

        var target = scene;
        if (target != null) {
            boolean cameraReady = positionMatches(client, target);
            int ready = 0;
            int present = 0;
            int states = 0;
            for (var hit : target.hits()) {
                var pos = hit.pos();
                var chunk = new ChunkPos(pos);
                if (!client.level.hasChunk(chunk.x, chunk.z)) continue;
                present++;
                if (client.level.getBlockState(pos) != hit.state()) continue;
                states++;
                if (client.levelRenderer.isSectionCompiled(pos)) ready++;
            }
            boolean queueEmpty = client.levelRenderer.getSectionRenderDispatcher().isQueueEmpty();
            stable = nextStableTicks(stable, cameraReady, ready, target.hits().size(), queueEmpty);
            if (stable >= READY_TICKS && (!batch || dayTime != 15400 || waited >= 320)) {
                capture(client, target);
            } else if (waited % 100 == 0 || waited == TIMEOUT_TICKS) {
                System.out.printf("SEOUL_CAMERA_WAIT ticks=%d position=%s visible=%d/%d present=%d matching=%d queue_empty=%s%n",
                    waited, cameraReady, ready, target.hits().size(), present, states, queueEmpty);
                if (batch && !cameraReady) {
                    var view = client.gameRenderer.getMainCamera();
                    System.out.printf("SEOUL_CAMERA_VIEW %s %f %f expected=%s %f %f%n", view.getPosition(),
                        view.getYRot(), view.getXRot(), target.eye(), target.yaw(), target.pitch());
                }
            }
        }
        if (!capturing && waited >= TIMEOUT_TICKS) {
            System.out.printf("SEOUL_CAMERA_TIMEOUT ticks=%d%n", waited);
            capturing = true;
            return true;
        }
        return false;
    }

    private static boolean positionMatches(Minecraft client, Scene target) {
        if (target == null) return false;
        var view = client.gameRenderer.getMainCamera();
        return view.getPosition().distanceToSqr(target.eye()) < 0.04
            && Math.abs(Mth.wrapDegrees(view.getYRot() - target.yaw())) < 0.1
            && Math.abs(view.getXRot() - target.pitch()) < 0.1;
    }

    static int nextStableTicks(int streak, boolean position, int ready, int total, boolean queueEmpty) {
        return position && total > 0 && ready == total && queueEmpty ? streak + 1 : 0;
    }

    private void prepare(MinecraftServer server, int fov, double aspect, double distance) {
        var player = server.getPlayerList().getPlayers().getFirst();
        var level = server.overworld();
        if (batch) {
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        }
        level.setDayTime(dayTime);
        level.setWeatherParameters(rain ? 0 : 6000, rain ? 6000 : 0, rain, false);
        player.setGameMode(GameType.SPECTATOR);
        var values = arguments.split(",");
        float yaw = Float.parseFloat(values[3]);
        float pitch = Float.parseFloat(values[4]);
        player.teleportTo(level, Double.parseDouble(values[0]), Double.parseDouble(values[1]),
            Double.parseDouble(values[2]), yaw, pitch);

        Vec3 eye = player.getEyePosition();
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 up = right.cross(forward).normalize();
        double scale = Math.tan(Math.toRadians(fov) / 2);
        var hits = new LinkedHashMap<BlockPos, BlockState>();
        for (int row = -3; row <= 3; row++) {
            for (int column = -4; column <= 4; column++) {
                Vec3 ray = forward.add(right.scale(column * 0.22 * scale * aspect)).add(up.scale(row * 0.28 * scale)).normalize();
                var hit = level.clip(new ClipContext(eye, eye.add(ray.scale(distance)), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.ANY, player));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    var pos = hit.getBlockPos();
                    hits.putIfAbsent(pos, level.getBlockState(pos));
                }
            }
        }
        var blocks = new ArrayList<SeenBlock>();
        hits.forEach((pos, state) -> blocks.add(new SeenBlock(pos, state)));
        scene = new Scene(eye, yaw, pitch, List.copyOf(blocks));
    }

    private void capture(Minecraft client, Scene target) {
        capturing = true;
        System.out.printf(Locale.ROOT, "SEOUL_CAMERA_READY xyz=%s yaw=%.2f pitch=%.2f blocks=%d stable_ticks=%d wait_ticks=%d%n",
            target.eye(), target.yaw(), target.pitch(), target.hits().size(), stable, waited);
        for (var hit : target.hits()) {
            System.out.printf("SEOUL_VISIBLE_BLOCK xyz=[%s] server=%s client=%s compiled=true%n",
                hit.pos().toShortString(), hit.state(), client.level.getBlockState(hit.pos()));
        }
        int width = client.getMainRenderTarget().width;
        int height = client.getMainRenderTarget().height;
        Screenshot.grab(client.gameDirectory, filename, client.getMainRenderTarget(), result -> {
            System.out.printf("SEOUL_SCREEN %s %dx%d%n", filename, width, height);
            pictureSaved = true;
        });
    }

    private record Scene(Vec3 eye, float yaw, float pitch, List<SeenBlock> hits) {}

    private record SeenBlock(BlockPos pos, BlockState state) {}
}
