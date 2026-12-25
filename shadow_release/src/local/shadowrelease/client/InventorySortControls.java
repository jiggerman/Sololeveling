package local.shadowrelease.client;

import com.monarchslegacy.client.screen.SystemInventoryScreen;
import local.shadowrelease.inventory.InventorySortPayload;
import local.shadowrelease.inventory.InventorySortPayload.Target;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class InventorySortControls {
    private InventorySortControls() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(InventorySortControls::init);
        NeoForge.EVENT_BUS.addListener(InventorySortControls::layout);
    }

    private static void init(ScreenEvent.Init.Post event) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null || !NetworkRegistry.hasChannel(connection, InventorySortPayload.TYPE.id())) return;

        if (event.getScreen() instanceof InventoryScreen screen) {
            event.addListener(new SortButton(screen, Target.BACKPACK));
        } else if (event.getScreen() instanceof SystemInventoryScreen screen
            && screen.getTitle().getContents() instanceof TranslatableContents title
            && title.getKey().equals("container.monarchslegacy.system_inventory")) {
            event.addListener(new SortButton(screen, Target.SYSTEM));
        }
    }

    private static void layout(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen || event.getScreen() instanceof SystemInventoryScreen)) return;
        for (var child : event.getScreen().children()) {
            if (child instanceof SortButton button) button.update();
        }
    }

    private static final class SortButton extends Button {
        private final AbstractContainerScreen<?> screen;
        private final Target target;

        SortButton(AbstractContainerScreen<?> screen, Target target) {
            super(0, 0, 74, 12, Component.translatable("shadowrelease.inventory.sort"),
                ignored -> PacketDistributor.sendToServer(new InventorySortPayload(target, screen.getMenu().containerId)),
                DEFAULT_NARRATION);
            this.screen = screen;
            this.target = target;
            setTooltip(Tooltip.create(Component.translatable(target == Target.BACKPACK
                ? "shadowrelease.inventory.sort.backpack" : "shadowrelease.inventory.sort.system")));
            update();
        }

        void update() {
            int right = screen.getGuiLeft() + screen.getXSize();
            int top = screen.getGuiTop();
            int x = right - getWidth() - 8;
            int y = top + screen.getYSize() + 3;
            if (target == Target.SYSTEM) {
                if (right + getWidth() + 8 <= screen.width) {
                    x = right + 4;
                    y = top + 3;
                } else if (top >= getHeight() + 4) {
                    y = top - getHeight() - 4;
                } else {
                    y = top + 126;
                }
            }
            setPosition(x, y);
            visible = !(screen instanceof InventoryScreen inventory && screen.width < 379
                && inventory.getRecipeBookComponent().isVisible());
            active = screen.getMenu().getCarried().isEmpty();
        }
    }
}
