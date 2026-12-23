package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ShopTab;
import com.monarchslegacy.client.ui.GoldText;
import com.monarchslegacy.core.store.Basket;
import local.shadowrelease.client.systemui.MenuSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShopTab.class, remap = false)
public abstract class ShopTabMixin {
    @Shadow private int scroll;
    @Shadow private static boolean selling;
    @Shadow private static Basket<?> basket() { throw new AssertionError(); }
    @Shadow private static long basketTotal(Minecraft minecraft) { throw new AssertionError(); }
    @Shadow private static void renderCart(GuiGraphics g, Minecraft client, int x, int y, int w, int mx, int my,
                                            int accent, double openness) { throw new AssertionError(); }
    @Shadow private static boolean clickCart(Minecraft client, double mx, double my, int x, int y, int w) { throw new AssertionError(); }
    @Unique private int shadowrelease$width;
    @Unique private int shadowrelease$savedScroll;

    @Inject(method = "init", at = @At("HEAD"))
    private void shadowrelease$shopLayout(int x, int y, int w, int h, java.util.function.Consumer<?> add, CallbackInfo ci) {
        shadowrelease$width = w;
        shadowrelease$savedScroll = scroll;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void shadowrelease$shopRestore(int x, int y, int w, int h, java.util.function.Consumer<?> add, CallbackInfo ci) {
        scroll = shadowrelease$savedScroll;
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
        if (w == shadowrelease$width) {
            renderCart(g, client, x, y, w, mx, my, color, opacity);
            return;
        }
        int cartX = x + w + 9;
        int cartWidth = shadowrelease$width - w - 9;
        g.fill(cartX - 5, sy + 16, cartX - 4, sy + height - 12, MenuSkin.LINE);
        Font font = client.font;
        Component contents = basket().isEmpty()
            ? Component.translatable(selling ? "screen.monarchslegacy.store.cart.empty_sell" : "screen.monarchslegacy.store.cart.empty")
            : Component.translatable(selling ? "screen.monarchslegacy.shop.cart.summary_sell" : "screen.monarchslegacy.shop.cart.summary",
                basket().total(), GoldText.number(basketTotal(client)));
        int lineY = sy + 18;
        for (var line : font.split(contents, cartWidth - 8)) {
            g.drawString(font, line, cartX + 4, lineY, MenuSkin.TEXT, false);
            lineY += 11;
        }
        renderCart(g, client, cartX, y, cartWidth, mx, my, color, opacity);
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
        return width == 184 ? "" : MenuSkin.fit(font, text, Math.max(0, room));
    }
}
