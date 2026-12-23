package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.ArmyTab;
import com.monarchslegacy.client.screen.HunterTreeTab;
import com.monarchslegacy.client.screen.StatusTab;
import com.monarchslegacy.client.screen.SystemMenuScreen;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.client.ui.GoldText;
import com.monarchslegacy.core.shop.GoldService;
import java.util.ArrayList;
import java.util.List;
import local.shadowrelease.client.systemui.MenuLayout;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.client.systemui.TabInput;
import local.shadowrelease.client.systemui.MenuSkin.Control;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SystemMenuScreen.class, remap = false)
public abstract class SystemMenuMixin extends Screen {
    @Shadow @Final @Mutable private List<SystemTab> tabs;
    @Shadow @Final @Mutable private boolean player;
    @Shadow private static int activeTab;
    @Shadow private Component inventoryLabel() { throw new AssertionError(); }
    @Unique private MenuLayout shadowrelease$layout;
    @Unique private final List<Control> shadowrelease$tabs = new ArrayList<>();
    @Unique private Control shadowrelease$before;
    @Unique private Control shadowrelease$after;
    @Unique private int shadowrelease$first;
    @Unique private boolean shadowrelease$overflow;

    protected SystemMenuMixin(Component title) { super(title); }

    @Unique
    private boolean shadowrelease$status() { return tabs.get(activeTab) instanceof StatusTab; }

