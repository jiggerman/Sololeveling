package local.shadowrelease.client.systemui;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.ui.SystemViewModel;
import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.progression.HunterPower;
import com.monarchslegacy.core.progression.HunterProgression;
import com.monarchslegacy.core.progression.PlayerProgression;
import com.monarchslegacy.core.stat.ManaService;
import com.monarchslegacy.core.stat.StatPreview;
import com.monarchslegacy.core.stat.StatService;
import com.monarchslegacy.core.stat.StatType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin.Control;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import net.minecraft.client.gui.components.events.GuiEventListener;
import local.shadowrelease.mixin.StatEffectAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

public final class StatusPanel {
    private static final String STATUS = "screen.monarchslegacy.status.";
    private static final String UI = "gui.shadowrelease.system.";
    private static final String MENU = "system.monarchslegacy.menu.";
    private final Minecraft client = Minecraft.getInstance();
    private final List<Row> rows = new ArrayList<>();
    private Rect body;
    private Rect list;
    private Rect detail;
    private int rowHeight;
    private int count;
    private int scroll;
    private int detailScroll;
    private int detailLines;
    private boolean rowsPlaced;
    private ResourceKey<StatType> selected;
    private ResourceKey<StatType> described;
    private ResourceKey<StatType> hoveredPreview;
    private FocusRegion detailFocus;
    private MenuLayout.StatusRows layout;
    private int lastMouseX = Integer.MIN_VALUE;
    private int lastMouseY = Integer.MIN_VALUE;

    public void init(Rect rect, Consumer<AbstractWidget> add, BiConsumer<ResourceKey<StatType>, Integer> allocate) {
        body = rect;
        rows.clear();
        rowsPlaced = false;
        if (client.level == null || client.player == null) return;
        var registry = client.level.registryAccess().registry(SGRegistries.STAT_TYPE).orElse(null);
        if (registry == null) return;
        for (var holder : StatService.displayed(registry)) {
            Row row = new Row(holder, allocate);
            rows.add(row);
            add.accept(row.focus);
            add.accept(row.one);
            add.accept(row.five);
        }
        detailFocus = new FocusRegion(Component.translatable(UI + "stat_details"), () -> {});
        add.accept(detailFocus);
    }

