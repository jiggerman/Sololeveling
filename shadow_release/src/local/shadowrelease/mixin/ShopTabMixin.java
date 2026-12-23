package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ShopTab;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.client.ui.SystemButton;
import com.monarchslegacy.client.ui.SystemTextField;
import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.shop.GoldService;
import com.monarchslegacy.core.shop.ShopRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import local.shadowrelease.client.systemui.ScrollRange;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.resources.ResourceLocation;
import com.monarchslegacy.client.ui.GoldText;
import com.monarchslegacy.core.store.Basket;
import local.shadowrelease.client.systemui.MenuSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = ShopTab.class, remap = false)
public abstract class ShopTabMixin implements TabInput {
    @Shadow private int scroll;
    @Shadow private static boolean selling;
    @Shadow private static Boolean pendingSell;
    @Shadow private static int sortMode;
    @Shadow @Final private static String[] SORTS;
    @Shadow @Final private static Basket<ResourceLocation> BUYING;
    @Shadow @Final private static Basket<Basket.Kind> SELLING;
    @Shadow private SystemTextField searchBox;
    @Shadow private SystemButton sortButton;
    @Shadow private static Map<?, int[]> cartButtons(Minecraft client, int x, int w) { throw new AssertionError(); }
    @Shadow private static Basket<?> basket() { throw new AssertionError(); }
    @Shadow private static long basketTotal(Minecraft minecraft) { throw new AssertionError(); }
    @Shadow private static void renderCart(GuiGraphics g, Minecraft client, int x, int y, int w, int mx, int my,
                                            int accent, double openness) { throw new AssertionError(); }
    @Shadow private static boolean clickCart(Minecraft client, double mx, double my, int x, int y, int w) { throw new AssertionError(); }
    @Unique private int shadowrelease$width;
    @Unique private int shadowrelease$savedScroll;
    @Unique private int shadowrelease$lastSort = -1;
    @Unique private Rect shadowrelease$body;
    @Unique private Rect shadowrelease$cartList;
    @Unique private int shadowrelease$cartScroll;
    @Unique private int shadowrelease$cartTotalLines;
    @Unique private int shadowrelease$cartVisible;
    @Unique private boolean shadowrelease$cartSelling;
    @Unique private FocusRegion shadowrelease$cartFocus;
    @Unique private final List<FocusRegion> shadowrelease$cartActions = new ArrayList<>();

