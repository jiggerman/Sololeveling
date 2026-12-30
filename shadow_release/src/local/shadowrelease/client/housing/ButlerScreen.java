package local.shadowrelease.client.housing;

import com.monarchslegacy.core.economy.Won;
import com.monarchslegacy.core.housing.ResidenceButler;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.housing.ButlerPricing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import static local.shadowrelease.housing.ButlerProtocol.*;
import static local.shadowrelease.housing.ButlerService.text;

public final class ButlerScreen extends Screen {
    private static final int ROW_HEIGHT = 36;
    private static final int MARGIN = 9;
    private View view;
    private int[] selected;
    private int top;
    private boolean waiting;
    private boolean review;
    private boolean card;

    private ButlerScreen(View view) {
        super(text("title"));
        update(view);
    }

    public static void receive(View view) {
        Minecraft game = Minecraft.getInstance();
        if (view.opening()) game.setScreen(new ButlerScreen(view));
        else if (game.screen instanceof ButlerScreen screen && screen.view.session().equals(view.session())
            && view.revision() > screen.view.revision()) {
            screen.update(view);
            screen.rebuildWidgets();
        }
    }

    private void update(View next) {
        view = next;
        selected = new int[next.rows().size()];
        top = 0;
        waiting = false;
        review = receipt();
        if (receipt()) {
            for (int i = 0; i < selected.length; i++) selected[i] = next.rows().get(i).item().getCount();
        }
        card = false;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics graphics, int x, int y, float tick) {
        // The panel supplies its own backdrop. Screen.render runs after the panel text.
    }

