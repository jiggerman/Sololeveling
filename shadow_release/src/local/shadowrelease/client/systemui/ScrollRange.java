package local.shadowrelease.client.systemui;

import org.lwjgl.glfw.GLFW;

public final class ScrollRange {
    private ScrollRange() {}

    public static int clamp(int position, int total, int visible) {
        return Math.clamp(position, 0, Math.max(0, total - visible));
    }

    public static int reveal(int position, int index, int total, int visible) {
        if (index < position) return clamp(index, total, visible);
        if (index >= position + visible) return clamp(index - visible + 1, total, visible);
        return clamp(position, total, visible);
    }

    public static int keyDelta(int key, int page) {
        return switch (key) {
            case GLFW.GLFW_KEY_UP -> -1;
            case GLFW.GLFW_KEY_DOWN -> 1;
            case GLFW.GLFW_KEY_PAGE_UP -> -Math.max(1, page);
            case GLFW.GLFW_KEY_PAGE_DOWN -> Math.max(1, page);
            case GLFW.GLFW_KEY_HOME -> -Integer.MAX_VALUE / 2;
            case GLFW.GLFW_KEY_END -> Integer.MAX_VALUE / 2;
            default -> 0;
        };
    }
}
