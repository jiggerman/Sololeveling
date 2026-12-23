package local.shadowrelease.client.systemui;

import net.minecraft.client.gui.components.events.GuiEventListener;

/** Input that needs the actual pointer or the current focus. */
public interface TabInput {
    default boolean scrollAt(double x, double y, double delta) { return false; }
    default boolean keyAt(int key, GuiEventListener focused) { return false; }
    default boolean dismiss(GuiEventListener focused) { return false; }
    default boolean beforeWidgets() { return false; }
}
