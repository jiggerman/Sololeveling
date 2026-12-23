package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.HunterTreeTab;
import java.util.ArrayList;
import java.util.List;
import local.shadowrelease.client.systemui.MenuSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = HunterTreeTab.class, remap = false)
public abstract class HunterTreeLayoutMixin {
    @Unique private int shadowrelease$detailRoom;

    @Unique
    private static int shadowrelease$treeWidth(int full) {
        return full < 490 ? full : full - Math.clamp(full / 4, 140, 190);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int shadowrelease$treeRender(int full) {
        int tree = shadowrelease$treeWidth(full);
        shadowrelease$detailRoom = full - tree;
        return tree;
    }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int shadowrelease$treeClick(int full) { return shadowrelease$treeWidth(full); }

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"))
    private void shadowrelease$nodeDetail(GuiGraphics g, Font font, List<FormattedCharSequence> text, int mx, int my,
                                          GuiGraphics original, int x, int y, int width, int height,
                                          int mouseX, int mouseY, int accent, double openness) {
        if (shadowrelease$detailRoom == 0 || text.size() * 11 > height - 12) {
            g.renderTooltip(font, text, mx, my);
            return;
        }
        int room = shadowrelease$detailRoom - 18;
        List<String> visible = new ArrayList<>();
        for (var line : text) {
            StringBuilder plain = new StringBuilder();
            line.accept((index, style, point) -> { plain.appendCodePoint(point); return true; });
            for (var part : font.split(net.minecraft.network.chat.Component.literal(plain.toString()), room)) {
                StringBuilder wrapped = new StringBuilder();
                part.accept((index, style, point) -> { wrapped.appendCodePoint(point); return true; });
                visible.add(wrapped.toString());
            }
        }
        if (visible.size() * 11 > height - 12) {
            g.renderTooltip(font, text, mx, my);
            return;
        }
        int textX = x + width + 10;
        g.fill(textX - 5, y, textX - 4, y + height, MenuSkin.LINE);
        for (int i = 0; i < visible.size(); i++) {
            g.drawString(font, visible.get(i), textX, y + 5 + i * 11, i == 0 ? MenuSkin.LIGHT : MenuSkin.TEXT, false);
        }
    }
}
