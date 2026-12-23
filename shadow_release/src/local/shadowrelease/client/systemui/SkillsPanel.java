package local.shadowrelease.client.systemui;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.SGKeyMappings;
import com.monarchslegacy.client.screen.SkillCard.Group;
import com.monarchslegacy.client.ui.SkillIcons;
import com.monarchslegacy.client.ui.SystemTextField;
import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.skill.SkillDefinition;
import com.monarchslegacy.core.skill.SkillLoadout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin.Control;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.Holder.Reference;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

public final class SkillsPanel implements TabInput {
    private static final String UI = "gui.shadowrelease.system.skills.";
    private static final int CELL = 22;
    private final Minecraft client = Minecraft.getInstance();
    private final List<Control> filters = new ArrayList<>();
    private final List<SlotControl> slots = new ArrayList<>();
    private BiConsumer<Integer, Integer> slotAction;
    private final List<GridRow> rows = new ArrayList<>();
    private final Map<ResourceKey<SkillDefinition>, Reference<SkillDefinition>> definitions = new HashMap<>();
    private List<SkillSearch.Entry<ResourceKey<SkillDefinition>, Group>> index = List.of();
    private List<SkillSearch.Entry<ResourceKey<SkillDefinition>, Group>> found = List.of();
    private SkillSearch.Filter filter = SkillSearch.Filter.ALL;
    private String query = "";
    private ResourceKey<SkillDefinition> selected;
    private ResourceKey<SkillDefinition> topSkill;
    private SystemTextField search;
    private Control clear;
    private Control passive;
    private FocusRegion gridFocus;
    private FocusRegion detailsFocus;
    private Rect grid;
    private Rect details;
    private Rect right;
    private int columns;
    private int gridScroll;
    private int gridVisible;
    private int detailScroll;
    private int detailCount;
    private int detailVisible;
    private boolean positioned;

    public void init(Rect body, Consumer<AbstractWidget> add, BiConsumer<Integer, Integer> equip,
                     Consumer<ResourceKey<SkillDefinition>> togglePassive) {
        if (positioned && gridScroll < rows.size()) {
            for (int i = gridScroll; i < rows.size(); i++) {
                if (!rows.get(i).cells().isEmpty()) {
                    topSkill = rows.get(i).cells().getFirst().id();
                    break;
                }
            }
        }
        slotAction = equip;
        Font font = client.font;
        int left = Math.min(290, Math.max(138, body.width() * 45 / 100));
        right = new Rect(body.x() + left + 8, body.y(), body.width() - left - 8, body.height());
        int header = font.lineHeight + 6;
        int top = body.y() + 2 * (header + 3) + font.lineHeight + 4;
        grid = new Rect(body.x(), top, left, Math.max(0, body.bottom() - top));
        columns = Math.max(1, (left - 6) / CELL);

        search = new SystemTextField(font, body.x(), body.y(), left - 23, header, label("search"));
        search.setMaxLength(100);
        search.setHint(label("search").withColor(MenuSkin.MUTED & 0xffffff));
        search.setValue(query);
        search.setResponder(value -> {
            if (!query.equals(value)) {
                query = value;
                topSkill = null;
                gridScroll = 0;
                positioned = false;
            }
        });
        add.accept(search);
        clear = new Control(Component.literal("×"), () -> { search.setValue(""); resetFilter(); }, false);
        clear.setTooltip(Tooltip.create(label("clear")));
        clear.place(new Rect(body.x() + left - 20, body.y(), 20, header));
        add.accept(clear);

        filters.clear();
        var modes = SkillSearch.Filter.values();
        for (int i = 0; i < modes.length; i++) {
            var mode = modes[i];
            var name = label("filter." + mode.name().toLowerCase(Locale.ROOT));
            var control = new Control(name, () -> {
                filter = mode;
                topSkill = null;
                gridScroll = 0;
                positioned = false;
            }, false);
            control.setTooltip(Tooltip.create(name));
            int x = body.x() + i * left / modes.length;
            control.place(new Rect(x, body.y() + header + 3, body.x() + (i + 1) * left / modes.length - x - 2, header));
            filters.add(control);
            add.accept(control);
        }
        gridFocus = new FocusRegion(label("catalogue"), () -> {
            if (!found.isEmpty() && found.stream().noneMatch(entry -> entry.id().equals(selected))) select(found.getFirst().id());
        });
        gridFocus.place(grid);
        add.accept(gridFocus);

        int slotHeight = font.lineHeight + 18;
        int slotY = right.bottom() - slotHeight;
        int actionsY = slotY - font.lineHeight - 4;
        details = new Rect(right.x(), right.y(), right.width(), Math.max(0, actionsY - right.y() - 3));
        detailsFocus = new FocusRegion(label("details"), () -> {});
        detailsFocus.place(details);
        add.accept(detailsFocus);

        passive = new Control(label("enable"), () -> {
            if (selected != null) togglePassive.accept(selected);
        }, false);
        passive.place(new Rect(right.x(), actionsY, right.width(), font.lineHeight + 2));
        passive.visible = false;
        add.accept(passive);

        slots.clear();
        for (int i = 0; i < 5; i++) {
            int slot = i;
            int x = right.x() + i * right.width() / 5;
            int width = right.x() + (i + 1) * right.width() / 5 - x - 2;
            var control = new SlotControl(slot, () -> equip.accept(slot, 0));
            control.place(new Rect(x, slotY, width, slotHeight));
            slots.add(control);
            add.accept(control);
        }
        positioned = false;
    }

