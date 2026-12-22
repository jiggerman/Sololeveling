package local.seoultraffic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.monarchslegacy.entity.VehicleEntity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import minecrafttransportsimulator.items.components.AItemSubTyped;
import minecrafttransportsimulator.items.instances.ItemVehicle;
import minecrafttransportsimulator.jsondefs.AJSONMultiModelProvider;
import minecrafttransportsimulator.jsondefs.JSONPart;
import minecrafttransportsimulator.jsondefs.JSONPartDefinition;
import minecrafttransportsimulator.packloading.PackParser;
import minecrafttransportsimulator.rendering.AModelParser;
import minecrafttransportsimulator.rendering.RenderableVertices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.slf4j.Logger;

public final class Fleet {
    private static final String PACK = "blue_seoul_vehicles";
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<TrafficSelection, VehicleModel> MODELS = new EnumMap<>(TrafficSelection.class);
    private static final Set<TrafficSelection> FAILED = EnumSet.noneOf(TrafficSelection.class);
    private static final Map<String, List<RenderableVertices>> GEOMETRY = new HashMap<>();

    private static final Map<TrafficSelection, Integer> BENCH_RENDERS = new EnumMap<>(TrafficSelection.class);
    private static boolean measuring;
    private static long measuredRenderNanos;
    private static UUID observed;
    private static int observedRenders;

    private Fleet() {}

    public static void measure(boolean enabled) {
        BENCH_RENDERS.clear();
        measuredRenderNanos = 0;
        measuring = enabled;
    }

    public static Map<TrafficSelection, Integer> measuredRenders() {
        return Map.copyOf(BENCH_RENDERS);
    }

    public static double meanRenderMs() {
        int count = BENCH_RENDERS.values().stream().mapToInt(Integer::intValue).sum();
        return count == 0 ? 0 : measuredRenderNanos / (count * 1_000_000.0);
    }

    public static int opaqueBufferBytes() {
        return OpaqueBuffers.bytes();
    }

    public static void observe(UUID subject) {
        observed = subject;
        observedRenders = 0;
    }

    public static int observedRenders() {
        return observedRenders;
    }

    static void clear() {
        MODELS.clear();
        FAILED.clear();
        GEOMETRY.clear();
        releaseOpaqueBuffers();
    }

    static void releaseOpaqueBuffers() {
        OpaqueBuffers.clear();
    }

