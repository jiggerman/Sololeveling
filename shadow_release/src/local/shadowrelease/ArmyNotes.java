package local.shadowrelease;

import com.monarchslegacy.client.ui.SystemButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

final class ArmyNotes extends Screen {
    private final Screen parent;
    private final List<String> content;
    private final String primary;
    private final Runnable apply;
    private final String secondary;
    private final Runnable alternate;
    private List<FormattedCharSequence> lines;
    private int scroll;

    ArmyNotes(Screen parent, String title, List<String> content, String primary, Runnable apply) {
        this(parent, title, content, primary, apply, null, null);
    }

    ArmyNotes(Screen parent, String title, List<String> content, String primary, Runnable apply,
              String secondary, Runnable alternate) {
        super(Component.literal(title));
        this.parent = parent;
        this.content = List.copyOf(content);
        this.primary = primary;
        this.apply = apply;
        this.secondary = secondary;
        this.alternate = alternate;
    }

    @Override
    protected void init() {
        lines = content.stream().flatMap(line -> font.split(Component.literal(line), width - 32).stream()).toList();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        addRenderableWidget(SystemButton.builder(Component.literal("Назад"), button -> onClose())
            .bounds(12, height - 22, 65, 15).build());
        if (secondary != null) {
            addRenderableWidget(SystemButton.builder(Component.literal(secondary), button -> respond(alternate))
                .bounds(width - 186, height - 22, 82, 15).danger().build());
        }
        if (primary != null) {
            addRenderableWidget(SystemButton.builder(Component.literal(primary), button -> respond(apply))
                .bounds(width - 100, height - 22, 88, 15).primary().build());
        }
    }

    private void respond(Runnable action) {
        onClose();
        action.run();
    }

    private int capacity() {
        return Math.max(1, (height - 53) / 12);
    }

    private int maxScroll() {
        return Math.max(0, lines.size() - capacity());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int x, int y, float partialTick) {
        // The panel draws its own backdrop before the widgets.
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float tick) {
        graphics.fill(0, 0, width, height, 0xfc0b1120);
        graphics.drawString(font, title, 12, 9, 0xffffce72, false);
        int count = Math.min(lines.size(), scroll + capacity());
        for (int i = scroll; i < count; i++) {
            graphics.drawString(font, lines.get(i), 12, 26 + 12 * (i - scroll), 0xffe6ecfb, false);
        }
        if (maxScroll() > 0) {
            int height = capacity() * 12;
            int size = Math.max(6, height * capacity() / lines.size());
            int top = 26 + (height - size) * scroll / maxScroll();
            graphics.fill(width - 14, top, width - 12, top + size, 0xff7aceff);
        }
        super.render(graphics, x, y, tick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll = Mth.clamp(scroll - 3 * (int) Math.signum(vertical), 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}

