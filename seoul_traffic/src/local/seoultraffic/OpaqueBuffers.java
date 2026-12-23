package local.seoultraffic;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class OpaqueBuffers {
    private static final int MAX_BYTES = 48 * 1024 * 1024;
    private static final int MAX_BUFFERS = 128;
    private static final Map<Key, Cached> CACHE = new LinkedHashMap<>(32, 0.75F, true);
    private static final VertexFormat.Mode MODE = VertexFormat.Mode.TRIANGLES;
    private static int bytes;

    private OpaqueBuffers() {}

    static final class Batch implements AutoCloseable {
        private RenderType type;
        private ShaderInstance shader;
        private VertexBuffer bound;
        private Vector3f light0;
        private Vector3f light1;
        private final Matrix4f modelView = new Matrix4f();
        private final Vector3f localLight = new Vector3f();

        boolean draw(Fleet.Mesh mesh, PoseStack.Pose pose, int light, boolean night, boolean brake) {
            if (mesh.opaqueVertices() == 0) return true;
            var requested = RenderType.entityCutoutNoCull(mesh.texture());
            boolean newMaterial = type != requested;
            if (newMaterial) {
                close();
                type = requested;
                type.setupRenderState();
                shader = RenderSystem.getShader();
                if (shader == null || shader != GameRenderer.getRendertypeEntityCutoutNoCullShader()
                    || shader.MODEL_VIEW_MATRIX == null) {
                    close();
                    return false;
                }
            }

            var key = new Key(mesh, light, night && !mesh.headlights().isEmpty(), brake && !mesh.brakes().isEmpty());
            var cached = CACHE.get(key);
            if (cached == null) {
                cached = upload(key);
                bound = null;
            }
            if (cached == null) {
                close();
                return false;
            }

            modelView.set(RenderSystem.getModelViewMatrix()).mul(pose.pose());
            if (newMaterial) {
                shader.setDefaultUniforms(MODE, modelView, RenderSystem.getProjectionMatrix(),
                    Minecraft.getInstance().getWindow());
                light0 = readLight(shader.LIGHT0_DIRECTION);
                light1 = readLight(shader.LIGHT1_DIRECTION);
            } else {
                shader.MODEL_VIEW_MATRIX.set(modelView);
                shader.MODEL_VIEW_MATRIX.upload();
            }
            moveLightToMeshSpace(shader.LIGHT0_DIRECTION, light0, pose.normal(), !newMaterial);
            moveLightToMeshSpace(shader.LIGHT1_DIRECTION, light1, pose.normal(), !newMaterial);
            if (newMaterial) shader.apply();
            if (bound != cached.buffer()) {
                cached.buffer().bind();
                bound = cached.buffer();
            }
            bound.draw();
            return true;
        }

        private void moveLightToMeshSpace(Uniform uniform, Vector3f original, Matrix3f normalMatrix, boolean upload) {
            if (original == null) return;
            // Inverse rotation preserves the dot product with a rotated mesh normal.
            normalMatrix.transformTranspose(original, localLight);
            uniform.set(localLight.x, localLight.y, localLight.z);
            if (upload) uniform.upload();
        }

        @Override
        public void close() {
            if (type == null) return;
            try {
                VertexBuffer.unbind();
                if (shader != null) {
                    restoreLight(shader.LIGHT0_DIRECTION, light0);
                    restoreLight(shader.LIGHT1_DIRECTION, light1);
                    shader.clear();
                }
            } finally {
                type.clearRenderState();
                type = null;
                shader = null;
                bound = null;
                light0 = null;
                light1 = null;
            }
        }
    }

    private static Vector3f readLight(Uniform uniform) {
        if (uniform == null) return null;
        var values = uniform.getFloatBuffer();
        return new Vector3f(values.get(0), values.get(1), values.get(2));
    }

    private static void restoreLight(Uniform uniform, Vector3f original) {
        if (original != null) uniform.set(original.x, original.y, original.z);
    }

    private static Cached upload(Key key) {
        int size = key.mesh().opaqueVertices() * DefaultVertexFormat.NEW_ENTITY.getVertexSize();
        if (size <= 0 || size > MAX_BYTES) return null;
        var old = CACHE.values().iterator();
        while (old.hasNext() && (bytes + size > MAX_BYTES || CACHE.size() >= MAX_BUFFERS)) {
            var entry = old.next();
            entry.buffer().close();
            bytes -= entry.bytes();
            old.remove();
        }

        try (var storage = new ByteBufferBuilder(size)) {
            var builder = new BufferBuilder(storage, MODE, DefaultVertexFormat.NEW_ENTITY);
            for (var group : key.mesh().geometry()) {
                if (group.isTranslucent) continue;
                boolean lit = (key.headlights() && key.mesh().headlights().contains(group.name))
                    || (key.brake() && key.mesh().brakes().contains(group.name));
                int mappedLight = lit ? LightTexture.FULL_BRIGHT : key.light();
                var vertices = group.vertices;
                for (int i = 0; i < vertices.limit(); i += 8) {
                    builder.addVertex(vertices.get(i + 5), vertices.get(i + 6), vertices.get(i + 7), -1,
                        vertices.get(i + 3), vertices.get(i + 4), OverlayTexture.NO_OVERLAY, mappedLight,
                        vertices.get(i), vertices.get(i + 1), vertices.get(i + 2));
                }
            }
            var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try {
                buffer.bind();
                buffer.upload(builder.buildOrThrow());
            } catch (RuntimeException | LinkageError failure) {
                buffer.close();
                throw failure;
            } finally {
                VertexBuffer.unbind();
            }
            var entry = new Cached(buffer, size);
            CACHE.put(key, entry);
            bytes += size;
            return entry;
        }
    }

    static void clear() {
        for (var entry : CACHE.values()) entry.buffer().close();
        CACHE.clear();
        bytes = 0;
    }

    static int bytes() {
        return bytes;
    }

    private record Key(Fleet.Mesh mesh, int light, boolean headlights, boolean brake) {}
    private record Cached(VertexBuffer buffer, int bytes) {}
}