    private void resetFilter() {
        filter = SkillSearch.Filter.ALL;
        topSkill = null;
        gridScroll = 0;
        positioned = false;
    }

    public void render(GuiGraphics g, int mx, int my, List<Reference<SkillDefinition>> skills, List<Group> groups,
                       Function<Reference<SkillDefinition>, List<Component>> makeDetails) {
        if (grid == null || client.player == null || client.level == null) return;
        Font font = client.font;
        SkillLoadout loadout = SGAttachments.skillLoadout(client.player);
        Map<ResourceKey<SkillDefinition>, Integer> equipped = new HashMap<>();
        for (int slot = 4; slot >= 0; slot--) {
            int index = slot;
            loadout.slot(slot).ifPresent(key -> equipped.put(key, index + 1));
        }
        updateIndex(skills, groups, loadout, equipped);
        clear.active = !query.isEmpty() || filter != SkillSearch.Filter.ALL;
        for (var mode : SkillSearch.Filter.values()) filters.get(mode.ordinal()).selected = filter == mode;
        drawGrid(g, font, mx, my, equipped);
        var entry = definitions.get(selected);
        List<Component> description = entry == null ? List.of(label("choose")) : makeDetails.apply(entry);
        drawDetails(g, font, description);
        boolean canToggle = entry != null && entry.value().isPassive() && loadout.isUnlocked(entry.key());
        passive.visible = canToggle;
        passive.setMessage(label(canToggle && !loadout.isMuted(entry.key()) ? "disable" : "enable"));
        drawSlots(g, font, loadout, entry, mx, my);
        positioned = true;
    }

