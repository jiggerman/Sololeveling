package local.shadowrelease.mixin;

import com.monarchslegacy.client.hud.SystemNotificationManager;
import com.monarchslegacy.client.screen.JournalTab;
import java.util.ArrayList;
import java.util.List;
import local.shadowrelease.client.systemui.MenuSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = JournalTab.class, remap = false)
public abstract class JournalTabMixin {
    @Shadow private int scroll;
    @Shadow private static Component arc(Minecraft client) { throw new AssertionError(); }
    @Shadow private static Component ago(long millis) { throw new AssertionError(); }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$journal(GuiGraphics g, int x, int y, int width, int height, int mx, int my,
                                       int accent, double openness, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        var font = client.font;
        int measure = Math.min(width - 12, 536);
        int left = x + (width - measure) / 2;
        int top = y;
        var chapter = arc(client);
        if (chapter != null) {
            var title = font.split(chapter, measure);
            for (var line : title) {
                g.drawString(font, line, left, top, MenuSkin.LIGHT, false);
                top += 11;
            }
            top += 5;
        }
        int viewport = Math.max(0, y + height - top);
        List<FormattedCharSequence> lines = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (var entry : SystemNotificationManager.history()) {
            var label = Component.literal(entry.title()).withColor(MenuSkin.LIGHT).append(
                Component.literal("  ·  ").append(ago(now - entry.receivedAtMillis())).withColor(MenuSkin.MUTED));
            lines.addAll(font.split(label, measure));
            for (var line : entry.lines()) {
                if (!line.isBlank()) lines.addAll(font.split(FormattedText.of(line), measure));
            }
            lines.add(FormattedCharSequence.EMPTY);
        }
        if (lines.isEmpty()) {
            g.drawString(font, Component.translatable("screen.monarchslegacy.journal.none"), left, top + 3, MenuSkin.MUTED, false);
            return;
        }
        int total = lines.size() * 11;
        int max = Math.max(0, total - viewport);
        scroll = Math.clamp(scroll, 0, max);
        g.enableScissor(left, top, left + measure, top + viewport);
        try {
            int yLine = top - scroll % 11;
            for (int i = scroll / 11; i < lines.size() && yLine < top + viewport; i++, yLine += 11) {
                g.drawString(font, lines.get(i), left, yLine, MenuSkin.TEXT, false);
            }
        } finally {
            g.disableScissor();
        }
        if (max > 0) {
            int thumb = Math.max(5, viewport * viewport / total);
            int barY = top + (viewport - thumb) * scroll / max;
            g.fill(left + measure + 2, barY, left + measure + 3, barY + thumb, MenuSkin.LIGHT);
        }
    }
}