    @Inject(method = "contentX", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$contentX(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(shadowrelease$layout.body().x());
    }

    @Inject(method = "contentY", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$contentY(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(shadowrelease$layout.body().y());
    }

    @Inject(method = "contentWidth", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$contentWidth(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(shadowrelease$layout.body().width());
    }

    @ModifyConstant(method = {"init", "render", "mouseClicked", "mouseScrolled"}, constant = @Constant(intValue = 112), require = 4, allow = 4)
    private int shadowrelease$contentHeight(int previous) { return shadowrelease$layout.body().height(); }

    @Inject(method = "init", at = @At("HEAD"))
    private void shadowrelease$measure(CallbackInfo ci) {
        activeTab = Math.clamp(activeTab, 0, tabs.size() - 1);
        shadowrelease$layout = MenuLayout.of(width, height, shadowrelease$status());
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void shadowrelease$navigation(CallbackInfo ci) {
        shadowrelease$tabs.clear();
        for (int i = 0; i < tabs.size(); i++) {
            int target = i;
            Control control = new Control(tabs.get(i).title(), () -> shadowrelease$switch(target, true), true);
            control.selected = i == activeTab;
            control.setTooltip(Tooltip.create(tabs.get(i).title()));
            shadowrelease$tabs.add(addRenderableWidget(control));
        }
        shadowrelease$before = addRenderableWidget(new Control(Component.literal("‹"), () -> shadowrelease$shift(-1), true));
        shadowrelease$after = addRenderableWidget(new Control(Component.literal("›"), () -> shadowrelease$shift(1), true));
        shadowrelease$before.setTooltip(Tooltip.create(Component.translatable("gui.shadowrelease.system.previous_tabs")));
        shadowrelease$after.setTooltip(Tooltip.create(Component.translatable("gui.shadowrelease.system.next_tabs")));
        shadowrelease$first = 0;
        shadowrelease$placeTabs();
        while (shadowrelease$overflow && !shadowrelease$tabs.get(activeTab).visible && shadowrelease$first < activeTab) {
            shadowrelease$first++;
            shadowrelease$placeTabs();
        }
    }

    @Unique
    private void shadowrelease$placeTabs() {
        Rect nav = shadowrelease$layout.navigation();
        int[] widths = shadowrelease$tabs.stream().mapToInt(button -> font.width(button.getMessage()) + 8).toArray();
        int total = java.util.Arrays.stream(widths).sum();
        shadowrelease$overflow = total > nav.width();
        int arrow = shadowrelease$overflow ? 14 : 0;
        int left = shadowrelease$overflow ? nav.x() + arrow : nav.x() + (nav.width() - total) / 2;
        int right = nav.right() - arrow;
        int start = shadowrelease$overflow ? shadowrelease$first : 0;
        int end = start;
        for (int i = 0; i < widths.length; i++) {
            int size = i == start ? Math.min(widths[i], right - left) : widths[i];
            boolean shown = i == end && size > 0 && left + size <= right;
            shadowrelease$tabs.get(i).place(new Rect(left, nav.y(), shown ? size : 0, nav.height()));
            if (shown) {
                left += size;
                end++;
            }
        }
        shadowrelease$before.place(new Rect(nav.x(), nav.y(), arrow, nav.height()));
        shadowrelease$after.place(new Rect(right, nav.y(), arrow, nav.height()));
        shadowrelease$before.active = start > 0;
        shadowrelease$after.active = end < widths.length;
    }

    @Unique
    private void shadowrelease$switch(int target, boolean focus) {
        if (activeTab != target) {
            activeTab = target;
            rebuildWidgets();
        }
        if (focus) setFocused(shadowrelease$tabs.get(target));
    }

    @Unique
    private void shadowrelease$shift(int step) {
        if (!shadowrelease$overflow || !(step < 0 ? shadowrelease$before.active : shadowrelease$after.active)) return;
        shadowrelease$first += step;
        shadowrelease$placeTabs();
        if (getFocused() instanceof Control control && !control.visible) setFocused(null);
    }

    @Unique
    private void shadowrelease$refreshAccess() {
        var local = minecraft.player;
        boolean isPlayer = SGAttachments.progression(local).isPlayer();
        boolean army = !isPlayer && SGAttachments.shadowArmy(local).size() > 0;
        boolean tree = !isPlayer && HunterTreeTab.shown(local);
        boolean modeChanged = isPlayer != player;
        if (!modeChanged && (isPlayer || tabs.size() == 2 + (army ? 1 : 0) + (tree ? 1 : 0)
            && tabs.stream().anyMatch(HunterTreeTab.class::isInstance) == tree)) return;

        Class<?> current = tabs.get(activeTab).getClass();
        if (modeChanged) {
            tabs = ((SystemMenuAccess)(Object)new SystemMenuScreen()).shadowrelease$tabs();
            player = isPlayer;
        } else {
            var next = new ArrayList<SystemTab>(tabs.subList(0, 2));
            if (tree) next.add(tabs.stream().filter(HunterTreeTab.class::isInstance).findFirst().orElseGet(HunterTreeTab::new));
            if (army) next.add(tabs.stream().filter(ArmyTab.class::isInstance).findFirst().orElseGet(ArmyTab::new));
            tabs = List.copyOf(next);
        }
        activeTab = 0;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).getClass() == current) activeTab = i;
        }
        rebuildWidgets();
    }

    @Inject(method = "renderBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", shift = At.Shift.AFTER),
        cancellable = true)
    private void shadowrelease$frame(GuiGraphics graphics, int mx, int my, float tick, CallbackInfo ci) {
        ci.cancel();
        if (minecraft == null || minecraft.player == null || minecraft.level == null) return;
        shadowrelease$refreshAccess();
        MenuSkin.frame(graphics, shadowrelease$layout, font, tabs.get(activeTab).title());
        if (shadowrelease$earlyTab(tabs.get(activeTab))) {
            Rect body = shadowrelease$layout.body();
            tabs.get(activeTab).render(graphics, body.x(), body.y(), body.width(), body.height(), mx, my, MenuSkin.LIGHT, 1);
        }
        Rect footer = shadowrelease$layout.footer();
        int[] link = shadowrelease$inventoryBounds();
        boolean inventory = player && SGAttachments.progression(minecraft.player).isAwakened();
        if (inventory) {
            String label = MenuSkin.fit(font, inventoryLabel().getString(), link[2]);
            int tint = new Rect(link[0], link[1] - 1, link[2], 10).contains(mx, my) ? MenuSkin.LIGHT : MenuSkin.MUTED;
            graphics.drawString(font, label, link[0], link[1], tint, false);
        }
        if (!shadowrelease$status()) {
            int count = SGAttachments.shadowArmy(minecraft.player).size();
            int leftRoom = inventory ? link[0] - footer.x() - 6 : footer.width();
            if (player || count > 0) {
                Component army = Component.translatable("system.monarchslegacy.menu.army", count);
                String label = MenuSkin.fit(font, army.getString(), leftRoom / 2);
                graphics.drawString(font, label, footer.x(), footer.y() + 3, MenuSkin.MUTED, false);
            }
            if (player) {
                Component gold = Component.translatable("system.monarchslegacy.menu.gold",
                    GoldText.number(GoldService.purse(minecraft.player).gold()));
                String label = MenuSkin.fit(font, gold.getString(), leftRoom / 2 - 2);
                graphics.drawString(font, label, footer.x() + leftRoom / 2, footer.y() + 3, MenuSkin.MUTED, false);
            }
        }
    }

