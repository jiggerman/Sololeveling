package local.shadowrelease.client.systemui;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

public record ShadowCardLayout(UUID uuid, Rect bounds, float depth, float clipDepth) {
    public static final Comparator<ShadowCardLayout> PAINT_ORDER =
        Comparator.comparingDouble(ShadowCardLayout::depth).reversed().thenComparing(ShadowCardLayout::uuid);

    public static ShadowCardLayout project(UUID uuid, Matrix4fc projection, Vec3 relative,
            int width, int height, int cardWidth, int cardHeight) {
        var clip = projection.transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
        if (clip.w <= 0 || Math.abs(clip.z) > clip.w) return null;
        float x = (1 + clip.x / clip.w) * width / 2;
        float y = (1 - clip.y / clip.w) * height / 2;
        if (!Float.isFinite(x) || !Float.isFinite(y) || x <= -cardWidth || x >= width + cardWidth
            || y <= -cardHeight || y >= height + cardHeight) return null;
        var bounds = new Rect(Math.round(x - cardWidth / 2f), Math.round(y - cardHeight / 2f), cardWidth, cardHeight);
        if (bounds.right() <= 0 || bounds.x() >= width || bounds.bottom() <= 0 || bounds.y() >= height) return null;
        return new ShadowCardLayout(uuid, bounds, clip.w, clip.z / clip.w);
    }

    public static <T> T atReticle(List<T> painted, Function<T, ShadowCardLayout> layout, int width, int height) {
        for (T card : painted.reversed()) {
            if (layout.apply(card).bounds().contains(reticle(width), reticle(height))) return card;
        }
        return null;
    }

    public Vec3 pointAtReticle(Matrix4fc inverseProjection, int width, int height) {
        float x = 2 * reticle(width) / width - 1;
        float y = 1 - 2 * reticle(height) / height;
        Vector4f point = inverseProjection.transform(new Vector4f(x, y, clipDepth, 1));
        return new Vec3(point.x / point.w, point.y / point.w, point.z / point.w);
    }

    private static float reticle(int size) {
        // Vanilla centers its 15-pixel crosshair using integer GUI coordinates.
        return (size - 15) / 2 + 7.5f;
    }
}
