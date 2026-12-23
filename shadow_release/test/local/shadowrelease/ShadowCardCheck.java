package local.shadowrelease;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import local.shadowrelease.client.systemui.MenuLayout;
import local.shadowrelease.client.systemui.ShadowCardLayout;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class ShadowCardCheck {
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);

    static void run() {
        // GUI-local coordinates for 1920×1080 at scales 2 and 4, and an odd-sized viewport.
        viewport(960, 540);
        viewport(480, 270);
        viewport(427, 241);
        verify(ShadowExtraction.inRange(Vec3.ZERO, new Vec3(0, 0, 12), 12), "range includes its outer edge");
        verify(!ShadowExtraction.inRange(Vec3.ZERO, new Vec3(0, 0, 12.01), 12), "target past the extraction range");
        verify(!ShadowExtraction.inRange(Vec3.ZERO, Vec3.ZERO, 12), "target at the eye has no aim direction");
        System.out.println("PASS: shadow card projection, overlap, reticle edges, range and no fallback");
    }

    private static void viewport(int width, int height) {
        var projection = new Matrix4f().perspective((float) Math.toRadians(70), (float) width / height, 0.05f, 128);
        ShadowCardLayout far = project(FIRST, projection, new Vec3(0, 0, -9), width, height);
        ShadowCardLayout near = project(SECOND, projection, new Vec3(0, 0, -5), width, height);
        verify(far != null && near != null, "visible targets project to cards");

        var painted = List.of(near, far).stream().sorted(ShadowCardLayout.PAINT_ORDER).toList();
        verify(painted.getFirst() == far && pick(painted, width, height) == near, "the frontmost painted card wins");
        verify(pick(List.of(far), width, height) == far, "a disappeared front card leaves the remaining visible card");
        verify(pick(List.of(), width, height) == null, "no card means no attempt");
        var sameDepth = project(FIRST, projection, new Vec3(0, 0, -5), width, height);
        verify(List.of(near, sameDepth).stream().sorted(ShadowCardLayout.PAINT_ORDER).toList().equals(List.of(sameDepth, near)),
            "UUID breaks depth ties consistently");

        var side = project(FIRST, projection, new Vec3(2, 0, -5), width, height);
        verify(side != null && pick(List.of(side), width, height) == null, "a visible card off the reticle is never selected");
        verify(project(FIRST, projection, new Vec3(0, 0, 5), width, height) == null, "behind the camera");
        verify(project(FIRST, projection, new Vec3(0, 0, -0.01), width, height) == null, "inside the near clipping plane");
        verify(project(FIRST, projection, new Vec3(40, 0, -5), width, height) == null, "outside the visible viewport");

        int centerX = (width - 15) / 2 + 7;
        var bounds = near.bounds();
        var boundary = new ShadowCardLayout(FIRST, new MenuLayout.Rect(centerX, bounds.y(), 1, bounds.height()),
            near.depth(), near.clipDepth());
        var beside = new ShadowCardLayout(SECOND, new MenuLayout.Rect(centerX + 1, bounds.y(), 1, bounds.height()),
            near.depth(), near.clipDepth());
        verify(pick(List.of(boundary, beside), width, height) == boundary, "hit test uses the same pixels as painting");

        var aim = near.pointAtReticle(new Matrix4f(projection).invert(), width, height);
        verify(Math.abs(aim.x) < 0.03 && Math.abs(aim.y) < 0.03 && Math.abs(aim.z + 5) < 0.001,
            "the wall check aims at the card depth");
    }

    private static ShadowCardLayout project(UUID uuid, Matrix4f matrix, Vec3 position, int width, int height) {
        return ShadowCardLayout.project(uuid, matrix, position, width, height, 100, 48);
    }

    private static ShadowCardLayout pick(List<ShadowCardLayout> painted, int width, int height) {
        return ShadowCardLayout.atReticle(painted, Function.identity(), width, height);
    }

    private static void verify(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
