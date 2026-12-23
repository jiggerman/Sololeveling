package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ArmyTab;
import com.monarchslegacy.client.screen.ArmyView;
import com.monarchslegacy.client.ui.SystemTextField;
import com.monarchslegacy.core.shadow.ShadowArmy;
import com.monarchslegacy.core.shadow.ShadowProgression;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import local.shadowrelease.client.systemui.ScrollRange;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = ArmyTab.class, remap = false)
public abstract class ArmyLayoutMixin implements TabInput {
    @Shadow private int width;
    @Shadow private int height;
    @Shadow private SystemTextField search;
    @Shadow private SystemTextField rename;
    @Shadow private static int scroll;
    @Shadow private static UUID selected;
    @Shadow private void cancelRename() { throw new AssertionError(); }
    @Shadow private void sync() { throw new AssertionError(); }
    @Shadow private void revealSelected() { throw new AssertionError(); }
    @Shadow private int visibleRows(int height) { throw new AssertionError(); }
    @Shadow private static ArmyView.Filter filter() { throw new AssertionError(); }
    @Shadow private static ShadowArmy army() { throw new AssertionError(); }
    @Shadow private static ShadowProgression progression() { throw new AssertionError(); }
    @Shadow private static List<ArmyView.Line> lines(ShadowArmy army, ShadowProgression progression) { throw new AssertionError(); }
    @Unique private Rect shadowrelease$list;
    @Unique private FocusRegion shadowrelease$listFocus;

    @Inject(method = "init", at = @At("RETURN"))
    private void shadowrelease$armyListFocus(int x, int y, int width, int h, Consumer<AbstractWidget> add, CallbackInfo ci) {
        shadowrelease$list = new Rect(x, y + 32, MenuLayout.armyListWidth(width), Math.max(0, h - 32));
        shadowrelease$listFocus = new FocusRegion(Component.translatable("gui.shadowrelease.system.army.list"), () -> {});
        shadowrelease$listFocus.place(shadowrelease$list);
        add.accept(shadowrelease$listFocus);
    }

    @Redirect(method = "init", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/ui/SystemTextField;setResponder(Ljava/util/function/Consumer;)V", ordinal = 0))
    private void shadowrelease$armySearch(SystemTextField search, Consumer<String> responder) {
        search.setResponder(value -> {
            responder.accept(value);
            revealSelected();
        });
    }

    @Redirect(method = "renderCard", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/ArmyTab;line(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIID)V",
        ordinal = 4))
    private void shadowrelease$wrapSpecial(GuiGraphics g, Font font, String text, int x, int y, int width, int color,
                                           double fade, GuiGraphics original, Font f, ShadowArmy army,
                                           ShadowProgression progress, ShadowSoldier soldier, int top, int height) {
        int step = font.lineHeight + 1;
        int bottom = top + height - 15;
        var lines = font.split(Component.literal(text), Math.max(1, width));
        for (var line : lines) {
            if (y + font.lineHeight > bottom) break;
            g.drawString(font, line, x, y, MenuSkin.MUTED, false);
            y += step;
        }
    }

    @Redirect(method = "renderCard", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/ArmyTab;line(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIID)V",
        ordinal = 0))
    private void shadowrelease$showRole(GuiGraphics g, Font font, String role, int x, int y, int width, int color, double fade) {
        String label = Component.translatable("gui.shadowrelease.system.army.role", role).getString();
        g.drawString(font, MenuSkin.fit(font, label, width), x, y, MenuSkin.TEXT, false);
    }

    @Override public boolean dismiss(GuiEventListener focused) {
        if (focused == rename && focused != null) {
            cancelRename();
            return true;
        }
        return focused == search && focused != null;
    }

    @Override public boolean scrollAt(double x, double y, double delta) {
        if (shadowrelease$list == null || !shadowrelease$list.contains(x, y)) return false;
        var army = army();
        if (army == null || army.isEmpty()) return false;
        int size = ArmyView.apply(lines(army, progression()), filter()).size();
        scroll = ScrollRange.clamp(scroll - (int)Math.signum(delta), size, visibleRows(height));
        return true;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (focused != shadowrelease$listFocus || focused == null) return false;
        int visible = visibleRows(height);
        int delta = ScrollRange.keyDelta(key, visible);
        var army = army();
        if (delta == 0 || army == null || army.isEmpty()) return false;
        var shown = ArmyView.apply(lines(army, progression()), filter());
        if (shown.isEmpty()) return true;
        int current = ArmyView.indexOf(shown, selected);
        selected = shown.get(Math.clamp(current < 0 ? scroll : current + delta, 0, shown.size() - 1)).id();
        revealSelected();
        sync();
        return true;
    }

    @ModifyConstant(method = {"renderList", "rowAt"}, constant = @Constant(intValue = 196), require = 3)
    private int shadowrelease$listWidth(int original) {
        return MenuLayout.armyListWidth(width);
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 98))
    private int shadowrelease$listCenter(int original) {
        return MenuLayout.armyListWidth(width) / 2;
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 90), require = 2)
    private int shadowrelease$levelColumn(int original) {
        return MenuLayout.armyLevelX(width);
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 69))
    private int shadowrelease$nameColumn(int original) {
        return MenuLayout.armyLevelX(width) - 21;
    }

}
