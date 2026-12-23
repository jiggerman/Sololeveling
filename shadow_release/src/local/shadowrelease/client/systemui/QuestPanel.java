package local.shadowrelease.client.systemui;

import com.monarchslegacy.client.ui.QuestViews;
import com.monarchslegacy.core.quest.QuestCategory;
import com.monarchslegacy.core.quest.QuestRecord;
import com.monarchslegacy.core.quest.arc.StoryArc;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin.Control;
import local.shadowrelease.client.systemui.MenuSkin.FocusRegion;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

public final class QuestPanel {
    private static final String QUEST = "screen.monarchslegacy.quests.";
    private static final int LINE = 11;
    private static final int CARD = 39;
    private final Minecraft client = Minecraft.getInstance();
    private final EnumMap<Category, Page> pages = new EnumMap<>(Category.class);
    private final List<Line> lines = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private Category selected = Category.STORY;
    private Rect reading;
    private boolean side;
    private FocusRegion readingFocus;
    private final List<FocusRegion> actionFocus = new ArrayList<>();
    private int maxScroll;
    private int visibleLines;

    public boolean isNew() { return pages.isEmpty(); }

    public void init(Rect body, Consumer<AbstractWidget> add) {
        hits.clear();
        side = body.width() >= 330 && body.height() >= CARD * 4;
        int left = side ? Math.clamp(body.width() * 32 / 100, 114, 204) : body.width();
        Rect categories = new Rect(body.x(), body.y(), left, side ? body.height() : 18);
        int start = side ? body.x() + left + 10 : body.x();
        int top = side ? body.y() : body.y() + 24;
        reading = new Rect(start, top, Math.min(490, body.right() - start), body.bottom() - top);
        for (Category category : Category.values()) {
            var page = pages.computeIfAbsent(category, k -> new Page());
            Runnable choose = () -> {
                selected = category;
                maxScroll = 0;
                hits.clear();
                pages.forEach((key, value) -> value.control.selected = key == selected);
            };
            var control = side ? new CategoryControl(category.label(), choose)
                               : new Control(category.label(), choose, false);
            control.setTooltip(Tooltip.create(category.label()));
            control.selected = selected == category;
            int index = category.ordinal();
            int x = side ? categories.x() : categories.x() + index * categories.width() / 4;
            int y = side ? categories.y() + index * CARD : categories.y();
            int width = side ? left : categories.x() + (index + 1) * categories.width() / 4 - x - 2;
            control.place(new Rect(x, y, width, side ? CARD - 3 : 16));
            page.control = control;
            add.accept(control);
        }
        readingFocus = new FocusRegion(Component.translatable("gui.shadowrelease.system.quests_read"), () -> {});
        readingFocus.place(reading);
        add.accept(readingFocus);
        actionFocus.clear();
        for (int i = 0; i < reading.height() / LINE; i++) {
            int index = i;
            var control = new FocusRegion(Component.empty(), () -> invoke(index));
            control.visible = false;
            actionFocus.add(control);
            add.accept(control);
        }
    }