    @Unique
    private int[] shadowrelease$inventoryBounds() {
        Rect footer = shadowrelease$layout.footer();
        int len = Math.min(shadowrelease$status() ? footer.width() : footer.width() / 2,
            font.width(inventoryLabel()));
        return new int[] {footer.right() - len, footer.y() + 3, len};
    }

    @Inject(method = "inventoryLink", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$inventory(CallbackInfoReturnable<int[]> cir) {
        cir.setReturnValue(shadowrelease$inventoryBounds());
    }

    @Inject(method = "tabAt", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$oldTabs(double x, double y, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(-1);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$navClick(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (!shadowrelease$layout.navigation().contains(x, y)) return;
        if (button == 0) {
            for (int i = 0; i < shadowrelease$tabs.size(); i++) {
                Control control = shadowrelease$tabs.get(i);
                if (control.isMouseOver(x, y)) {
                    shadowrelease$switch(i, false);
                    cir.setReturnValue(true);
                    return;
                }
            }
            if (shadowrelease$before.isMouseOver(x, y)) shadowrelease$shift(-1);
            if (shadowrelease$after.isMouseOver(x, y)) shadowrelease$shift(1);
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$wheel(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (shadowrelease$layout.navigation().contains(x, y)) {
            shadowrelease$shift(dy > 0 || dy == 0 && dx < 0 ? -1 : 1);
            cir.setReturnValue(true);
        } else if (!shadowrelease$layout.body().contains(x, y)) {
            cir.setReturnValue(false);
        } else if (tabs.get(activeTab) instanceof TabInput input) {
            cir.setReturnValue(input.scrollAt(x, y, dy));
        }
    }

    @Unique
    private static boolean shadowrelease$earlyTab(SystemTab tab) {
        return tab instanceof StatusTab || tab instanceof TabInput input && input.beforeWidgets();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (shadowrelease$layout != null && tabs.get(activeTab) instanceof TabInput input) {
            if (key == GLFW.GLFW_KEY_ESCAPE && input.dismiss(getFocused())) {
                setFocused(null);
                return true;
            }
            if (input.keyAt(key, getFocused())) return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/SystemTab;render(Lnet/minecraft/client/gui/GuiGraphics;IIIIIIID)V"))
    private void shadowrelease$renderTab(SystemTab tab, GuiGraphics graphics, int x, int y, int w, int h,
                                         int mx, int my, int accent, double openness) {
        if (!shadowrelease$earlyTab(tab)) tab.render(graphics, x, y, w, h, mx, my, accent, openness);
    }

    @Redirect(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/SystemTab;mouseClicked(DDIIIII)Z"))
    private boolean shadowrelease$contentClick(SystemTab tab, double mx, double my, int button, int x, int y, int w, int h) {
        return shadowrelease$layout.body().contains(mx, my) && tab.mouseClicked(mx, my, button, x, y, w, h);
    }

    @Inject(method = "accent", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$accent(CallbackInfoReturnable<Integer> cir) { cir.setReturnValue(MenuSkin.LIGHT); }

    @Inject(method = "openness", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$showImmediately(CallbackInfoReturnable<Double> cir) { cir.setReturnValue(1.0); }
}