    private void measure(Font font) {
        layout = MenuLayout.statusRows(body, rows.size(), font.lineHeight);
        rowHeight = layout.rowHeight();
        count = layout.count();
        list = layout.list();
        detail = layout.detail();
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() - count));
    }

    public void render(GuiGraphics graphics, int mx, int my) {
        if (body == null || client.level == null || client.player == null) return;
        Font font = client.font;
        var progression = SGAttachments.progression(client.player);
        RegistryAccess access = client.level.registryAccess();
        measure(font);
        if (detailFocus != null) detailFocus.place(detail);
        rowsPlaced = true;
        identity(graphics, font, progression, access, mx, my);
        graphics.drawString(font, Component.translatable(STATUS + "stats"), body.x(), layout.heading(), MenuSkin.TEXT, false);
        Component points = HunterProgression.earnsExperience(progression)
            ? Component.translatable(UI + "free", progression.freePoints()) : Component.literal("—");
        String balance = MenuSkin.fit(font, points.getString(), body.width() / 2);
        graphics.drawString(font, balance, body.right() - font.width(balance), layout.heading(), MenuSkin.LIGHT, false);
        Row highlighted = null;
        Row keyboard = null;
        Row first = null;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            boolean visible = i >= scroll && i < scroll + count;
            int y = list.y() + (i - scroll) * rowHeight;
            row.place(body.right(), y, rowHeight, visible, progression, access);
            if (!visible) continue;
            if (first == null) first = row;
            if (selected == null) selected = row.holder.key();
            if (list.contains(mx, my) && my >= y && my < y + rowHeight) highlighted = row;
            if (row.focus.isFocused() || row.one.isFocused() || row.five.isFocused()) keyboard = row;
        }
        boolean pointerMoved = mx != lastMouseX || my != lastMouseY;
        lastMouseX = mx;
        lastMouseY = my;
        if (highlighted != null && (pointerMoved || keyboard == null)) hoveredPreview = highlighted.holder.key();
        Row target = pointerMoved && highlighted != null ? highlighted : keyboard;
        if (target == null) {
            var key = hoveredPreview == null ? selected : hoveredPreview;
            target = rows.stream().filter(row -> row.holder.key().equals(key)).findFirst().orElse(first);
        }
        for (int index = scroll; index < scroll + count; index++) {
            var row = rows.get(index);
            int y = list.y() + (index - scroll) * rowHeight;
            boolean selectedRow = row == target;
            if (selectedRow) {
                graphics.fill(body.x(), y, body.right(), y + rowHeight, MenuSkin.SELECTED);
                MenuSkin.outline(graphics, new Rect(body.x(), y, body.width(), rowHeight), MenuSkin.LIGHT);
            } else {
                graphics.fill(body.x(), y + rowHeight - 1, body.right(), y + rowHeight, MenuSkin.LINE);
            }
            int textY = y + (rowHeight - font.lineHeight) / 2;
            int valueRight = body.right() - (row.one.visible ? 52 : 8);
            int icon = iconIndex(row.holder.key().location());
            if (icon >= 0) graphics.blit(ICONS, body.x() + 5, y + (rowHeight - 9) / 2, icon * 9, 0, 9, 9, 45, 9);
            String value = StatEffectAccess.number(row.preview.raw());
            int labelX = body.x() + (icon >= 0 ? 20 : 6);
            int valueWidth = font.width(value);
            String label = MenuSkin.fit(font, row.name().getString(), valueRight - valueWidth - labelX - 6);
            graphics.drawString(font, label, labelX, textY, MenuSkin.TEXT, false);
            graphics.drawString(font, value, valueRight - valueWidth, textY, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(graphics, list, scroll, count, rows.size());
        drawDetails(graphics, font, target, progression, access, mx, my);
    }

    private static final ResourceLocation ICONS =
        ResourceLocation.fromNamespaceAndPath("shadowrelease", "textures/gui/stat_icons.png");

    private static int iconIndex(ResourceLocation id) {
        if (!id.getNamespace().equals("monarchslegacy")) return -1;
        return switch (id.getPath()) {
            case "vitality" -> 0;
            case "strength" -> 1;
            case "agility" -> 2;
            case "endurance" -> 3;
            case "intelligence" -> 4;
            default -> -1;
        };
    }

    private void identity(GuiGraphics graphics, Font font, PlayerProgression progression, RegistryAccess access, int mx, int my) {
        var definition = progression.playerClass().flatMap(key ->
            access.registry(SGRegistries.PLAYER_CLASS).map(registry -> registry.get(key))).orElse(null);
        var equipped = SGAttachments.hunterRecord(client.player).equipped().flatMap(key ->
            access.registry(SGRegistries.TITLE).map(registry -> registry.get(key))).orElse(null);
        int left = body.x(), right = body.right(), top = body.y(), step = layout.step();
        int reserved = Math.min(body.width() / 3, 92);
        labelValue(graphics, font, STATUS + "name", client.player.getName(), left, top, body.width() - reserved, mx, my);
        labelValue(graphics, font, UI + "class", SystemViewModel.className(progression, definition), left, top + step,
            body.width() - reserved, mx, my);
        labelValue(graphics, font, STATUS + "title", equipped == null ? Component.literal("—") :
            Component.translatable(equipped.translation()), left, top + 2 * step, body.width() - reserved, mx, my);

        String badge = Component.translatable(UI + (progression.isPlayer() ? "level" : "power")).getString();
        badge = MenuSkin.fit(font, badge, reserved);
        graphics.drawString(font, badge, right - font.width(badge), top, MenuSkin.MUTED, false);
        String level = progression.isPlayer() ? Integer.toString(progression.level()) :
            progression.isMeasured() ? Integer.toString(HunterPower.effectiveLevel(progression, access)) : "—";
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(right - font.width(level) * 2, top + step, 0);
            graphics.pose().scale(2, 2, 1);
            graphics.drawString(font, level, 0, 0, MenuSkin.TEXT, false);
        } finally {
            graphics.pose().popPose();
        }

        if (progression.isPlayer() && definition != null) {
            long[] xp = definition.levelProgress(progression.level(), progression.experience());
            int y = top + 3 * step;
            if (xp[1] <= 0) {
                labelValue(graphics, font, MENU + "experience", Component.translatable("system.monarchslegacy.level.max"),
                    left, y, body.width(), mx, my);
            } else {
                String progress = xp[0] + " / " + xp[1];
                long missing = LevelXp.remaining(xp[0], xp[1]);
                Component hint = Component.translatable(UI + "xp_left", progression.level() + 1, missing);
                int width = font.width(hint);
                if (LevelXp.fits(body.width(), font.width(progress), width)) {
                    graphics.drawString(font, progress, left, y, MenuSkin.TEXT, false);
                    graphics.drawString(font, hint, right - width, y, MenuSkin.LIGHT, false);
                } else {
                    String compact = width <= body.width() ? hint.getString() : "↑ " + missing + " XP";
                    graphics.drawString(font, compact, left, y, MenuSkin.LIGHT, false);
                    if (new Rect(left, y, body.width(), step).contains(mx, my)) {
                        graphics.renderTooltip(font, hint.copy().append("  (" + progress + ")"), mx, my);
                    }
                }
            }
        }
        graphics.fill(left, layout.identityDivider(), right, layout.identityDivider() + 1, MenuSkin.LINE);
        bar(graphics, font, "HP", client.player.getHealth(), client.player.getMaxHealth(), layout.facts(), 0xffff8297);
        bar(graphics, font, "MP", progression.mana(), ManaService.maxMana(progression, client.player), layout.facts() + step, MenuSkin.LIGHT);
        labelValue(graphics, font, STATUS + "fatigue", Component.literal(StatEffectAccess.number(progression.fatigue())),
            left, layout.facts() + 2 * step, body.width() / 2, mx, my);
        Component rank = progression.rank().<Component>map(value -> Component.translatable(value.translationKey()))
            .orElseGet(() -> Component.translatable(STATUS + "rank").append("  —"));
        String rankText = MenuSkin.fit(font, rank.getString(), body.width() / 2);
        graphics.drawString(font, rankText, right - font.width(rankText), layout.facts() + 2 * step, MenuSkin.MUTED, false);
        graphics.fill(left, layout.statsDivider(), right, layout.statsDivider() + 1, MenuSkin.LINE);
    }

    private static void labelValue(GuiGraphics g, Font f, String key, Component value, int x, int y, int room, int mx, int my) {
        Component label = Component.translatable(key);
        int labelWidth = f.width(label) + 6;
        g.drawString(f, label, x, y, MenuSkin.MUTED, false);
        String shown = MenuSkin.fit(f, value.getString(), room - labelWidth);
        g.drawString(f, shown, x + labelWidth, y, MenuSkin.TEXT, false);
        if (!shown.equals(value.getString()) && new Rect(x + labelWidth, y, room - labelWidth, 10).contains(mx, my)) {
            g.renderTooltip(f, value, mx, my);
        }
    }

    private void bar(GuiGraphics g, Font f, String name, double value, double max, int y, int tint) {
        String readout = max > 0 ? StatEffectAccess.number(value) + " / " + StatEffectAccess.number(max) : "—";
        g.drawString(f, name, body.x(), y, MenuSkin.MUTED, false);
        g.drawString(f, readout, body.right() - f.width(readout), y, MenuSkin.TEXT, false);
        int x = body.x() + 19;
        int width = Math.max(0, body.right() - f.width(readout) - 7 - x);
        MenuSkin.outline(g, new Rect(x, y + 1, width, 6), MenuSkin.LINE);
        if (max > 0 && width > 2) {
            int length = (int)Math.round((width - 2) * Math.clamp(value / max, 0.0, 1.0));
            g.fill(x + 1, y + 2, x + 1 + length, y + 6, tint);
        }
    }

    private void drawDetails(GuiGraphics graphics, Font font, Row row, PlayerProgression p, RegistryAccess access, int mx, int my) {
        if (detail.height() <= 0) return;
        ResourceKey<StatType> current = row == null ? null : row.holder.key();
        if (!Objects.equals(described, current)) {
            detailScroll = 0;
            described = current;
        }
        List<Component> text = new ArrayList<>();
        if (row == null) {
            text.add(Component.translatable(UI + "no_stats"));
        } else {
            var preview = row.preview(p, access);
            var stat = row.holder.value();
            Component reason = restriction(stat, preview, p);
            if (stat.acceptsPoints() && !preview.capped() && HunterProgression.earnsExperience(p)) {
                boolean five = row.five.isMouseOver(mx, my) || row.five.isFocused();
                var plan = five && reason == null ? row.plan(p.freePoints()) : null;
                boolean batch = plan != null && plan.points() > 0;
                if (five && !batch) text.add(Component.translatable(UI + "next_only").withColor(MenuSkin.LIGHT));
                double predicted = batch ? plan.result().raw() : stat.clamp(preview.raw() + 1);
                text.add(Component.translatable(batch ? UI + "batch" : UI + "next", row.name(),
                    StatEffectAccess.number(preview.raw()), StatEffectAccess.number(predicted),
                    batch ? plan.cost() : preview.nextCost()).withColor(MenuSkin.LIGHT));
                for (int i = 0; i < preview.links().size(); i++) {
                    var link = preview.links().get(i);
                    double gain = batch ? plan.result().links().get(i).total() - link.total() : link.nextPoint();
                    text.add(Component.translatable(UI + "effect", StatEffectAccess.name(link.attribute()),
                        preciseAmount(link.attribute(), gain)).withColor(MenuSkin.TEXT));
                }
                if (batch ? plan.milestone() : preview.links().stream().anyMatch(StatPreview.Link::nextMilestone)) {
                    text.add(Component.translatable(UI + "threshold").withColor(MenuSkin.WARNING));
                }
            } else {
                text.add(row.name().copy().withColor(MenuSkin.LIGHT));
            }
            if (reason != null) text.add(reason.copy().withColor(MenuSkin.WARNING));
            text.add(Component.translatable(UI + "origin",
                StatEffectAccess.number(StatService.classBase(p, access, row.holder.key(), stat)),
                StatEffectAccess.number(StatService.rankBonus(p, access, row.holder.key())),
                StatEffectAccess.number(preview.placed())).withColor(MenuSkin.MUTED));
            for (var link : preview.links()) {
                text.add(Component.translatable(STATUS + "tip.link", StatEffectAccess.name(link.attribute()),
                    preciseAmount(link.attribute(), link.total())).withColor(MenuSkin.MUTED));
                if (link.milestoneAt() >= 0 && stat.acceptsPoints() && !preview.capped()) {
                    text.add(Component.translatable(STATUS + "tip.milestone", link.milestoneAt(),
                        preciseAmount(link.attribute(), link.milestoneGain())).withColor(MenuSkin.MUTED));
                }
            }
        }
        var lines = text.stream().flatMap(line -> font.split(line, Math.max(1, detail.width() - 14)).stream()).toList();
        int step = font.lineHeight + 1;
        int visible = Math.max(0, (detail.height() - 7) / step);
        detailLines = Math.max(0, lines.size() - visible);
        detailScroll = Math.clamp(detailScroll, 0, detailLines);
        graphics.fill(detail.x(), detail.y(), detail.right(), detail.bottom(), 0xf0061a31);
        graphics.fill(detail.x(), detail.y(), detail.x() + 1, detail.bottom(), MenuSkin.LIGHT);
        for (int i = 0; i < visible && i + detailScroll < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i + detailScroll);
            graphics.drawString(font, line, detail.x() + 6, detail.y() + 4 + i * step, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(graphics, detail, detailScroll, visible, lines.size());
    }

    static String preciseAmount(ResourceLocation attribute, double amount) {
        double scaled = StatEffectAccess.scaled(attribute, amount);
        if (scaled == 0 || !Double.isFinite(scaled) || Math.abs(scaled) >= 1) return StatEffectAccess.amount(attribute, amount);
        String unitZero = StatEffectAccess.amount(attribute, 0);
        String decimal = I18n.get(STATUS + "decimal");
        BigDecimal rounded = BigDecimal.valueOf(Math.abs(scaled)).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
        String number = rounded.signum() == 0 ? "<0" + decimal + "000001" : rounded.toPlainString().replace(".", decimal);
        return unitZero.replace("+0", (scaled > 0 ? "+" : "−") + number);
    }

    private static Component restriction(StatType stat, StatPreview.Preview preview, PlayerProgression p) {
        return switch (StatAvailability.of(stat, preview, HunterProgression.earnsExperience(p), p.isMeasured(), p.freePoints())) {
            case AVAILABLE -> null;
            case FIXED -> Component.translatable(STATUS + "tip.fixed");
            case UNMEASURED -> Component.translatable(STATUS + "unmeasured");
            case NEEDS_CLASS -> Component.translatable(STATUS + "from_rank");
            case CAPPED -> Component.translatable(STATUS + "tip.capped");
            case NO_POINTS -> Component.translatable(UI + "no_points");
            case INSUFFICIENT -> Component.translatable(UI + "insufficient", preview.nextCost());
        };
    }

    public boolean click(double mx, double my, int button) {
        if (button != 0 || !rowsPlaced || list == null || !list.contains(mx, my)) return false;
        int index = scroll + (int)(my - list.y()) / rowHeight;
        if (index >= rows.size()) return false;
        Row row = rows.get(index);
        if (row.one.isMouseOver(mx, my) || row.five.isMouseOver(mx, my)) return false;
        select(row.holder.key());
        return true;
    }

    private void select(ResourceKey<StatType> key) {
        selected = key;
        hoveredPreview = null;
    }

    public boolean wheel(double x, double y, double delta) {
        if (list == null || detail == null) return false;
        int step = -(int)Math.signum(delta);
        if (detail.contains(x, y) && detailLines > 0) {
            detailScroll = Math.clamp(detailScroll + step, 0, detailLines);
            return true;
        }
        if (list.contains(x, y) && rows.size() > count) {
            scroll = ScrollRange.clamp(scroll + step, rows.size(), count);
            invalidateRows();
            return true;
        }
        return false;
    }

    private void invalidateRows() {
        rowsPlaced = false;
        for (Row row : rows) row.hide();
    }

    public boolean keyAt(int key, GuiEventListener focused) {
        if (focused == null || detail == null) return false;
        if (focused == detailFocus) {
            int step = ScrollRange.keyDelta(key, Math.max(1, detail.height() / layout.step()));
            if (step == 0) return false;
            detailScroll = Math.clamp(detailScroll + step, 0, detailLines);
            return true;
        }
        int delta = ScrollRange.keyDelta(key, count);
        if (delta == 0) return false;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (focused != row.focus && focused != row.one && focused != row.five) continue;
            int next = Math.clamp(i + delta, 0, rows.size() - 1);
            int position = ScrollRange.reveal(scroll, next, rows.size(), count);
            if (position != scroll) {
                scroll = position;
                invalidateRows();
            }
            select(rows.get(next).holder.key());
            client.screen.setFocused(rows.get(next).focus);
            return true;
        }
        return false;
    }

    private final class Row {
        private final Reference<StatType> holder;
        private final Control focus;
        private final Control one;
        private final Control five;
        private final boolean accepts;
        private double base = Double.NaN;
        private double placed = Double.NaN;
        private StatPreview.Preview preview;
        private Component shownReason;
        private int planBudget = -1;
        private StatPlan plan;

        private Row(Reference<StatType> holder, BiConsumer<ResourceKey<StatType>, Integer> allocate) {
            this.holder = holder;
            accepts = holder.value().acceptsPoints();
            focus = new Control(name(), () -> select(holder.key()), true) {
                @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
                    if (isFocused()) {
                        MenuSkin.outline(g, new Rect(getX(), getY(), getWidth(), getHeight()), MenuSkin.TEXT);
                    }
                }
            };
            one = button(1, allocate);
            five = button(5, allocate);
            hide();
        }

        private Control button(int number, BiConsumer<ResourceKey<StatType>, Integer> allocate) {
            return new Control(Component.literal("+" + number), () -> {
                if (client.player == null || client.level == null) return;
                var p = SGAttachments.progression(client.player);
                var preview = preview(p, client.level.registryAccess());
                if (restriction(holder.value(), preview, p) == null) {
                    select(holder.key());
                    allocate.accept(holder.key(), number);
                }
            }, false);
        }

        private Component name() { return Component.translatable(holder.value().translationKey()); }

        private StatPreview.Preview preview(PlayerProgression p, RegistryAccess access) {
            double nextBase = StatService.base(p, access, holder.key(), holder.value());
            double nextPlaced = StatService.placed(p, holder.key());
            if (base != nextBase || placed != nextPlaced) {
                base = nextBase;
                placed = nextPlaced;
                preview = StatPreview.of(holder.value(), base, placed);
                planBudget = -1;
            }
            return preview;
        }

        private StatPlan plan(int budget) {
            if (planBudget != budget) {
                plan = StatPlan.of(5, budget, preview, add -> StatPreview.of(holder.value(), base, placed + add));
                planBudget = budget;
            }
            return plan;
        }

        private void hide() {
            one.visible = five.visible = focus.visible = false;
        }

        private void place(int right, int y, int height, boolean visible, PlayerProgression p, RegistryAccess access) {
            boolean buttons = visible && accepts && HunterProgression.earnsExperience(p);
            focus.place(new Rect(body.x(), y, visible ? body.width() - (buttons ? 49 : 0) : 0, height));
            one.place(new Rect(right - 47, y + 1, buttons ? 20 : 0, height - 2));
            five.place(new Rect(right - 24, y + 1, buttons ? 20 : 0, height - 2));
            if (!visible) return;
            Component reason = restriction(holder.value(), preview(p, access), p);
            boolean available = reason == null;
            if (!Objects.equals(shownReason, reason) || one.getTooltip() == null) {
                shownReason = reason;
                one.setTooltip(Tooltip.create(available ? Component.translatable(UI + "allocate", name(), 1) : reason));
                five.setTooltip(Tooltip.create(available ? Component.translatable(UI + "allocate", name(), 5) : reason));
            }
            one.active = five.active = available;
        }
    }
}