    @Override public void removed() {
        if (minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new Request(view.session(), view.revision(), Action.CLOSE, List.of(), false, 0));
        }
    }

    @Override public void onClose() {
        if (review && !receipt() && !waiting) {
            review = false;
            top = 0;
            rebuildWidgets();
        } else super.onClose();
    }

    private Rect frame() {
        int w = Math.min(width - 12, 510);
        int h = Math.min(height - 12, 300);
        return new Rect((width - w) / 2, (height - h) / 2, w, h);
    }

    private Rect list() {
        Rect frame = frame();
        int y = frame.y() + (view.page() == Page.SALE ? 67 : 57);
        return new Rect(frame.x() + MARGIN, y, frame.width() - 2 * MARGIN, Math.max(0, frame.bottom() - y - 66));
    }

    private boolean sale() { return view.page() == Page.SALE; }
    private boolean receipt() { return view.result() == Result.SOLD; }

    private long gross() {
        long sum = 0;
        for (int i = 0; i < selected.length; i++) sum += selected[i] * view.rows().get(i).unitPrice();
        return sum;
    }

    private long total() { return sale() ? ButlerPricing.payout(gross()) : gross(); }
    private long funds() { return card ? view.balance() : view.cash(); }

    private String money(long amount) {
        Locale locale = minecraft.getLanguageManager().getSelected().equals("ru_ru")
            ? Locale.forLanguageTag("ru-RU") : Locale.US;
        return NumberFormat.getIntegerInstance(locale).format(amount) + " ₩";
    }

    private void request(Action action) {
        if (waiting) return;
        waiting = true;
        var choices = new ArrayList<Selection>();
        if (action == Action.CONFIRM) {
            for (int i = 0; i < selected.length; i++) {
                if (selected[i] > 0) choices.add(new Selection(i, selected[i]));
            }
        }
        PacketDistributor.sendToServer(new Request(view.session(), view.revision(), action, choices, card, total()));
        rebuildWidgets();
    }

    private void button(Component label, int x, int y, int w, int h, boolean active, Runnable run) {
        var button = new MenuSkin.Control(label, run, false);
        button.place(new Rect(x, y, w, h));
        button.active = active && !waiting;
        addRenderableWidget(button);
    }

    @Override protected void init() {
        Rect frame = frame();
        int x = frame.x() + MARGIN;
        int y = frame.y();
        int w = frame.width() - 2 * MARGIN;
        if (view.page() == Page.HOME) {
            int col = (w - 5) / 2;
            button(text("repair"), x, y + 56, col, 21, true, () -> request(Action.REPAIR));
            button(text("sale"), x + col + 5, y + 56, col, 21, true, () -> request(Action.SALE));
            button(text("tidy"), x, y + 82, col, 21, true, () -> request(Action.TIDY));
            button(text("meal"), x + col + 5, y + 82, col, 21, view.meal(), () -> request(Action.MEAL));
            button(text("close"), x, frame.bottom() - 27, w, 19, true, this::onClose);
            return;
        }
        if (view.page() == Page.UNAVAILABLE) {
            button(text("close"), x, frame.bottom() - 27, w, 19, true, this::onClose);
            return;
        }
        if (!review) {
            if (sale()) {
                button(text("refresh"), x, y + 39, 94, 18, true, () -> request(Action.SALE));
                button(text("clear"), x + 99, y + 39, 90, 18, true, () -> selectAll(false));
            } else {
                int col = w / 3;
                button(text("all"), x, y + 34, col - 4, 17, true, () -> selectAll(true));
                button(text("clear"), x + col, y + 34, col - 4, 17, true, () -> selectAll(false));
                button(text(card ? "card" : "cash"), x + 2 * col, y + 34, col, 17, view.card(), () -> {
                    card = !card;
                    rebuildWidgets();
                });
            }
        }

        Rect list = list();
        List<Integer> rows = visibleRows();
        top = Math.min(top, Math.max(0, rows.size() - capacity()));
        for (int line = 0; line < capacity() && top + line < rows.size() && !review; line++) {
            int index = rows.get(top + line);
            int rowY = list.y() + line * ROW_HEIGHT + 4;
            int end = list.right() - 6;
            if (sale()) {
                button(Component.literal("−"), end - 90, rowY, 17, 18, selected[index] > 0,
                    () -> select(index, Math.max(0, selected[index] - 1)));
                button(Component.literal("+"), end - 45, rowY, 17, 18, selected[index] < max(index),
                    () -> select(index, Math.min(max(index), selected[index] + 1)));
                button(text("stack"), end - 25, rowY, 25, 18, true,
                    () -> select(index, selected[index] == max(index) ? 0 : max(index)));
            } else {
                button(Component.literal(selected[index] == 0 ? "□" : "✓"),
                    end - 23, rowY, 23, 18, true, () -> select(index, 1 - selected[index]));
            }
        }
        int footer = frame.bottom() - 28;
        button(text("back"), x, footer, 57, 19, true, () -> {
            if (review && !receipt()) onClose();
            else request(Action.HOME);
        });
        if (receipt()) {
            button(text("refresh"), x + 63, footer, w - 63, 19, true, () -> request(Action.SALE));
            return;
        }
        boolean payable = total() > 0 && (sale() ? !noRoom() : validRepair());
        Component buy = sale() ? text("sell_for", money(total())) : text("repair_for", money(total()));
        button(buy, x + 63, footer, w - 63, 19, payable, () -> {
            if (review) request(Action.CONFIRM);
            else {
                review = true;
                top = 0;
                rebuildWidgets();
            }
        });
    }

    private boolean validRepair() { return total() % Won.UNIT == 0 && total() <= funds(); }
    private boolean noRoom() { return total() > viewRoom(); }
    private long viewRoom() { return Won.MAX_BALANCE - view.balance(); }

    private int max(int i) { return sale() ? view.rows().get(i).item().getCount() : 1; }

    private void select(int index, int quantity) {
        selected[index] = quantity;
        rebuildWidgets();
    }

    private void selectAll(boolean value) {
        for (int i = 0; i < selected.length; i++) selected[i] = value ? max(i) : 0;
        rebuildWidgets();
    }

    private List<Integer> visibleRows() {
        var rows = new ArrayList<Integer>();
        for (int i = 0; i < selected.length; i++) {
            if (!review || selected[i] > 0) rows.add(i);
        }
        return rows;
    }

    private int capacity() { return list().height() / ROW_HEIGHT; }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        Rect area = list();
        if ((view.page() == Page.REPAIR || sale()) && area.contains(x, y) && dy != 0) {
            top = Math.clamp(top + (dy < 0 ? 1 : -1), 0, Math.max(0, visibleRows().size() - capacity()));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        Rect frame = frame();
        int x = frame.x() + MARGIN;
        int y = frame.y();
        int w = frame.width() - 2 * MARGIN;
        g.fill(0, 0, width, height, 0x88040b15);
        g.fillGradient(frame.x(), y, frame.right(), frame.bottom(), 0xff0c3152, 0xff071830);
        MenuSkin.outline(g, frame, MenuSkin.LIGHT);
        String titleKey = receipt() ? "receipt" : review ? "review" : view.page() == Page.HOME || view.page() == Page.UNAVAILABLE
            ? "title" : sale() ? "sale" : "repair";
        line(g, text(titleKey), x, y + 8, w, MenuSkin.LIGHT);
        g.hLine(x, x + w, y + 20, MenuSkin.LINE);

        ItemStackTooltip hovered = null;
        boolean rules = false;
        switch (view.page()) {
            case UNAVAILABLE -> line(g, text("unavailable"), x, y + 29, w, MenuSkin.WARNING);
            case HOME -> {
                line(g, Component.translatable(view.home()), x, y + 26, w, MenuSkin.TEXT);
                line(g, text("funds", money(view.cash()), money(view.balance())), x, y + 39, w, MenuSkin.MUTED);
                if (!view.meal()) line(g, text("result.meal_done"), x, y + 109, w, MenuSkin.MUTED);
                showResult(g, x, y + 123, w);
            }
            case REPAIR, SALE -> {
                if (receipt()) {
                    line(g, text("sale_destination"), x, y + 29, w, MenuSkin.MUTED);
                } else if (sale()) {
                    String key = view.loaded() == view.total() ? "coverage" : "coverage_partial";
                    line(g, text(key, view.loaded(), view.total(), view.containers()), x, y + 25, w,
                        key.equals("coverage") ? MenuSkin.MUTED : MenuSkin.WARNING);
                    if (!review) {
                        line(g, text("sale_source"), x, y + 59, w, MenuSkin.MUTED);
                        rules = my >= y + 57 && my < y + 67 && mx >= x && mx < x + w;
                    } else line(g, text("sale_destination"), x, y + 40, w, MenuSkin.MUTED);
                } else if (review) {
                    line(g, text(card ? "card" : "cash"), x, y + 29, w, MenuSkin.MUTED);
                } else {
                    line(g, text("repair_rate", money(ButlerPricing.REPAIR_RATE)), x, y + 23, w, MenuSkin.MUTED);
                }
                hovered = drawRows(g, mx, my);
                summary(g, x, w, frame.bottom() - 62);
            }
        }
        super.render(g, mx, my, tick);
        if (rules) g.renderComponentTooltip(font, rules(), mx, my);
        if (hovered != null) g.renderTooltip(font, view.rows().get(hovered.row).item(), mx, my);
    }

    private List<Component> rules() {
        var rules = new ArrayList<Component>();
        rules.add(text("sale_rules"));
        rules.add(text("sale_excluded", view.excluded()));
        if (view.truncated()) rules.add(text("coverage_limited"));
        ResidenceButler.JUNK.entrySet().stream()
            .sorted(java.util.Comparator.comparing(entry -> entry.getKey().getDescriptionId()))
            .forEach(entry -> rules.add(text("eligible_price", entry.getKey().getDescription(), money(entry.getValue()))));
        return rules;
    }

    private void summary(GuiGraphics g, int x, int w, int y) {
        if (sale()) {
            long after = ButlerPricing.afterCommission(gross());
            line(g, text("sale_math", money(gross()), money(gross() - after), money(after - total())), x, y, w, MenuSkin.MUTED);
            line(g, text("sale_balance", money(view.balance())), x, y + 11, w, MenuSkin.TEXT);
        } else {
            line(g, text("available", money(funds()), money(Math.max(0, funds() - total()))), x, y, w, MenuSkin.TEXT);
        }
        if (!showResult(g, x, y + 22, w) && !waiting && gross() > 0) {
            String key = sale() ? total() == 0 ? "zero" : noRoom() ? "room" : null
                : total() % Won.UNIT != 0 ? "denomination" : total() > funds() ? "funds" : null;
            if (key != null) line(g, text("result." + key), x, y + 22, w, MenuSkin.WARNING);
        }
    }

    private boolean showResult(GuiGraphics g, int x, int y, int w) {
        if (waiting) {
            line(g, text("waiting"), x, y, w, MenuSkin.MUTED);
            return true;
        }
        if (view.result() == Result.NONE) return false;
        Object receipt = view.result() == Result.SORTED ? view.receipt() : money(view.receipt());
        line(g, text("result." + view.result().name().toLowerCase(Locale.ROOT), receipt, money(view.balance())),
            x, y, w, MenuSkin.LIGHT);
        return true;
    }

    private record ItemStackTooltip(int row) {}

    private ItemStackTooltip drawRows(GuiGraphics g, int mx, int my) {
        Rect area = list();
        List<Integer> rows = visibleRows();
        if (rows.isEmpty()) line(g, text(sale() ? "empty_sale" : "empty_repair"), area.x(),
            area.y() + 4, area.width(), MenuSkin.MUTED);
        ItemStackTooltip hovered = null;
        for (int i = 0; i < capacity() && top + i < rows.size(); i++) {
            int index = rows.get(top + i);
            Row row = view.rows().get(index);
            int y = area.y() + i * ROW_HEIGHT;
            int x = area.x(), end = area.right();
            int rightSpace = review ? 83 : sale() ? 102 : 33;
            g.fill(x, y, end - 4, y + ROW_HEIGHT - 2, selected[index] > 0 ? MenuSkin.SELECTED : 0x60205176);
            g.renderItem(row.item(), x + 3, y + 5);
            line(g, row.item().getHoverName(), x + 24, y + 3, end - x - 24 - rightSpace, MenuSkin.TEXT);
            Component source = sale() ? text("source_slot", row.position().toShortString(), row.slot() + 1, row.item().getCount()) : text("durability", slot(row.slot()),
                row.item().getMaxDamage() - row.item().getDamageValue(), row.item().getMaxDamage(), money(row.unitPrice()),
                row.item().isEnchanted() ? " ✦" : "");
            line(g, source, x + 24, y + 15, end - x - 24 - rightSpace, MenuSkin.MUTED);
            if (sale()) {
                line(g, text("line_price", money(row.unitPrice()), money(selected[index] * row.unitPrice())),
                    x + 24, y + 25, end - x - 24 - rightSpace, MenuSkin.MUTED);
            }
            if (review) {
                line(g, text(receipt() ? "sold_quantity" : "quantity", selected[index]), end - 79, y + 4, 74, MenuSkin.LIGHT);
            } else if (sale()) {
                line(g, Component.literal(Integer.toString(selected[index])), end - 74, y + 9, 22, MenuSkin.TEXT);
            }
            if (mx >= x && mx < end - rightSpace && my >= y && my < y + ROW_HEIGHT - 2) hovered = new ItemStackTooltip(index);
        }
        MenuSkin.scrollbar(g, area, top, capacity(), rows.size());
        return hovered;
    }

    private static Component slot(int slot) {
        return slot < 9 ? text("slot.hotbar", slot + 1) : slot < 36 ? text("slot.inventory", slot - 8)
            : text("slot." + slot);
    }

    private void line(GuiGraphics g, Component component, int x, int y, int width, int color) {
        g.drawString(font, MenuSkin.fit(font, component.getString(), width), x, y, color, false);
    }
}
