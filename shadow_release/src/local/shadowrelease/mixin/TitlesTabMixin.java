package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.client.screen.TitlesTab;
import com.monarchslegacy.core.title.HunterRecord;
import com.monarchslegacy.core.title.TitleDefinition;
import com.monarchslegacy.core.title.TitleExploit;
import java.util.ArrayList;
import java.util.List;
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
public abstract class TitlesTabMixin implements TabInput {
    @Shadow private List<Reference<TitleDefinition>> titles;
    @Shadow private int scroll;
    @Shadow private void refresh(Minecraft client) { throw new AssertionError(); }
    @Unique private static final int shadowrelease$row = 22;
    @Unique private final ActionSelection<ResourceKey<TitleDefinition>> shadowrelease$selection = new ActionSelection<>();
    @Unique private int shadowrelease$detailsScroll;
    @Unique private int shadowrelease$detailsCount;
    @Unique private int shadowrelease$detailsVisible;
    @Unique private int shadowrelease$confirmedIndex = -1;
    @Unique private Rect shadowrelease$list;
    @Unique private Rect shadowrelease$details;
    @Unique private FocusRegion shadowrelease$listFocus;
    @Unique private FocusRegion shadowrelease$detailFocus;
    @Unique private Control shadowrelease$equip;

    // TitlesTab inherits the default no-op init from SystemTab.
    public void init(int x, int y, int width, int height, Consumer<AbstractWidget> add) {
        int left = Math.clamp(width * 37 / 100, 100, 258);
        int rowCount = height / shadowrelease$row;
        int step = Minecraft.getInstance().font.lineHeight + 2;
        shadowrelease$list = new Rect(x, y, left, rowCount * shadowrelease$row);
        shadowrelease$details = new Rect(x + left + 10, y, width - left - 13, Math.max(0, height - step - 9));
        shadowrelease$listFocus = new FocusRegion(shadowrelease$text("list"), () -> {});
        shadowrelease$listFocus.place(shadowrelease$list);
        add.accept(shadowrelease$listFocus);
        shadowrelease$detailFocus = new FocusRegion(shadowrelease$text("details"), () -> {});
        shadowrelease$detailFocus.place(shadowrelease$details);
        add.accept(shadowrelease$detailFocus);
        shadowrelease$equip = new Control(shadowrelease$text("equip"), this::shadowrelease$activate, false);
        shadowrelease$equip.place(new Rect(shadowrelease$details.x(), y + height - step - 4,
            Math.min(120, shadowrelease$details.width()), step + 4));
        shadowrelease$equip.active = false;
        add.accept(shadowrelease$equip);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$titles(GuiGraphics g, int x, int y, int width, int height, int mx, int my,
                                      int accent, double openness, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || shadowrelease$list == null) return;
        Font font = client.font;
        refresh(client);
        HunterRecord record = SGAttachments.hunterRecord(client.player);
        int visible = shadowrelease$list.height() / shadowrelease$row;
        scroll = ScrollRange.clamp(scroll, titles.size(), visible);
        shadowrelease$equip.visible = !titles.isEmpty();
        if (titles.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.monarchslegacy.titles.none"),
                x + width / 2, y + height / 2, MenuSkin.MUTED);
            return;
        }
        var chosen = titles.stream().filter(holder -> holder.key().equals(shadowrelease$selection.get()))
            .findFirst().orElse(titles.getFirst());
        if (shadowrelease$selection.get() == null || !chosen.key().equals(shadowrelease$selection.get())) {
            shadowrelease$preview(chosen.key());
        }
        for (int i = scroll; i < Math.min(titles.size(), scroll + visible); i++) {
            var holder = titles.get(i);
            var title = holder.value();
            int top = y + (i - scroll) * shadowrelease$row;
            boolean selected = holder.key().equals(chosen.key());
            boolean worn = record.equipped().filter(holder.key()::equals).isPresent();
            boolean unlocked = title.unlocked(record, holder.key());
            Rect row = new Rect(x, top + 1, shadowrelease$list.width() - 3, shadowrelease$row - 2);
            boolean over = row.contains(mx, my);
            if (selected || over) {
                g.fill(row.x(), row.y(), row.right(), row.bottom(), MenuSkin.SELECTED);
                if (selected) MenuSkin.outline(g, row, MenuSkin.LIGHT);
            } else {
                g.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), MenuSkin.LINE);
            }
            var name = Component.translatable(title.translation());
            String label = MenuSkin.fit(font, name.getString(), row.width() - 20);
            String mark = worn ? "◆" : unlocked ? "✓" : "·";
            g.drawString(font, mark, x + 5, top + 6, worn ? MenuSkin.LIGHT : MenuSkin.MUTED, false);
            g.drawString(font, label, x + 18, top + 6, unlocked ? MenuSkin.TEXT : MenuSkin.MUTED, false);
            if (over && !label.equals(name.getString())) g.renderTooltip(font, name, mx, my);
        }
        MenuSkin.scrollbar(g, shadowrelease$list, scroll, visible, titles.size());
        int start = shadowrelease$details.x();
        g.fill(start - 5, y, start - 4, y + height, MenuSkin.LINE);
        shadowrelease$titleDetails(g, client, record, chosen);
    }

    @Unique
    private void shadowrelease$titleDetails(GuiGraphics g, Minecraft client, HunterRecord record, Reference<TitleDefinition> chosen) {
        Font font = client.font;
        var title = chosen.value();
        int kills = record.kills(chosen.key());
        boolean unlocked = title.unlocked(record, chosen.key());
        boolean worn = record.equipped().filter(chosen.key()::equals).isPresent();
        Component state = shadowrelease$text(worn ? "worn" : unlocked ? "earned" : "locked");
        shadowrelease$equip.active = unlocked;
        shadowrelease$equip.setMessage(shadowrelease$text(worn ? "remove" : "equip"));
        shadowrelease$equip.setTooltip(unlocked ? null : Tooltip.create(state));

        var content = new ArrayList<Component>();
        content.add(Component.translatable(title.translation()).withColor(MenuSkin.LIGHT & 0xffffff));
        content.add(state.copy().withColor((unlocked ? MenuSkin.MUTED : MenuSkin.WARNING) & 0xffffff));
        boolean hidden = !unlocked && title.exploit().filter(exploit ->
            exploit instanceof TitleExploit.Quest || exploit instanceof TitleExploit.Boss
                || exploit instanceof TitleExploit.Moment || exploit instanceof TitleExploit.Survive).isPresent();
        if (hidden) {
            content.add(shadowrelease$text("hidden"));
        } else {
            if (!title.description().isBlank()) content.add(Component.translatable(title.description()));
            title.exploit().ifPresent(exploit -> content.add(shadowrelease$text("condition",
                exploit.describe(client.level.registryAccess()))));
        }

        int progress = 0;
        if (!title.isExploit() && !title.tiers().isEmpty()) {
            int current = title.tierFor(kills);
            int next = current + 1;
            var tiers = title.tiers();
            int goal = tiers.get(Math.min(next, tiers.size() - 1)).kills();
            content.add(shadowrelease$text("kills", kills, goal));
            if (unlocked) content.add(shadowrelease$text("bonus", Math.round(title.bonusFor(kills) * 100)));
            if (next < tiers.size()) content.add(shadowrelease$text("next_bonus", Math.round(tiers.get(next).damageBonus() * 100)));
            if (next == tiers.size()) content.add(Component.translatable("screen.monarchslegacy.titles.complete"));
            double fraction = Math.clamp((double)kills / Math.max(1, goal), 0.0, 1.0);
            int barX = shadowrelease$details.x() + 2;
            int barY = shadowrelease$details.bottom() - 6;
            int barWidth = shadowrelease$details.width() - 5;
            g.fill(barX, barY, barX + barWidth, barY + 3, MenuSkin.LINE);
            g.fill(barX, barY, barX + (int)Math.round(barWidth * fraction), barY + 3, MenuSkin.LIGHT);
            progress = 8;
        }
        if (!hidden) title.boon().ifPresent(boon -> content.addAll(TitleBoonAccess.lines(boon)));

        int step = font.lineHeight + 2;
        var lines = content.stream().flatMap(line -> font.split(line, Math.max(1, shadowrelease$details.width() - 6)).stream()).toList();
        shadowrelease$detailsVisible = Math.max(0, (shadowrelease$details.height() - progress) / step);
        shadowrelease$detailsCount = lines.size();
        shadowrelease$detailsScroll = ScrollRange.clamp(shadowrelease$detailsScroll, lines.size(), shadowrelease$detailsVisible);
        for (int i = 0; i < shadowrelease$detailsVisible && i + shadowrelease$detailsScroll < lines.size(); i++) {
            g.drawString(font, lines.get(i + shadowrelease$detailsScroll), shadowrelease$details.x() + 2,
                shadowrelease$details.y() + i * step, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(g, shadowrelease$details, shadowrelease$detailsScroll, shadowrelease$detailsVisible, lines.size());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$selectTitle(double mx, double my, int button, int x, int y, int w, int h,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (shadowrelease$confirmedIndex >= 0) return;
        cir.setReturnValue(false);
        if (button != 0 || shadowrelease$list == null || !shadowrelease$list.contains(mx, my)) return;
        int index = scroll + (int)(my - y) / shadowrelease$row;
        if (index < titles.size()) shadowrelease$preview(titles.get(index).key());
    }

    @Unique
    private void shadowrelease$preview(ResourceKey<TitleDefinition> key) {
        if (shadowrelease$selection.select(key)) shadowrelease$detailsScroll = 0;
    }

    @Unique
    private void shadowrelease$activate() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        refresh(client);
        var record = SGAttachments.hunterRecord(client.player);
        shadowrelease$selection.activate(key -> titles.stream().anyMatch(holder ->
            holder.key().equals(key) && holder.value().unlocked(record, key)), this::shadowrelease$stockActivate);
    }

    @Unique
    private void shadowrelease$stockActivate(ResourceKey<TitleDefinition> key) {
        int previous = scroll;
        int index = shadowrelease$index(key);
        if (index < 0) return;
        scroll = index;
        shadowrelease$confirmedIndex = index;
        try {
            int x = shadowrelease$list.x();
            int y = shadowrelease$list.y();
            ((SystemTab)(Object)this).mouseClicked(x + 3, y + 3, 0, x, y, shadowrelease$list.width(), shadowrelease$row);
        } finally {
            scroll = previous;
            shadowrelease$confirmedIndex = -1;
        }
    }

    @Unique
    private int shadowrelease$index(ResourceKey<TitleDefinition> key) {
        for (int i = 0; i < titles.size(); i++) if (titles.get(i).key().equals(key)) return i;
        return -1;
    }

    @Override public boolean beforeWidgets() { return true; }

    @Override public boolean scrollAt(double x, double y, double delta) {
        int step = -(int)Math.signum(delta);
        if (shadowrelease$list.contains(x, y)) {
            scroll = ScrollRange.clamp(scroll + step, titles.size(), shadowrelease$list.height() / shadowrelease$row);
            return true;
        }
        if (shadowrelease$details.contains(x, y)) {
            shadowrelease$detailsScroll = ScrollRange.clamp(shadowrelease$detailsScroll + step,
                shadowrelease$detailsCount, shadowrelease$detailsVisible);
            return true;
        }
        return false;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (focused == shadowrelease$detailFocus) {
            int delta = ScrollRange.keyDelta(key, shadowrelease$detailsVisible);
            if (delta == 0) return false;
            shadowrelease$detailsScroll = ScrollRange.clamp(shadowrelease$detailsScroll + delta,
                shadowrelease$detailsCount, shadowrelease$detailsVisible);
            return true;
        }
        if (focused != shadowrelease$listFocus || titles.isEmpty()) return false;
        int visible = shadowrelease$list.height() / shadowrelease$row;
        int delta = ScrollRange.keyDelta(key, visible);
        if (delta == 0) return false;
        int index = Math.clamp(shadowrelease$index(shadowrelease$selection.get()) + delta, 0, titles.size() - 1);
        shadowrelease$preview(titles.get(index).key());
        scroll = ScrollRange.reveal(scroll, index, titles.size(), visible);
        return true;
    }

    @Unique private static Component shadowrelease$text(String suffix, Object... args) {
        return Component.translatable("gui.shadowrelease.system.titles." + suffix, args);
    }
}