    @Inject(method = "init", at = @At("HEAD"))
    private void shadowrelease$shopLayout(int x, int y, int w, int h, java.util.function.Consumer<AbstractWidget> add, CallbackInfo ci) {
        shadowrelease$width = w;
        shadowrelease$body = new Rect(x, y, w, h);
        shadowrelease$savedScroll = scroll;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void shadowrelease$shopRestore(int x, int y, int w, int h, java.util.function.Consumer<AbstractWidget> add, CallbackInfo ci) {
        scroll = shadowrelease$savedScroll;
        shadowrelease$lastSort = -1;
        shadowrelease$cartFocus = new FocusRegion(shadowrelease$shopText("cart_heading"), () -> {});
        shadowrelease$cartFocus.visible = false;
        add.accept(shadowrelease$cartFocus);
        shadowrelease$cartActions.clear();
        for (String key : List.of("pay", "clear", "all")) {
            var control = new FocusRegion(shadowrelease$shopText(key), () -> shadowrelease$cartKey(key));
            control.visible = false;
            shadowrelease$cartActions.add(control);
            add.accept(control);
        }
    }

    @Inject(method = "sortLabel", at = @At("HEAD"), cancellable = true)
    private static void shadowrelease$sortLabel(CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(shadowrelease$shopText("sort", shadowrelease$shopText("sort." + SORTS[sortMode])));
    }

    @Unique private int shadowrelease$searchWidth() {
        return Math.clamp((shadowrelease$width - 145) / 3, 52, 100);
    }

    @ModifyArgs(method = "init", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/ui/SystemTextField;<init>(Lnet/minecraft/client/gui/Font;IIIILnet/minecraft/network/chat/Component;)V"))
    private void shadowrelease$searchBounds(Args args) { args.set(3, shadowrelease$searchWidth()); }

    @ModifyArgs(method = "init", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/ui/SystemButton$Builder;bounds(IIII)Lcom/monarchslegacy/client/ui/SystemButton$Builder;"))
    private void shadowrelease$sortBounds(Args args) {
        int start = 102 + shadowrelease$searchWidth();
        args.set(0, shadowrelease$body.x() + start);
        args.set(2, Math.clamp(shadowrelease$width - start - 66, 58, 160));
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void shadowrelease$beforeShop(GuiGraphics g, int x, int y, int w, int h, int mx, int my,
                                          int accent, double fade, CallbackInfo ci) {
        shadowrelease$cartList = null;
        if (shadowrelease$cartFocus != null) shadowrelease$cartFocus.visible = false;
        for (var control : shadowrelease$cartActions) control.visible = false;
        if (sortButton != null && shadowrelease$lastSort != sortMode) {
            shadowrelease$lastSort = sortMode;
            sortButton.setTooltip(Tooltip.create(shadowrelease$shopText("sort", shadowrelease$shopText("sort." + SORTS[sortMode]))));
        }
    }

    @Unique
    private int shadowrelease$stockWidth(int width) {
        return shadowrelease$width >= 430 ? width - 193 : width;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int shadowrelease$stockRender(int width) { return shadowrelease$stockWidth(width); }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int shadowrelease$stockClick(int width) { return shadowrelease$stockWidth(width); }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I",
        ordinal = 0))
    private int shadowrelease$gold(GuiGraphics g, Font font, String text, int x, int y, int tint) {
        return g.drawString(font, text, x + (shadowrelease$width >= 430 ? 193 : 0), y, tint);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/ShopTab;renderCart(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/Minecraft;IIIIIID)V"))
    private void shadowrelease$cart(GuiGraphics g, Minecraft client, int x, int y, int w, int mx, int my, int color, double opacity,
                                    GuiGraphics original, int sx, int sy, int stock, int height, int ox, int oy, int accent, double openness) {
        int cartX = w == shadowrelease$width ? x : x + w + 9;
        int cartWidth = shadowrelease$body.right() - cartX;
        if (cartX != x) shadowrelease$cartSummary(g, client, cartX, sy + 16, cartWidth, y, mx, my);
        shadowrelease$placeCartKeys(client, cartX, y, cartWidth);
        renderCart(g, client, cartX, y, cartWidth, mx, my, color, opacity);
    }

    @Unique
    private void shadowrelease$cartSummary(GuiGraphics g, Minecraft client, int x, int y, int width,
                                           int bottom, int mx, int my) {
        int step = client.font.lineHeight + 2;
        int lineY = y + 3;
        g.fill(x - 5, y, x - 4, bottom + 12, MenuSkin.LINE);
        long total = basketTotal(client);
        long purse = GoldService.purse(client.player).gold();
        var summary = new ArrayList<Component>();
        summary.add(shadowrelease$shopText(selling ? "selling" : "buying").withColor(MenuSkin.LIGHT & 0xffffff));
        if (basket().isEmpty()) {
            summary.add(Component.translatable(selling ? "screen.monarchslegacy.store.cart.empty_sell" : "screen.monarchslegacy.store.cart.empty"));
        } else {
            summary.add(shadowrelease$shopText("quantity", basket().total()));
            summary.add(shadowrelease$shopText("total", GoldText.amount(total)));
            long shortage = shadowrelease$shortage(total, purse);
            if (shortage > 0) summary.add(shadowrelease$shopText("shortage", GoldText.amount(shortage)).withColor(MenuSkin.WARNING & 0xffffff));
        }
        if (pendingSell != null) summary.add(shadowrelease$shopText("pending"));
        for (var text : summary) {
            for (var line : client.font.split(text, width - 8)) {
                if (lineY + step > bottom - 3) break;
                g.drawString(client.font, line, x + 3, lineY, MenuSkin.TEXT, false);
                lineY += step;
            }
        }
        if (shadowrelease$cartSelling != selling) {
            shadowrelease$cartSelling = selling;
            shadowrelease$cartScroll = 0;
        }
        var cart = shadowrelease$cartRows(client);
        shadowrelease$cartList = new Rect(x, lineY + 4, width, Math.max(0, bottom - lineY - 5));
        shadowrelease$cartFocus.place(shadowrelease$cartList);
        step = (client.font.lineHeight + 1) * 2 + 4;
        shadowrelease$cartVisible = shadowrelease$cartList.height() / step;
        shadowrelease$cartTotalLines = cart.size();
        shadowrelease$cartScroll = ScrollRange.clamp(shadowrelease$cartScroll, cart.size(), shadowrelease$cartVisible);
        for (int i = 0; i < shadowrelease$cartVisible && i + shadowrelease$cartScroll < cart.size(); i++) {
            var item = cart.get(i + shadowrelease$cartScroll);
            int top = shadowrelease$cartList.y() + i * step;
            String title = MenuSkin.fit(client.font, item.get(0).getString(), width - 9);
            String numbers = MenuSkin.fit(client.font, item.get(1).getString(), width - 9);
            g.drawString(client.font, title, x + 3, top, MenuSkin.TEXT, false);
            g.drawString(client.font, numbers, x + 3, top + client.font.lineHeight + 1, MenuSkin.MUTED, false);
            g.fill(x + 3, top + step - 2, x + width - 5, top + step - 1, MenuSkin.LINE);
            if (new Rect(x, top, width - 3, step).contains(mx, my)) g.renderComponentTooltip(client.font, item, mx, my);
        }
        MenuSkin.scrollbar(g, shadowrelease$cartList, shadowrelease$cartScroll, shadowrelease$cartVisible, cart.size());
    }

    @Unique
    private static List<List<Component>> shadowrelease$cartRows(Minecraft client) {
        var registry = client.level.registryAccess().registryOrThrow(SGRegistries.SHOP_ITEM);
        List<List<Component>> rows = new ArrayList<>();
        if (selling) {
            var listings = ShopRules.listings(registry);
            SELLING.lines().forEach((kind, quantity) -> rows.add(shadowrelease$cartRow(kind.stack().getHoverName(), quantity,
                ShopRules.sellValue(kind.stack(), listings))));
        } else {
            BUYING.lines().forEach((id, quantity) -> {
                var item = registry.get(id);
                if (item != null) item.buy().ifPresent(price ->
                    rows.add(shadowrelease$cartRow(item.item().getHoverName(), quantity, price)));
            });
        }
        return rows;
    }

    @Unique private static List<Component> shadowrelease$cartRow(Component name, int quantity, long unit) {
        return List.of(name, shadowrelease$shopText("item_total", quantity, GoldText.number(unit),
            GoldText.number(ShopRules.total(unit, quantity))));
    }

    @Unique private static net.minecraft.network.chat.MutableComponent shadowrelease$shopText(String key, Object... args) {
        return Component.translatable("gui.shadowrelease.system.shop." + key, args);
    }

    @Unique private static long shadowrelease$shortage(long total, long purse) {
        return selling || total <= purse ? 0 : total - purse;
    }

    @Unique
    private void shadowrelease$placeCartKeys(Minecraft client, int x, int y, int width) {
        for (var entry : cartButtons(client, x, width).entrySet()) {
            String key = ((Enum<?>)entry.getKey()).name();
            int index = switch (key) {
                case "PAY" -> 0;
                case "CLEAR" -> 1;
                default -> 2;
            };
            var control = shadowrelease$cartActions.get(index);
            int[] pos = entry.getValue();
            control.place(new Rect(pos[0], y, pos[1], 12));
            control.active = index == 2 || !basket().isEmpty() && (index != 0 || pendingSell == null);
            control.setMessage(shadowrelease$shopText(index == 0 ? (selling ? "sell_cart" : "pay") : index == 1 ? "clear" : "all"));
        }
    }

    @Unique
    private void shadowrelease$cartKey(String key) {
        int index = key.equals("pay") ? 0 : key.equals("clear") ? 1 : 2;
        var button = shadowrelease$cartActions.get(index);
        if (!button.active || !button.visible) return;
        Rect body = shadowrelease$body;
        ((SystemTab)(Object)this).mouseClicked(button.getX() + 1, button.getY() + 1, 0,
            body.x(), body.y(), body.width(), body.height());
    }

    @Override public boolean beforeWidgets() { return true; }

    @Override public boolean dismiss(GuiEventListener focused) { return focused == searchBox && focused != null; }

    @Override public boolean scrollAt(double x, double y, double delta) {
        int step = -(int)Math.signum(delta);
        if (shadowrelease$cartList != null && shadowrelease$cartList.contains(x, y)) {
            shadowrelease$cartScroll = ScrollRange.clamp(shadowrelease$cartScroll + step, shadowrelease$cartTotalLines, shadowrelease$cartVisible);
            return true;
        }
        var body = shadowrelease$body;
        if (body == null || !new Rect(body.x(), body.y() + 14, shadowrelease$stockWidth(body.width()),
                Math.max(0, body.height() - 39)).contains(x, y)) return false;
        scroll = Math.max(0, scroll + step);
        return true;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (focused != shadowrelease$cartFocus || focused == null) return false;
        int delta = ScrollRange.keyDelta(key, shadowrelease$cartVisible);
        if (delta == 0) return false;
        shadowrelease$cartScroll = ScrollRange.clamp(shadowrelease$cartScroll + delta, shadowrelease$cartTotalLines, shadowrelease$cartVisible);
        return true;
    }

    @Redirect(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/ShopTab;clickCart(Lnet/minecraft/client/Minecraft;DDIII)Z"))
    private boolean shadowrelease$cartClick(Minecraft client, double mx, double my, int x, int y, int stock) {
        if (stock == shadowrelease$width) return clickCart(client, mx, my, x, y, stock);
        return clickCart(client, mx, my, x + stock + 9, y, shadowrelease$width - stock - 9);
    }

    @Redirect(method = "renderCart", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/Font;plainSubstrByWidth(Ljava/lang/String;I)Ljava/lang/String;"))
    private static String shadowrelease$fitSummary(Font font, String text, int room,
                                                        GuiGraphics g, Minecraft client, int x, int y, int width) {
        if (width == 184) return "";
        long shortage = shadowrelease$shortage(basketTotal(client), GoldService.purse(client.player).gold());
        if (shortage > 0) text = shadowrelease$shopText("shortage", GoldText.amount(shortage)).getString() + " · " + text;
        return MenuSkin.fit(font, text, Math.max(0, room));
    }
}