    public static boolean render(VehicleEntity entity, float partialTick, PoseStack stack,
                                 MultiBufferSource buffers, int packedLight) {
        double cameraDistance = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(
            entity.getX(), entity.getY(), entity.getZ());
        if (cameraDistance > 36 * 36) return false;
        long began = measuring ? System.nanoTime() : 0;

        var selection = TrafficSelection.select(entity.kind().name(), entity.getUUID());
        if (selection == null || FAILED.contains(selection)) return false;
        VehicleModel car;
        try {
            car = MODELS.computeIfAbsent(selection, Fleet::prepare);
        } catch (RuntimeException | LinkageError error) {
            fail(selection, error);
            return false;
        }

        long hour = Math.floorMod(entity.level().getDayTime(), 24000L);
        boolean night = hour >= 11700 || hour <= 700 || entity.level().isRaining();
        float distance = entity.travelled(partialTick);
        boolean brake = TrafficClient.brakeLights(entity, night);

        var position = new Vector3f();
        var normal = new Vector3f();
        stack.pushPose();
        try (var opaque = new OpaqueBuffers.Batch()) {
            float yaw = entity.getViewYRot(partialTick);
            var road = roadPose(entity, car, partialTick, yaw);
            stack.translate(0, road.height(), 0);
            stack.mulPose(Axis.YP.rotationDegrees(-yaw));
            stack.mulPose(Axis.XP.rotationDegrees(road.pitch()));
            stack.scale(car.scale(), car.scale(), car.scale());
            stack.translate(-car.centerX(), -car.ground(), -car.centerZ());
            drawOpaque(opaque, car.body(), stack, buffers, packedLight, night, brake, true, position, normal);
            for (var part : car.parts()) {
                if (part.seat() && cameraDistance > 20 * 20) continue;
                stack.pushPose();
                try {
                    var slot = part.slot();
                    stack.translate(slot.pos.x, slot.pos.y, slot.pos.z);
                    if (slot.rot != null) {
                        var angles = slot.rot.angles;
                        stack.mulPose(Axis.YP.rotationDegrees((float) angles.y));
                        stack.mulPose(Axis.XP.rotationDegrees((float) angles.x));
                        stack.mulPose(Axis.ZP.rotationDegrees((float) angles.z));
                    }
                    if (slot.partScale != null) {
                        stack.scale((float) slot.partScale.x, (float) slot.partScale.y, (float) slot.partScale.z);
                    }
                    if (part.wheelRadius() > 0) {
                        float angle = (float) Math.toDegrees(distance / (car.scale() * part.wheelRadius()));
                        stack.mulPose(Axis.XP.rotationDegrees(slot.isMirrored ? -angle : angle));
                    }
                    drawOpaque(opaque, part.mesh(), stack, buffers, packedLight, night, brake, uniformScale(slot), position, normal);
                    if (part.mesh().transparent()) {
                        opaque.close();
                        draw(part.mesh(), stack, buffers, packedLight, night, brake, true, position, normal);
                    }
                } finally {
                    stack.popPose();
                }
            }
            opaque.close();
            draw(car.body(), stack, buffers, packedLight, night, brake, true, position, normal);
            if (observed != null && observed.equals(entity.getUUID())) observedRenders++;
            if (measuring) {
                BENCH_RENDERS.merge(selection, 1, Integer::sum);
                measuredRenderNanos += System.nanoTime() - began;
            }
        } catch (RuntimeException | LinkageError error) {
            fail(selection, error);
        } finally {
            stack.popPose();
        }
        return true;
    }

    private static void fail(TrafficSelection key, Throwable error) {
        if (FAILED.add(key)) LOG.warn("Seoul traffic: stock renderer after failure for {}", key, error);
    }

    private static VehicleModel prepare(TrafficSelection key) {
        Object item = PackParser.getItem(PACK, key.name, key.variant);
        if (!(item instanceof ItemVehicle vehicle)) throw new IllegalStateException("Missing vehicle " + key);
        var parts = new ArrayList<PlacedPart>();
        var occupied = new HashSet<String>();
        var constants = vehicle.subDefinition.constants == null ? List.of() : vehicle.subDefinition.constants;
        float ground = Float.POSITIVE_INFINITY;
        int wheels = 0;
        float rearAxle = Float.POSITIVE_INFINITY;
        float frontAxle = Float.NEGATIVE_INFINITY;
        var slots = vehicle.definition.parts;
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            String partId = slot.defaultPart;
            if (slot.conditionalDefaultParts != null) {
                for (var choice : slot.conditionalDefaultParts.entrySet()) {
                    if (constants.contains(choice.getKey())) {
                        partId = choice.getValue();
                        break;
                    }
                }
            }
            if (partId == null) continue;
            occupied.add("part_present_" + (i + 1));
            if (partId.equals("mts:invisible_seat")
                || (slot.types != null && slot.types.stream().anyMatch(type -> type.startsWith("engine_")))) continue;
            String[] id = partId.split(":", 2);
            if (id.length != 2) throw new IllegalStateException("Invalid part " + partId);
            var partItem = PackParser.getItem(id[0], id[1]);
            if (!(partItem instanceof AItemSubTyped<?> part) || !(part.definition instanceof JSONPart definition)) {
                throw new IllegalStateException("Missing part " + partId);
            }
            float radius = 0;
            var mesh = mesh(part, Set.of());
            if (definition.ground != null && definition.ground.isWheel) {
                radius = -bounds(mesh)[2];
                if (!(radius > 0)) throw new IllegalStateException("Invalid wheel " + partId);
                ground = Math.min(ground, (float) slot.pos.y - radius);
                rearAxle = Math.min(rearAxle, (float) slot.pos.z);
                frontAxle = Math.max(frontAxle, (float) slot.pos.z);
                wheels++;
            }
            boolean seat = slot.types != null && slot.types.stream().anyMatch(type -> type.startsWith("seat"));
            parts.add(new PlacedPart(mesh, slot, radius, seat));
        }
        if (wheels != key.wheels) throw new IllegalStateException("Incorrect wheel count " + wheels);

