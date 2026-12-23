package local.shadowrelease.client.systemui;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import local.shadowrelease.client.systemui.MenuLayout.Rect;

public final class MenuSkin {
    public static final int TEXT = 0xffeaf8ff;
    public static final int MUTED = 0xffaccae2;
    public static final int LIGHT = 0xff80deff;
    public static final int LINE = 0xff3973a0;
    public static final int WARNING = 0xffffcb80;
    public static final int SELECTED = 0xee0c456e;

    public static void frame(GuiGraphics graphics, MenuLayout layout, Font font, Component title) {
        Rect frame = layout.frame();
        graphics.fillGradient(frame.x(), frame.y(), frame.right(), frame.bottom(), 0xf009294b, 0xf006182f);
        outline(graphics, frame, LIGHT);
        outline(graphics, new Rect(frame.x() + 3, frame.y() + 3, frame.width() - 6, frame.height() - 6), LINE);
        for (int x : new int[] {frame.x(), frame.right() - 1}) {
            for (int y : new int[] {frame.y(), frame.bottom() - 1}) {
                int dx = x == frame.x() ? 1 : -1;
                int dy = y == frame.y() ? 1 : -1;
                graphics.hLine(Math.min(x, x + 23 * dx), Math.max(x, x + 23 * dx), y, TEXT);
                graphics.vLine(x, Math.min(y, y + 20 * dy), Math.max(y, y + 20 * dy), TEXT);
            }
        }
        Rect heading = layout.heading();
        graphics.fill(heading.x(), heading.y(), heading.right(), heading.bottom(), 0x500d4f79);
        outline(graphics, heading, LIGHT);
        String upper = title.getString().toUpperCase(Locale.ROOT);
        String spaced = String.join(" ", upper.split(""));
        int scale = heading.height() >= 26 && font.width(spaced) * 2 <= heading.width() - 8 ? 2 : 1;
        String label = fit(font, spaced, (heading.width() - 6) / scale);
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(heading.x() + (heading.width() - font.width(label) * scale) / 2,
                heading.y() + (heading.height() - font.lineHeight * scale) / 2, 0);
            pose.scale(scale, scale, 1);
            graphics.drawString(font, label, 0, 0, TEXT, false);
        } finally {
            pose.popPose();
        }
        Rect nav = layout.navigation();
        graphics.fill(nav.x(), nav.y() - 1, nav.right(), nav.y(), LINE);
    }

    public static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return width < font.width("…") ? "" : font.plainSubstrByWidth(text, width - font.width("…")) + "…";
    }

    public static void outline(GuiGraphics graphics, Rect rect, int color) {
        if (rect.width() > 0 && rect.height() > 0) {
            graphics.renderOutline(rect.x(), rect.y(), rect.width(), rect.height(), color);
        }
    }

    public static void scrollbar(GuiGraphics graphics, Rect viewport, int top, int visible, int total) {
        if (visible <= 0 || total <= visible || viewport.height() < 5) return;
        int h = Math.max(4, viewport.height() * visible / total);
        int y = viewport.y() + (viewport.height() - h) * top / (total - visible);
        graphics.fill(viewport.right() - 2, viewport.y(), viewport.right() - 1, viewport.bottom(), LINE);
        graphics.fill(viewport.right() - 2, y, viewport.right() - 1, y + h, LIGHT);
    }

    /** A keyboard focus stop for a region that draws its own contents. */
    public static final class FocusRegion extends Control {
        public FocusRegion(Component message, Runnable action) { super(message, action, true); }

        @Override protected void renderWidget(GuiGraphics graphics, int mx, int my, float tick) {
            if (isFocused()) outline(graphics, new Rect(getX(), getY(), getWidth(), getHeight()), LIGHT);
        }
    }

    public static class Control extends AbstractButton {
        private final Runnable action;
        private final boolean navigation;
        public boolean selected;

        public Control(Component message, Runnable action, boolean navigation) {
            super(0, 0, 0, 0, message);
            this.action = action;
            this.navigation = navigation;
        }

        public void place(Rect rect) {
            setPosition(rect.x(), rect.y());
            setWidth(rect.width());
            setHeight(rect.height());
            visible = rect.width() > 0 && rect.height() > 0;
        }

        @Override public void onPress() { action.run(); }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mx, int my, float tick) {
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), width = getWidth(), height = getHeight();
            if (!navigation) graphics.fill(x, y, x + width, y + height, selected ? SELECTED : 0x90205176);
            int color = active ? (selected || isHoveredOrFocused() ? LIGHT : TEXT) : MUTED;
            if (isFocused() || isHovered() || !navigation) {
                outline(graphics, new Rect(x, y, width, height), isFocused() ? TEXT : active && isHovered() ? LIGHT : LINE);
            }
            String label = fit(font, getMessage().getString(), width - 2);
            int left = x + (width - font.width(label)) / 2;
            graphics.drawString(font, label, left, y + (height - 8) / 2, color, false);
            if (navigation && selected) {
                graphics.fill(left, y + height - 2, left + font.width(label), y + height - 1, LIGHT);
            }
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