    private void updateIndex(List<Reference<SkillDefinition>> skills, List<Group> groups, SkillLoadout loadout,
                             Map<ResourceKey<SkillDefinition>, Integer> equipped) {
        var current = new ArrayList<SkillSearch.Entry<ResourceKey<SkillDefinition>, Group>>(skills.size());
        definitions.clear();
        for (int i = 0; i < skills.size(); i++) {
            var holder = skills.get(i);
            var key = holder.key();
            definitions.put(key, holder);
            current.add(new SkillSearch.Entry<>(key, groups.get(i), name(holder.value()).getString(),
                loadout.isUnlocked(key), equipped.containsKey(key)));
        }
        if (positioned && current.equals(index)) return;
        index = current;
        found = SkillSearch.find(index, query, filter);
        if (selected != null && !definitions.containsKey(selected)) select(null);
        rows.clear();
        Group previous = null;
        List<SkillSearch.Entry<ResourceKey<SkillDefinition>, Group>> cells = new ArrayList<>();
        for (var item : found) {
            if (item.group() != previous || cells.size() == columns) {
                if (!cells.isEmpty()) rows.add(new GridRow(null, List.copyOf(cells)));
                cells.clear();
                if (item.group() != previous) rows.add(new GridRow(item.group(), List.of()));
            }
            cells.add(item);
            previous = item.group();
        }
        if (!cells.isEmpty()) rows.add(new GridRow(null, List.copyOf(cells)));
        if (topSkill != null) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).cells().stream().anyMatch(entry -> entry.id().equals(topSkill))) {
                    gridScroll = i;
                    if (i > 0 && rows.get(i - 1).group() != null) gridScroll--;
                    break;
                }
            }
            topSkill = null;
        }
    }

    private void drawGrid(GuiGraphics g, Font font, int mx, int my, Map<ResourceKey<SkillDefinition>, Integer> equipped) {
        int step = font.lineHeight + 1;
        g.drawString(font, label("count", found.size(), index.size()), grid.x(), grid.y() - step - 2, MenuSkin.MUTED, false);
        g.fill(right.x() - 5, right.y(), right.x() - 4, right.bottom(), MenuSkin.LINE);
        gridVisible = Math.max(0, grid.height() / CELL);
        gridScroll = ScrollRange.clamp(gridScroll, rows.size(), gridVisible);
        if (found.isEmpty()) {
            g.drawString(font, MenuSkin.fit(font, label("empty").getString(), grid.width() - 3), grid.x() + 2, grid.y() + 4, MenuSkin.MUTED, false);
        }
        Component tooltip = null;
        for (int i = gridScroll; i < Math.min(rows.size(), gridScroll + gridVisible); i++) {
            var row = rows.get(i);
            int y = grid.y() + (i - gridScroll) * CELL;
            if (row.group() != null) {
                var heading = label("group." + row.group().name().toLowerCase(Locale.ROOT));
                g.drawString(font, MenuSkin.fit(font, heading.getString(), grid.width() - 5), grid.x() + 2, y + (CELL - step) / 2, MenuSkin.LIGHT, false);
                continue;
            }
            for (int j = 0; j < row.cells().size(); j++) {
                var cell = row.cells().get(j);
                int x = grid.x() + j * CELL;
                Rect icon = new Rect(x, y, CELL, CELL);
                boolean hovered = icon.contains(mx, my);
                if (hovered || cell.id().equals(selected)) MenuSkin.outline(g, icon, cell.id().equals(selected) ? MenuSkin.LIGHT : MenuSkin.MUTED);
                SkillIcons.draw(g, cell.id(), definitions.get(cell.id()).value(), x + 2, y + 2, CELL - 4, cell.unlocked() ? 1 : .58f, 1);
                Integer slot = equipped.get(cell.id());
                if (slot != null) {
                    g.fill(x + CELL - 9, y + CELL - 10, x + CELL - 1, y + CELL - 1, 0xff081a31);
                    g.drawString(font, slot.toString(), x + CELL - 8, y + CELL - 9, MenuSkin.LIGHT, false);
                }
                if (hovered) tooltip = Component.literal(cell.name());
            }
        }
        MenuSkin.scrollbar(g, grid, gridScroll, gridVisible, rows.size());
        if (tooltip != null) g.renderTooltip(font, tooltip, mx, my);
    }

    private void drawDetails(GuiGraphics g, Font font, List<Component> description) {
        int step = font.lineHeight + 2;
        var lines = description.stream().flatMap(line -> font.split(line, Math.max(1, details.width() - 7)).stream()).toList();
        detailVisible = Math.max(0, details.height() / step);
        detailCount = lines.size();
        detailScroll = ScrollRange.clamp(detailScroll, detailCount, detailVisible);
        for (int i = 0; i < detailVisible && i + detailScroll < detailCount; i++) {
            FormattedCharSequence line = lines.get(i + detailScroll);
            g.drawString(font, line, details.x() + 2, details.y() + i * step, MenuSkin.TEXT, false);
        }
        MenuSkin.scrollbar(g, details, detailScroll, detailVisible, detailCount);
    }

    private void drawSlots(GuiGraphics g, Font font, SkillLoadout loadout, Reference<SkillDefinition> entry, int mx, int my) {
        var registry = client.level.registryAccess().registryOrThrow(SGRegistries.SKILL);
        var assign = assignable();
        Component hint = label("slots");
        for (int i = 0; i < slots.size(); i++) {
            var control = slots.get(i);
            var key = SGKeyMappings.SKILL_SLOTS[i];
            var binding = key.isUnbound() ? label("unbound") : key.getTranslatedKeyMessage();
            var currentKey = loadout.slot(i).orElse(null);
            var definition = currentKey == null ? null : registry.get(currentKey);
            var current = definition == null ? label("slot_empty") : name(definition);
            control.slotKey = currentKey;
            control.definition = definition;
            control.binding = binding;
            control.unbound = key.isUnbound();
            control.setMessage(label("slot", i + 1, binding, current));
            control.active = assign != null || currentKey != null;
            var help = control.getMessage().copy();
            if (assign != null && entry != null) help.append("\n").append(label("replace", name(entry.value())));
            if (currentKey != null) help.append("\n").append(label("clear_slot"));
            if (!help.equals(control.hint)) {
                control.hint = help;
                control.setTooltip(Tooltip.create(help));
            }
            if (control.isFocused() || slot(i).contains(mx, my)) hint = label("current", current);
        }
        if (!passive.visible) {
            g.drawString(font, MenuSkin.fit(font, hint.getString(), right.width()), right.x(),
                slots.getFirst().getY() - font.lineHeight - 3, MenuSkin.MUTED, false);
        }
    }

    public void previewAt(double x, double y) {
        if (!positioned || !grid.contains(x, y)) return;
        int rowIndex = gridScroll + (int)(y - grid.y()) / CELL;
        int column = (int)(x - grid.x()) / CELL;
        if (rowIndex >= Math.min(rows.size(), gridScroll + gridVisible)) return;
        var row = rows.get(rowIndex);
        if (column < row.cells().size()) select(row.cells().get(column).id());
    }

    private void select(ResourceKey<SkillDefinition> id) {
        if (Objects.equals(id, selected)) return;
        selected = id;
        detailScroll = 0;
    }

    public ResourceKey<SkillDefinition> assignable() {
        var holder = definitions.get(selected);
        if (client.player == null || holder == null || holder.value().isPassive()) return null;
        return SGAttachments.skillLoadout(client.player).isUnlocked(holder.key()) ? holder.key() : null;
    }

    public int slotAt(double x, double y) {
        if (!positioned) return -1;
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            if (new Rect(slot.getX(), slot.getY(), slot.getWidth(), slot.getHeight()).contains(x, y)) return i;
        }
        return -1;
    }

    public Rect slot(int i) {
        var slot = slots.get(i);
        return new Rect(slot.getX(), slot.getY(), slot.getWidth(), slot.getHeight());
    }

    @Override public boolean dismiss(GuiEventListener focused) {
        if (focused == search) return true;
        if (selected == null) return false;
        select(null);
        return true;
    }

    @Override public boolean scrollAt(double x, double y, double delta) {
        int step = -(int)Math.signum(delta);
        if (details.contains(x, y)) {
            detailScroll = ScrollRange.clamp(detailScroll + step, detailCount, detailVisible);
            return true;
        }
        if (grid.contains(x, y)) {
            gridScroll = ScrollRange.clamp(gridScroll + step, rows.size(), gridVisible);
            return true;
        }
        return false;
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        if (key == GLFW.GLFW_KEY_DELETE && focused instanceof SlotControl slot && slot.slotKey != null) {
            slotAction.accept(slot.index, 1);
            return true;
        }
        if (focused == detailsFocus) {
            int delta = ScrollRange.keyDelta(key, detailVisible);
            if (delta == 0) return false;
            detailScroll = ScrollRange.clamp(detailScroll + delta, detailCount, detailVisible);
            return true;
        }
        if (focused != gridFocus || found.isEmpty()) return false;
        int delta = switch (key) {
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_UP -> -columns;
            case GLFW.GLFW_KEY_DOWN -> columns;
            default -> ScrollRange.keyDelta(key, Math.max(1, gridVisible) * columns);
        };
        if (delta == 0) return false;
        int current = -1;
        for (int i = 0; i < found.size(); i++) if (found.get(i).id().equals(selected)) current = i;
        select(found.get(Math.clamp(current < 0 ? 0 : current + delta, 0, found.size() - 1)).id());
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).cells().stream().anyMatch(cell -> cell.id().equals(selected))) {
                gridScroll = ScrollRange.reveal(gridScroll, i, rows.size(), gridVisible);
                break;
            }
        }
        return true;
    }

    private static final class SlotControl extends Control {
        private final int index;
        private ResourceKey<SkillDefinition> slotKey;
        private SkillDefinition definition;
        private Component binding = Component.empty();
        private Component hint;
        private boolean unbound;

        SlotControl(int index, Runnable activate) {
            super(Component.empty(), activate, false);
            this.index = index;
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            Font font = Minecraft.getInstance().font;
            Rect rect = new Rect(getX(), getY(), getWidth(), getHeight());
            g.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), 0x90205176);
            MenuSkin.outline(g, rect, isHoveredOrFocused() ? MenuSkin.LIGHT : MenuSkin.LINE);
            g.drawString(font, Integer.toString(index + 1), rect.x() + 3, rect.y() + 3, MenuSkin.MUTED, false);
            if (definition != null) {
                SkillIcons.draw(g, slotKey, definition, rect.x() + (rect.width() - 14) / 2, rect.y() + 2, 14, 1, 1);
            }
            String label = binding.getString();
            if (unbound && font.width(label) > rect.width() - 4) label = "—";
            String shown = MenuSkin.fit(font, label, rect.width() - 4);
            g.drawString(font, shown, rect.x() + (rect.width() - font.width(shown)) / 2, rect.bottom() - font.lineHeight - 2,
                unbound ? MenuSkin.MUTED : MenuSkin.TEXT, false);
        }
    }

    public static net.minecraft.network.chat.MutableComponent label(String key, Object... args) { return Component.translatable(UI + key, args); }
    private static Component name(SkillDefinition skill) { return Component.translatable(skill.translation()); }
    private record GridRow(Group group, List<SkillSearch.Entry<ResourceKey<SkillDefinition>, Group>> cells) {}
}
