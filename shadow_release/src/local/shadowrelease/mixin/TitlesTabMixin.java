package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.TitlesTab;
import com.monarchslegacy.core.title.HunterRecord;
import com.monarchslegacy.core.title.TitleDefinition;
import java.util.List;
import java.util.ArrayList;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder.Reference;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TitlesTab.class, remap = false)
public abstract class TitlesTabMixin {
    @Shadow private List<Reference<TitleDefinition>> titles;
    @Shadow private int scroll;
    @Shadow private void refresh(Minecraft client) { throw new AssertionError(); }
    @Shadow private void renderProgress(GuiGraphics g, Minecraft client, TitleDefinition title, int kills,
                                       int tier, int x, int y, int width, int color, double opacity) { throw new AssertionError(); }
    @Unique private static final String shadowrelease$prefix = "screen.monarchslegacy.titles.";
    @Unique private ResourceKey<TitleDefinition> shadowrelease$selected;
    @Unique private int shadowrelease$detailsScroll;
    @Unique private int shadowrelease$detailsMax;
    @Unique private boolean shadowrelease$detailsHovered;

    @Unique
    private int shadowrelease$listWidth(int width) { return Math.clamp(width * 37 / 100, 100, 258); }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$titles(GuiGraphics g, int x, int y, int width, int height, int mx, int my,
                                      int accent, double openness, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        Font font = client.font;
        refresh(client);
        HunterRecord record = SGAttachments.hunterRecord(client.player);
        int leftWidth = shadowrelease$listWidth(width);
        int visible = Math.max(0, height / 22);
        scroll = Math.clamp(scroll, 0, Math.max(0, titles.size() - visible));
        if (titles.isEmpty()) {
            g.drawCenteredString(font, Component.translatable(shadowrelease$prefix + "none"), x + width / 2, y + height / 2, MenuSkin.MUTED);
            shadowrelease$detailsMax = 0;
            return;
        }
        Reference<TitleDefinition> chosen = titles.stream().filter(holder -> holder.key().equals(shadowrelease$selected))
            .findFirst().orElse(titles.getFirst());
        for (int i = scroll; i < Math.min(titles.size(), scroll + visible); i++) {
            var holder = titles.get(i);
            var title = holder.value();
            int top = y + (i - scroll) * 22;
            boolean selected = holder.key().equals(chosen.key());
            boolean worn = record.equipped().filter(holder.key()::equals).isPresent();
            boolean unlocked = title.unlocked(record, holder.key());
            boolean over = new Rect(x, top + 2, leftWidth, 20).contains(mx, my);
            if (selected || over) {
                g.fill(x, top + 1, x + leftWidth, top + 21, MenuSkin.SELECTED);
                if (selected) MenuSkin.outline(g, new Rect(x, top + 1, leftWidth, 20), MenuSkin.LINE);
            } else {
                g.fill(x, top + 20, x + leftWidth, top + 21, MenuSkin.LINE);
            }
            String label = MenuSkin.fit(font, Component.translatable(title.translation()).getString(), leftWidth - 24);
            String mark = worn ? "◆" : unlocked ? "✓" : "·";
            g.drawString(font, mark, x + 5, top + 6, worn ? MenuSkin.LIGHT : MenuSkin.MUTED, false);
            g.drawString(font, label, x + 18, top + 6, unlocked ? MenuSkin.TEXT : MenuSkin.MUTED, false);
        }
        int start = x + leftWidth + 10;
        g.fill(start - 5, y, start - 4, y + height, MenuSkin.LINE);
        int room = width - leftWidth - 13;
        shadowrelease$detailsHovered = new Rect(start, y, room, height).contains(mx, my);
        var title = chosen.value();
        int kills = record.kills(chosen.key());
        boolean unlocked = title.unlocked(record, chosen.key());
        List<Component> details = new ArrayList<>();
        details.add(Component.translatable(title.translation()).withColor(MenuSkin.LIGHT));
        if (record.equipped().filter(chosen.key()::equals).isPresent()) {
            details.add(Component.translatable(shadowrelease$prefix + "worn").withColor(MenuSkin.MUTED));
        } else if (unlocked) {
            details.add(Component.translatable(shadowrelease$prefix + "earned").withColor(MenuSkin.MUTED));
        }
        if (!title.description().isEmpty()) details.add(Component.translatable(title.description()));
        title.exploit().ifPresent(exploit -> details.add(Component.translatable(shadowrelease$prefix + "how",
            exploit.describe(client.level.registryAccess()))));
        title.boon().ifPresent(boon -> details.addAll(TitleBoonAccess.lines(boon)));
        var lines = details.stream().flatMap(line -> font.split(line, Math.max(1, room - 4)).stream()).toList();
        int progress = title.isExploit() ? 0 : 13;
        int available = Math.max(0, (height - progress) / 11);
        shadowrelease$detailsMax = Math.max(0, lines.size() - available);
        shadowrelease$detailsScroll = Math.clamp(shadowrelease$detailsScroll, 0, shadowrelease$detailsMax);
        for (int i = 0; i < available && i + shadowrelease$detailsScroll < lines.size(); i++) {
            g.drawString(font, lines.get(i + shadowrelease$detailsScroll), start, y + i * 11, MenuSkin.TEXT, false);
        }
        if (progress != 0 && room > 68) {
            renderProgress(g, client, title, kills, title.tierFor(kills), start, y + height - 8, room, accent, openness);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$selectTitle(double mx, double my, int button, int x, int y, int w, int h,
                                           CallbackInfoReturnable<Boolean> cir) {
        int row = (int)(my - y - 2) / 22;
        if (button != 0 || !new Rect(x, y + 2, shadowrelease$listWidth(w), Math.max(0, h / 22 * 22 - 2)).contains(mx, my)
            || scroll + row >= titles.size()) {
            cir.setReturnValue(false);
            return;
        }
        var key = titles.get(scroll + row).key();
        if (!key.equals(shadowrelease$selected)) {
            shadowrelease$selected = key;
            shadowrelease$detailsScroll = 0;
        }
        // The original method still performs the click-to-toggle action for unlocked titles.
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$titleDetailsWheel(double delta, int x, int y, int w, int h,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (shadowrelease$detailsHovered) {
            shadowrelease$detailsScroll = Math.clamp(shadowrelease$detailsScroll - (int)Math.signum(delta), 0, shadowrelease$detailsMax);
            cir.setReturnValue(true);
        }
    }
}