    public void render(GuiGraphics g, int mx, int my, Supplier<Optional<StoryArc.View>> story,
                       Function<QuestViews.Quest, List<QuestLine>> tracking, NativeLines nativeLines) {
        if (reading == null || client.player == null) return;
        Font font = client.font;
        List<QuestViews.Quest> all = QuestViews.active(client.player);
        long now = System.currentTimeMillis();
        for (var entry : pages.entrySet()) {
            Page page = entry.getValue();
            if (!(page.control instanceof CategoryControl card)) continue;
            var quest = all.stream().filter(q -> Category.of(q.category()) == entry.getKey()).findFirst();
            card.subtitle = quest.map(QuestViews.Quest::title).orElse(Component.translatable(QUEST + "none"));
        }
        if (side) g.fill(reading.x() - 6, reading.y(), reading.x() - 5, reading.bottom(), MenuSkin.LINE);
        Page page = pages.get(selected);
        var quests = all.stream().filter(q -> Category.of(q.category()) == selected).toList();
        var primary = quests.isEmpty() ? null : quests.getFirst();
        Object key = primary == null ? null : primary.title().getContents() instanceof TranslatableContents text
            ? text.getKey() : primary.title().getString();
        if (!Objects.equals(key, page.quest)) {
            page.quest = key;
            page.scroll = 0;
        }
        var arc = selected == Category.STORY ? story.get() : Optional.<StoryArc.View>empty();
        QuestViews.Goal primaryGoal = primary == null || arc.isPresent() ? null :
            primary.goals().stream().filter(goal -> !goal.done()).findFirst().orElse(null);
        hits.clear();
        lines.clear();
        for (var action : actionFocus) action.visible = false;
        int top = reading.y();
        if (primary != null) {
            if (arc.isPresent()) {
                var view = arc.get();
                Component part = Component.translatable(view.part().titleKey());
                if (!part.getString().equalsIgnoreCase(primary.title().getString())) {
                    wrapped(Component.translatable(QUEST + "arc_part", view.part().roman(), part), MenuSkin.MUTED);
                }
                wrapped(Component.translatable("quest.monarchslegacy.window.chapter", view.number(), primary.title()), MenuSkin.LIGHT);
            } else {
                wrapped(Component.translatable(primary.category().translationKey()), MenuSkin.MUTED);
                wrapped(primary.title(), MenuSkin.LIGHT);
            }
            if (arc.isPresent() && arc.get().current() >= 0) {
                var view = arc.get();
                wrapped(Component.translatable(QUEST + "arc_now", view.current() + 1, view.chapter().steps()), MenuSkin.MUTED);
                wrapped(Component.translatable("gui.shadowrelease.system.current_goal"), MenuSkin.LIGHT);
                var goal = view.definition().objectives().get(view.chapter().order().get(view.current()));
                wrapped(goal.line(view.instance().progressAt(view.chapter().order().get(view.current()))), MenuSkin.TEXT);
            } else if (primaryGoal != null) {
                wrapped(Component.translatable("gui.shadowrelease.system.current_goal"), MenuSkin.LIGHT);
                wrapped(primaryGoal.line(), MenuSkin.TEXT);
            }
            int pinned = Math.min(lines.size(), Math.max(0, Math.min(8, reading.height() / LINE / 2)));
            for (int i = 0; i < pinned; i++) draw(g, font, lines.get(i), top + i * LINE, mx, my);
            lines.subList(0, pinned).clear();
            top += pinned * LINE + 4;
            g.fill(reading.x(), top - 3, reading.right(), top - 2, MenuSkin.LINE);
        }
        if (primary == null && (selected == Category.STORY || selected == Category.TRAINING)) {
            wrapped(Component.translatable(QUEST + "none"), MenuSkin.MUTED);
        }
        for (var quest : quests) {
            long remaining = quest.remainingMillis(now);
            if (quest != primary) wrapped(quest.title(), MenuSkin.LIGHT);
            if (remaining < Long.MAX_VALUE) wrapped(Component.literal(QuestViews.clock(remaining)),
                remaining < 600_000 ? MenuSkin.WARNING : MenuSkin.MUTED);
            if (quest == primary && arc.isPresent() && arc.get().current() >= 0) {
                var view = arc.get();
                wrapped(Component.translatable(view.chapter().hintKey(view.current())), MenuSkin.TEXT);
            }
            append(tracking.apply(quest));
            quest.description().ifPresent(text -> wrapped(text, MenuSkin.MUTED));
            if (arc.isEmpty() || !quest.isStory()) {
                for (var goal : quest.goals()) {
                    if (quest == primary && goal == primaryGoal) continue;
                    wrapped(Component.literal(goal.done() ? "✓  " : "›  ").append(goal.line()),
                        goal.done() ? MenuSkin.MUTED : MenuSkin.TEXT);
                }
            }
            rewards("quest.monarchslegacy.window.rewards", quest.rewards(), MenuSkin.LIGHT);
            rewards(QUEST + "penalty", quest.penalties(), MenuSkin.WARNING);
            gap();
        }
        append(nativeLines.get(selected, reading.width() - 10, now));
        if (selected == Category.DISTRICT) {
            wrapped(Component.translatable(QUEST + (quests.isEmpty() ? "district_none" : "district_hint")), MenuSkin.MUTED);
        } else if (selected == Category.TRAINING) {
            int streak = QuestViews.streak(client.player);
            if (streak > 0) wrapped(Component.translatable(QUEST + "streak", streak), MenuSkin.LIGHT);
            var history = QuestViews.history(client.player);
            if (!history.isEmpty()) wrapped(Component.translatable(QUEST + "history"), MenuSkin.LIGHT);
            for (var previous : history) {
                wrapped(Component.translatable(QUEST + "past", previous.title(),
                    Component.translatable(previous.outcome().translationKey())),
                    previous.outcome() == QuestRecord.Outcome.FAILED ? MenuSkin.WARNING : MenuSkin.MUTED);
            }
        }
        int visible = Math.max(0, (reading.bottom() - top) / LINE);
        visibleLines = visible;
        maxScroll = Math.max(0, lines.size() - visible);
        page.scroll = Math.clamp(page.scroll, 0, maxScroll);
        for (int i = 0; i < visible && i + page.scroll < lines.size(); i++) {
            draw(g, font, lines.get(i + page.scroll), top + i * LINE, mx, my);
        }
        if (maxScroll > 0 && visible > 0) {
            int track = visible * LINE;
            int thumb = Math.max(5, track * visible / lines.size());
            int y = top + (track - thumb) * page.scroll / maxScroll;
            g.fill(reading.right() - 2, y, reading.right(), y + thumb, MenuSkin.LINE);
        }
    }

