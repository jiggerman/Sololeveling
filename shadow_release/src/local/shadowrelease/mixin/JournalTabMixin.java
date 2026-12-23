package local.shadowrelease.mixin;

import com.monarchslegacy.client.hud.SystemNotificationManager;
import com.monarchslegacy.client.hud.SystemNotificationManager.Entry;
import com.monarchslegacy.client.screen.JournalTab;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import local.shadowrelease.client.systemui.ReadingPosition;
import local.shadowrelease.client.systemui.ScrollRange;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = JournalTab.class, remap = false)
public abstract class JournalTabMixin implements TabInput {
    @Shadow private static Component arc(Minecraft client) { throw new AssertionError(); }
    @Shadow private static Component ago(long millis) { throw new AssertionError(); }
    @Unique private List<ReadingPosition<Entry>> shadowrelease$positions = List.of();
    @Unique private ReadingPosition<Entry> shadowrelease$anchor;
    @Unique private int shadowrelease$offset;
    @Unique private int shadowrelease$visible;
    @Unique private Rect shadowrelease$viewport;
    @Unique private FocusRegion shadowrelease$reading;

    // JournalTab inherits the default no-op init from SystemTab.
    public void init(int x, int y, int w, int h, Consumer<AbstractWidget> add) {
        shadowrelease$reading = new FocusRegion(Component.translatable("gui.shadowrelease.system.journal_read"), () -> {});
        shadowrelease$reading.visible = false;
        add.accept(shadowrelease$reading);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$journal(GuiGraphics g, int x, int y, int width, int height, int mx, int my,
                                       int accent, double openness, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        int step = font.lineHeight + 3;
        int measure = Math.min(width - 12, 424);
        int left = x + (width - measure) / 2;
        int top = y;
        var chapter = arc(client);
        if (chapter != null) {
            for (var line : font.split(chapter, measure - 8)) {
                g.drawString(font, line, left + 3, top, MenuSkin.LIGHT, false);
                top += step;
            }
            top += 5;
        }
        shadowrelease$viewport = new Rect(left, top, measure, Math.max(0, y + height - top));
        shadowrelease$reading.place(shadowrelease$viewport);
        shadowrelease$visible = shadowrelease$viewport.height() / step;
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<ReadingPosition<Entry>> anchors = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (var entry : SystemNotificationManager.history()) {
            int start = lines.size();
            var label = Component.literal(entry.title()).withColor(MenuSkin.LIGHT & 0xffffff).append(
                Component.literal("  ·  ").append(ago(now - entry.receivedAtMillis())).withColor(MenuSkin.MUTED & 0xffffff));
            lines.addAll(font.split(label, measure - 8));
            for (String original : entry.lines()) {
                for (String paragraph : original.split("\\R", -1)) {
                    if (paragraph.isBlank()) lines.add(FormattedCharSequence.EMPTY);
                    else lines.addAll(font.split(FormattedText.of(paragraph), measure - 8));
                }
            }
            lines.add(FormattedCharSequence.EMPTY);
            for (int i = start; i < lines.size(); i++) anchors.add(new ReadingPosition<>(entry, i - start));
        }
        shadowrelease$positions = anchors;
        if (lines.isEmpty()) {
            shadowrelease$anchor = null;
            shadowrelease$offset = 0;
            shadowrelease$reading.visible = false;
            g.drawString(font, Component.translatable("screen.monarchslegacy.journal.none"), left, top + 3, MenuSkin.MUTED, false);
            return;
        }
        shadowrelease$offset = ScrollRange.clamp(ReadingPosition.restore(anchors, shadowrelease$anchor, shadowrelease$offset),
            anchors.size(), shadowrelease$visible);
        if (shadowrelease$anchor != null) shadowrelease$followAnchor();
        for (int i = 0; i < shadowrelease$visible && i + shadowrelease$offset < lines.size(); i++) {
            g.drawString(font, lines.get(i + shadowrelease$offset), left + 3, top + i * step, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(g, shadowrelease$viewport, shadowrelease$offset, shadowrelease$visible, lines.size());
    }

    @Override public boolean beforeWidgets() { return true; }

    @Override public boolean scrollAt(double x, double y, double delta) {
        if (shadowrelease$viewport == null || !shadowrelease$viewport.contains(x, y)) return false;
        shadowrelease$move(-(int)Math.signum(delta) * 2);
        return true;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (focused != shadowrelease$reading || focused == null) return false;
        int delta = ScrollRange.keyDelta(key, shadowrelease$visible);
        if (delta == 0) return false;
        shadowrelease$move(delta);
        return true;
    }

    @Unique private void shadowrelease$move(int delta) {
        shadowrelease$offset = ScrollRange.clamp(shadowrelease$offset + delta, shadowrelease$positions.size(), shadowrelease$visible);
        shadowrelease$followAnchor();
    }

    @Unique private void shadowrelease$followAnchor() {
        shadowrelease$anchor = shadowrelease$offset > 0 && shadowrelease$offset < shadowrelease$positions.size()
            ? shadowrelease$positions.get(shadowrelease$offset) : null;
    }
}
