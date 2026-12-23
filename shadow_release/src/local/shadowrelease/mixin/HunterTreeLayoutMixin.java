package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.HunterTreeTab;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.hunter.HunterSkillPoints;
import com.monarchslegacy.core.hunter.HunterSkillTree;
import com.monarchslegacy.core.hunter.HunterTreeState;
import com.monarchslegacy.core.skill.SkillDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.ActionSelection;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.client.systemui.MenuSkin.Control;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import local.shadowrelease.client.systemui.ScrollRange;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HunterTreeTab.class, remap = false)
public abstract class HunterTreeLayoutMixin implements TabInput {
    @Shadow private long confirmUntil;
    @Shadow private static Optional<String> treeClass(LocalPlayer player) { throw new AssertionError(); }
    @Shadow private static List<?> layout(String type, int x, int y, int w, int h) { throw new AssertionError(); }
    @Shadow private static List<Component> tooltip(HunterSkillTree.Node node, HunterTreeState state, String type, int available,
                                                    Registry<SkillDefinition> registry) { throw new AssertionError(); }

    @Unique private final ActionSelection<String> shadowrelease$node = new ActionSelection<>();
    @Unique private Rect shadowrelease$body;
    @Unique private Rect shadowrelease$tree;
    @Unique private Rect shadowrelease$reading;
    @Unique private FocusRegion shadowrelease$treeFocus;
    @Unique private FocusRegion shadowrelease$detailFocus;
    @Unique private FocusRegion shadowrelease$reset;
    @Unique private Control shadowrelease$purchase;
    @Unique private List<HunterSpotAccess> shadowrelease$spots = List.of();
    @Unique private int shadowrelease$detailScroll;
    @Unique private int shadowrelease$detailTotal;
    @Unique private int shadowrelease$detailVisible;
    @Unique private boolean shadowrelease$confirmed;