    private void draw(GuiGraphics g, Font f, Line line, int y, int mx, int my) {
        if (line.action != null) {
            var rect = new Rect(reading.x(), y, Math.min(reading.width() - 5, f.width(line.text) + 10), LINE);
            boolean hover = rect.contains(mx, my);
            g.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), MenuSkin.SELECTED);
            MenuSkin.outline(g, rect, hover ? MenuSkin.LIGHT : MenuSkin.LINE);
            int index = hits.size();
            hits.add(new Hit(rect, line.action));
            if (index < actionFocus.size()) {
                var control = actionFocus.get(index);
                control.place(rect);
                control.setMessage(line.label());
            }
        }
        g.drawString(f, line.text, reading.x() + (line.action == null ? 0 : 4), y + 1, line.color, false);
    }

    private void wrapped(Component text, int color) {
        for (var line : client.font.split(text, Math.max(1, reading.width() - 8))) lines.add(new Line(line, color, null, Component.empty()));
    }

    private void append(List<QuestLine> nativeRows) {
        for (QuestLine row : nativeRows) {
            if (row.shadowrelease$sequence() != null) {
                lines.add(new Line(row.shadowrelease$sequence(), MenuSkin.MUTED, null, Component.empty()));
            } else if (row.shadowrelease$text() != null) {
                Component text = row.shadowrelease$text().copy();
                if (!row.shadowrelease$right().isEmpty()) text = text.copy().append("  ·  " + row.shadowrelease$right());
                wrapped(text, row.shadowrelease$urgent() ? MenuSkin.WARNING :
                    row.shadowrelease$colour() == 0 ? MenuSkin.LIGHT : MenuSkin.MUTED);
                if (row.shadowrelease$action() != null) {
                    var label = row.shadowrelease$label();
                    boolean gps = label.getContents() instanceof TranslatableContents t
                        && (t.getKey().equals(QUEST + "follow") || t.getKey().equals(QUEST + "following"));
                    if (gps) label = Component.translatable("gui.shadowrelease.system." + (row.shadowrelease$urgent() ? "gps_active" : "gps_follow"));
                    String shown = MenuSkin.fit(client.font, label.getString(), reading.width() - 14);
                    lines.add(new Line(Component.literal(shown).getVisualOrderText(), MenuSkin.TEXT, row.shadowrelease$action(), label));
                }
            } else gap();
        }
    }

    private void rewards(String key, List<Component> rewards, int tint) {
        if (rewards.isEmpty()) return;
        wrapped(Component.translatable(key), tint);
        for (var reward : rewards) wrapped(Component.translatable("quest.monarchslegacy.window.bullet", reward), MenuSkin.TEXT);
    }

    private void gap() { lines.add(new Line(FormattedCharSequence.EMPTY, MenuSkin.TEXT, null, Component.empty())); }

    public boolean wheel(double x, double y, double delta) {
        if (reading == null || !reading.contains(x, y) || maxScroll <= 0) return false;
        scroll(-(int)Math.signum(delta) * 2);
        return true;
    }

    public boolean keyAt(int key, GuiEventListener focused) {
        if (focused != readingFocus && !actionFocus.contains(focused)) return false;
        int delta = ScrollRange.keyDelta(key, visibleLines);
        if (delta == 0) return false;
        scroll(delta);
        return true;
    }

    private void scroll(int delta) {
        var page = pages.get(selected);
        page.scroll = Math.clamp(page.scroll + delta, 0, maxScroll);
        hits.clear();
    }

    private boolean invoke(int index) {
        if (index >= hits.size()) return false;
        var action = hits.get(index).action();
        hits.clear();
        action.run();
        return true;
    }

    public boolean click(double x, double y) {
        for (int i = 0; i < hits.size(); i++) {
            if (hits.get(i).rect.contains(x, y)) return invoke(i);
        }
        return false;
    }

    public enum Category {
        STORY("story"), DISTRICT("district"), DAILY("daily"), TRAINING("training");
        private final String key;
        Category(String key) { this.key = key; }
        Component label() { return Component.translatable(QUEST + "cat." + key); }
        static Category of(QuestCategory category) {
            return switch (category) {
                case STORY -> STORY;
                case DISTRICT -> DISTRICT;
                case DAILY_TASK -> DAILY;
                default -> TRAINING;
            };
        }
    }

    @FunctionalInterface
    public interface NativeLines {
        List<QuestLine> get(Category category, int width, long now);
    }

    private static final class Page {
        private int scroll;
        private Object quest;
        private Control control;
    }

    private static final class CategoryControl extends Control {
        private Component subtitle = Component.empty();

        CategoryControl(Component label, Runnable choose) {
            super(label, choose, false);
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            Rect rect = new Rect(getX(), getY(), getWidth(), getHeight());
            if (selected || isHoveredOrFocused()) {
                g.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), MenuSkin.SELECTED);
                MenuSkin.outline(g, rect, isFocused() ? MenuSkin.TEXT : MenuSkin.LIGHT);
            } else {
                g.fill(rect.x(), rect.bottom() - 1, rect.right(), rect.bottom(), MenuSkin.LINE);
            }
            Font font = Minecraft.getInstance().font;
            g.drawString(font, MenuSkin.fit(font, getMessage().getString(), rect.width() - 12),
                rect.x() + 6, rect.y() + 4, MenuSkin.MUTED, false);
            var lines = font.split(subtitle, rect.width() - 12);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                int y = rect.y() + 14 + i * 10;
                if (i == 1 && lines.size() > 2) {
                    int ellipsis = rect.right() - 6 - font.width("…");
                    g.enableScissor(rect.x() + 6, y, ellipsis, y + 9);
                    try {
                        g.drawString(font, lines.get(i), rect.x() + 6, y, MenuSkin.TEXT, false);
                    } finally {
                        g.disableScissor();
                    }
                    g.drawString(font, "…", ellipsis, y, MenuSkin.LIGHT, false);
                } else g.drawString(font, lines.get(i), rect.x() + 6, y, MenuSkin.TEXT, false);
            }
        }
    }

    private record Line(FormattedCharSequence text, int color, Runnable action, Component label) {}
    private record Hit(Rect rect, Runnable action) {}
}
