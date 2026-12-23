package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.StatusTab;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.core.stat.StatType;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.StatusPanel;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StatusTab.class, remap = false)
public abstract class StatusTabMixin implements SystemTab, TabInput {
    @Shadow private static void allocate(ResourceKey<StatType> stat, int amount) { throw new AssertionError(); }
    @Unique private final StatusPanel shadowrelease$statusPanel = new StatusPanel();

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$layoutStatus(int x, int y, int w, int h, Consumer<AbstractWidget> add, CallbackInfo ci) {
        shadowrelease$statusPanel.init(new Rect(x, y, w, h), add, StatusTabMixin::allocate);
        ci.cancel();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$renderStatus(GuiGraphics g, int x, int y, int w, int h, int mx, int my,
                                            int accent, double openness, CallbackInfo ci) {
        shadowrelease$statusPanel.render(g, mx, my);
        ci.cancel();
    }

    @Override public boolean mouseClicked(double mx, double my, int button, int x, int y, int w, int h) {
        return shadowrelease$statusPanel.click(mx, my, button);
    }

    @Override public boolean scrollAt(double x, double y, double delta) {
        return shadowrelease$statusPanel.wheel(x, y, delta);
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        return shadowrelease$statusPanel.keyAt(key, focused);
    }
}