    // HunterTreeTab inherits the default no-op init from SystemTab.
    public void init(int x, int y, int w, int h, Consumer<AbstractWidget> add) {
        shadowrelease$body = new Rect(x, y, w, h);
        boolean side = w >= 490;
        int treeWidth = side ? w - Math.clamp(w / 3, 160, 222) : w;
        int treeHeight = side ? h : h - Math.clamp(h / 3, 48, 84);
        shadowrelease$tree = new Rect(x, y, treeWidth, treeHeight);
        Rect details = side ? new Rect(x + treeWidth + 8, y, w - treeWidth - 8, h) :
            new Rect(x, y + treeHeight + 4, w, Math.max(0, h - treeHeight - 4));
        int actionHeight = Minecraft.getInstance().font.lineHeight + 6;
        shadowrelease$reading = new Rect(details.x(), details.y(), details.width(), Math.max(0, details.height() - actionHeight - 3));
        shadowrelease$treeFocus = new FocusRegion(shadowrelease$treeText("nodes"), () -> {});
        shadowrelease$treeFocus.place(new Rect(x, y + 14, treeWidth, Math.max(0, treeHeight - 14)));
        add.accept(shadowrelease$treeFocus);
        shadowrelease$detailFocus = new FocusRegion(shadowrelease$treeText("details"), () -> {});
        shadowrelease$detailFocus.place(shadowrelease$reading);
        add.accept(shadowrelease$detailFocus);
        shadowrelease$purchase = new Control(shadowrelease$treeText("purchase"), this::shadowrelease$take, false);
        shadowrelease$purchase.place(new Rect(details.x(), details.bottom() - actionHeight, Math.min(details.width(), 142), actionHeight));
        shadowrelease$purchase.active = false;
        add.accept(shadowrelease$purchase);
        shadowrelease$reset = new FocusRegion(Component.translatable("screen.monarchslegacy.hunter_tree.reset"),
            () -> shadowrelease$treeClick(shadowrelease$tree.right() - 80, shadowrelease$tree.y() + 4));
        shadowrelease$reset.place(new Rect(shadowrelease$tree.right() - 94, y, 92, 12));
        shadowrelease$reset.active = false;
        add.accept(shadowrelease$reset);
        shadowrelease$spots = List.of();
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int shadowrelease$treeRender(int full) { return shadowrelease$tree.width(); }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int shadowrelease$treeRenderHeight(int full) { return shadowrelease$tree.height(); }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int shadowrelease$nodeClickWidth(int full) { return shadowrelease$tree.width(); }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int shadowrelease$nodeClickHeight(int full) { return shadowrelease$tree.height(); }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/ui/SkillIcons;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceKey;Lcom/monarchslegacy/core/skill/SkillDefinition;IIIFF)V"),
        index = 6)
    private float shadowrelease$nodeBrightness(float nativeValue) { return Math.max(.62f, nativeValue); }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/HunterTreeTab;passive(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Lcom/monarchslegacy/core/hunter/HunterSkillTree$Passive;IIID)V"),
        index = 5)
    private int shadowrelease$passiveText(int color) { return color == -11905950 ? MenuSkin.MUTED : color; }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"))
    private void shadowrelease$nodeDetail(GuiGraphics g, Font font, List<FormattedCharSequence> text, int mx, int my) {
        // The selected node has a dedicated area below or beside the native tree.
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void shadowrelease$chosenNode(GuiGraphics g, int x, int y, int w, int h, int mx, int my,
                                         int color, double fade, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        var type = player == null ? Optional.<String>empty() : treeClass(player);
        shadowrelease$purchase.visible = type.isPresent();
        shadowrelease$reset.active = false;
        if (type.isEmpty()) {
            shadowrelease$spots = List.of();
            shadowrelease$purchase.active = false;
            return;
        }
        var state = HunterSkillPoints.state(player);
        shadowrelease$reset.active = !state.taken().isEmpty();
        shadowrelease$reset.setMessage(Component.translatable(System.currentTimeMillis() < confirmUntil
            ? "gui.shadowrelease.system.hunter.confirm_reset" : "screen.monarchslegacy.hunter_tree.reset"));
        Rect tree = shadowrelease$tree;
        Rect reading = shadowrelease$reading;
        shadowrelease$spots = layout(type.get(), tree.x(), tree.y(), tree.width(), tree.height()).stream()
            .map(HunterSpotAccess.class::cast).toList();
        var chosen = shadowrelease$spots.stream().filter(spot -> spot.shadowrelease$node().id().equals(shadowrelease$node.get()))
            .findFirst().orElse(null);
        if (reading.x() > tree.x()) g.fill(reading.x() - 4, reading.y(), reading.x() - 3, shadowrelease$body.bottom(), MenuSkin.LINE);
        else g.fill(reading.x(), reading.y() - 2, reading.right(), reading.y() - 1, MenuSkin.LINE);

        List<Component> details = new ArrayList<>();
        if (chosen == null) {
            shadowrelease$purchase.active = false;
            shadowrelease$purchase.setTooltip(null);
            details.add(shadowrelease$treeText("choose"));
        } else {
            var node = chosen.shadowrelease$node();
            MenuSkin.outline(g, shadowrelease$nodeRect(chosen), MenuSkin.LIGHT);
            var check = HunterSkillTree.check(node.id(), type.get(), state.taken(), state.available());
            shadowrelease$purchase.active = check == HunterSkillTree.Check.OK;
            var registry = player.registryAccess().registry(SGRegistries.SKILL).orElse(null);
            var nativeLines = tooltip(node, state, type.get(), state.available(), registry);
            details.add(nativeLines.getFirst());
            details.addAll(nativeLines.subList(nativeLines.size() - 2, nativeLines.size()));
            if (check == HunterSkillTree.Check.LOCKED) {
                var branch = Component.translatable("screen.monarchslegacy.hunter_tree.branch." + type.get() + "." + node.branch());
                details.add(Component.translatable("gui.shadowrelease.system.hunter.prerequisite", branch, node.tier() - 1));
            } else if (check == HunterSkillTree.Check.NO_POINTS) {
                details.add(Component.translatable("gui.shadowrelease.system.hunter.shortage", node.cost() - state.available()));
            }
            details.addAll(nativeLines.subList(1, nativeLines.size() - 2));
            shadowrelease$purchase.setTooltip(shadowrelease$purchase.active ? null : Tooltip.create(nativeLines.getLast()));
        }
        Font font = client.font;
        int step = font.lineHeight + 2;
        var lines = details.stream().flatMap(line -> font.split(line, Math.max(1, reading.width() - 7)).stream()).toList();
        shadowrelease$detailVisible = Math.max(0, reading.height() / step);
        shadowrelease$detailTotal = lines.size();
        shadowrelease$detailScroll = ScrollRange.clamp(shadowrelease$detailScroll, lines.size(), shadowrelease$detailVisible);
        for (int i = 0; i < shadowrelease$detailVisible && i + shadowrelease$detailScroll < lines.size(); i++) {
            g.drawString(font, lines.get(i + shadowrelease$detailScroll), reading.x() + 2, reading.y() + i * step, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(g, reading, shadowrelease$detailScroll, shadowrelease$detailVisible, lines.size());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$previewNode(double mx, double my, int button, int x, int y, int w, int h,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 || shadowrelease$confirmed) return;
        for (var spot : shadowrelease$spots) {
            if (!shadowrelease$nodeRect(spot).contains(mx, my)) continue;
            shadowrelease$selectNode(spot);
            cir.setReturnValue(false);
            return;
        }
    }

    @Unique private void shadowrelease$selectNode(HunterSpotAccess spot) {
        if (shadowrelease$node.select(spot.shadowrelease$node().id())) shadowrelease$detailScroll = 0;
    }

    @Unique private static Rect shadowrelease$nodeRect(HunterSpotAccess spot) {
        return new Rect(spot.shadowrelease$x(), spot.shadowrelease$y(), 20, 20);
    }

    @Unique private void shadowrelease$take() {
        if (!shadowrelease$purchase.active) return;
        shadowrelease$node.activate(id -> true, id -> shadowrelease$spots.stream()
            .filter(spot -> spot.shadowrelease$node().id().equals(id)).findFirst()
            .ifPresent(spot -> shadowrelease$treeClick(spot.shadowrelease$x() + 1, spot.shadowrelease$y() + 1)));
    }

    @Unique private void shadowrelease$treeClick(double mx, double my) {
        Rect body = shadowrelease$body;
        shadowrelease$confirmed = true;
        try {
            ((SystemTab)(Object)this).mouseClicked(mx, my, 0, body.x(), body.y(), body.width(), body.height());
        } finally {
            shadowrelease$confirmed = false;
        }
    }

    @Override public boolean beforeWidgets() { return true; }

    @Override public boolean dismiss(GuiEventListener focused) {
        if (confirmUntil > System.currentTimeMillis()) {
            confirmUntil = 0;
            return true;
        }
        if (shadowrelease$node.select(null)) {
            shadowrelease$detailScroll = 0;
            return true;
        }
        return false;
    }

    @Override public boolean scrollAt(double x, double y, double delta) {
        if (shadowrelease$reading == null || !shadowrelease$reading.contains(x, y)) return false;
        shadowrelease$detailScroll = ScrollRange.clamp(shadowrelease$detailScroll - (int)Math.signum(delta),
            shadowrelease$detailTotal, shadowrelease$detailVisible);
        return true;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (focused == shadowrelease$detailFocus) {
            int delta = ScrollRange.keyDelta(key, shadowrelease$detailVisible);
            if (delta == 0) return false;
            shadowrelease$detailScroll = ScrollRange.clamp(shadowrelease$detailScroll + delta, shadowrelease$detailTotal, shadowrelease$detailVisible);
            return true;
        }
        if (focused != shadowrelease$treeFocus || shadowrelease$spots.isEmpty()) return false;
        int delta = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : ScrollRange.keyDelta(key, 5);
        if (delta == 0) return false;
        int index = -1;
        for (int i = 0; i < shadowrelease$spots.size(); i++) {
            if (shadowrelease$spots.get(i).shadowrelease$node().id().equals(shadowrelease$node.get())) index = i;
        }
        shadowrelease$selectNode(shadowrelease$spots.get(Math.clamp(index < 0 ? 0 : index + delta, 0, shadowrelease$spots.size() - 1)));
        return true;
    }

    @Unique private static Component shadowrelease$treeText(String key) {
        return Component.translatable("gui.shadowrelease.system.hunter." + key);
    }
}