        var hidden = new HashSet<String>();
        var animations = vehicle.definition.rendering.animatedObjects;
        if (animations != null) {
            for (var group : animations) {
                if (group.animations == null) continue;
                for (var animation : group.animations) {
                    if (!animation.animationType.name().equalsIgnoreCase("visibility")) continue;
                    String variable = animation.variable;
                    if ((variable.startsWith("!part_present_") && occupied.contains(variable.substring(1)))
                        || variable.equals("IN SERVICE") || variable.equals("!IN SERVICE")
                        || variable.equals("left_turn_signal") || variable.equals("right_turn_signal")) {
                        hidden.add(group.objectName);
                    }
                }
            }
        }
        var body = mesh(vehicle, hidden);
        float[] extents = bounds(body);
        float scale = key.scale(extents[1] - extents[0], extents[5] - extents[4]);
        if (!Float.isFinite(scale) || scale < 0.5F || scale > 1F) {
            throw new IllegalStateException("Unsuitable scale " + scale);
        }
        LOG.info("SOL04_READY {} parts={} wheels={} scale={} ground={}", key, parts.size(), wheels, scale, ground);
        float centerZ = (extents[4] + extents[5]) / 2;
        return new VehicleModel(body, List.copyOf(parts), scale, (extents[0] + extents[1]) / 2,
            ground, centerZ, (rearAxle - centerZ) * scale, (frontAxle - centerZ) * scale);
    }

    private static RoadPose roadPose(VehicleEntity entity, VehicleModel car, float partialTick, float yaw) {
        var center = entity.getPosition(partialTick);
        var forward = Vec3.directionFromRotation(0, yaw);
        double rearY = pavement(entity, center.add(forward.scale(car.rearAxle())));
        double frontY = pavement(entity, center.add(forward.scale(car.frontAxle())));
        return RoadPose.fit(car.rearAxle(), car.frontAxle(), rearY - center.y, frontY - center.y);
    }

    private static double pavement(VehicleEntity entity, Vec3 point) {
        var hit = entity.level().clip(new ClipContext(point.add(0, 1.05, 0), point.add(0, -1.05, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().y : Double.NaN;
    }

    private static Mesh mesh(AItemSubTyped<?> item, Set<String> hidden) {
        AJSONMultiModelProvider definition = item.definition;
        String model = definition.getModelLocation(item.subDefinition);
        String texture = definition.getTextureLocation(item.subDefinition, 0);
        if (model == null || texture == null) throw new IllegalStateException("Incomplete part " + definition.systemName);
        if (!texture.startsWith("/assets/")) throw new IllegalStateException("Invalid texture path " + texture);
        var location = ResourceLocation.parse(texture.substring(8).replaceFirst("/", ":"));
        if (Minecraft.getInstance().getResourceManager().getResource(location).isEmpty()) {
            throw new IllegalStateException("Missing texture " + location);
        }
        var geometry = GEOMETRY.computeIfAbsent(model, name -> AModelParser.parseModel(name, false));
        if (geometry.isEmpty() || AModelParser.isMissingModel(geometry)) {
            throw new IllegalStateException("Missing model " + model);
        }
        var groups = geometry.stream().filter(group -> !hidden.contains(group.name)).toList();
        if (groups.isEmpty() || groups.stream().anyMatch(group -> group.vertices.limit() % 24 != 0)) {
            throw new IllegalStateException("Incomplete triangle data " + model);
        }
        var headlights = new HashSet<String>();
        var brakes = new HashSet<String>();
        if (definition.rendering.lightObjects != null) {
            for (var lamp : definition.rendering.lightObjects) {
                if (lamp.brightnessAnimations == null) continue;
                for (var animation : lamp.brightnessAnimations) {
                    if ("headlight".equals(animation.variable)) headlights.add(lamp.objectName);
                    if ("brake".equals(animation.variable)) brakes.add(lamp.objectName);
                }
            }
        }
        int opaqueVertices = groups.stream().filter(group -> !group.isTranslucent)
            .mapToInt(group -> group.vertices.limit() / 8).sum();
        return new Mesh(location, groups, Set.copyOf(headlights), Set.copyOf(brakes), opaqueVertices,
            groups.stream().anyMatch(group -> group.isTranslucent));
    }

    private static float[] bounds(Mesh mesh) {
        float[] limits = {Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (var group : mesh.geometry()) {
            for (int i = 0; i < group.vertices.limit(); i += 8) {
                for (int axis = 0; axis < 3; axis++) {
                    float value = group.vertices.get(i + 5 + axis);
                    limits[axis * 2] = Math.min(limits[axis * 2], value);
                    limits[axis * 2 + 1] = Math.max(limits[axis * 2 + 1], value);
                }
            }
        }
        return limits;
    }

    private static boolean uniformScale(JSONPartDefinition slot) {
        var scale = slot.partScale;
        return scale == null || (scale.x == scale.y && scale.y == scale.z && scale.x > 0);
    }

    private static void drawOpaque(OpaqueBuffers.Batch batch, Mesh mesh, PoseStack stack, MultiBufferSource buffers,
                                   int packedLight,
                                   boolean night, boolean brake, boolean canCache, Vector3f position, Vector3f normal) {
        if (!canCache || !batch.draw(mesh, stack.last(), packedLight, night, brake)) {
            batch.close();
            draw(mesh, stack, buffers, packedLight, night, brake, false, position, normal);
        }
    }

    private static void draw(Mesh mesh, PoseStack stack, MultiBufferSource buffers, int packedLight,
                             boolean night, boolean brake, boolean transparent, Vector3f position, Vector3f normal) {
        var pose = stack.last();
        VertexConsumer out = null;
        for (var group : mesh.geometry()) {
            if (group.isTranslucent != transparent) continue;
            if (out == null) {
                out = buffers.getBuffer(transparent ? RenderType.entityTranslucent(mesh.texture())
                    : RenderType.entityCutoutNoCull(mesh.texture()));
            }
            boolean lit = (brake && mesh.brakes().contains(group.name))
                || (night && mesh.headlights().contains(group.name));
            int light = lit ? LightTexture.FULL_BRIGHT : packedLight;
            for (int index = 0; index < group.vertices.limit(); index += 24) {
                vertex(out, pose, group, index, light, position, normal, false);
                vertex(out, pose, group, index + 8, light, position, normal, false);
                vertex(out, pose, group, index + 16, light, position, normal, true);
            }
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, RenderableVertices group, int i, int light,
                               Vector3f position, Vector3f normal, boolean repeat) {
        var v = group.vertices;
        pose.pose().transformPosition(v.get(i + 5), v.get(i + 6), v.get(i + 7), position);
        pose.transformNormal(v.get(i), v.get(i + 1), v.get(i + 2), normal);
        float u = v.get(i + 3);
        float uvY = v.get(i + 4);
        out.addVertex(position.x, position.y, position.z, -1, u, uvY, OverlayTexture.NO_OVERLAY, light,
            normal.x, normal.y, normal.z);
        if (repeat) {
            out.addVertex(position.x, position.y, position.z, -1, u, uvY, OverlayTexture.NO_OVERLAY, light,
                normal.x, normal.y, normal.z);
        }
    }

    record Mesh(ResourceLocation texture, List<RenderableVertices> geometry,
                        Set<String> headlights, Set<String> brakes, int opaqueVertices, boolean transparent) {}
    private record PlacedPart(Mesh mesh, JSONPartDefinition slot, float wheelRadius, boolean seat) {}
    private record VehicleModel(Mesh body, List<PlacedPart> parts, float scale, float centerX,
                                float ground, float centerZ, float rearAxle, float frontAxle) {}
}
