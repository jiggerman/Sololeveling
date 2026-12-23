package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.QuestsTab;
import com.monarchslegacy.client.ui.QuestViews;
import com.monarchslegacy.core.quest.arc.StoryArc;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.QuestLine;
import local.shadowrelease.client.systemui.QuestPanel;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = QuestsTab.class, remap = false)
public abstract class QuestsTabMixin implements TabInput {
    @Shadow private static boolean journalOpen;
    @Shadow private static Optional<StoryArc.View> arc(Minecraft client) { throw new AssertionError(); }
    @Shadow private static void gps(QuestViews.Quest quest, List<?> rows) { throw new AssertionError(); }
    @Shadow private static void daily(List<?> rows, long now) { throw new AssertionError(); }
    @Shadow private static void district(List<?> rows, Font font, int width) { throw new AssertionError(); }
    @Shadow private static void journalRows(Font font, int width, List<QuestViews.Chapter> chapters, List<?> rows) { throw new AssertionError(); }
    @Unique private final QuestPanel shadowrelease$quests = new QuestPanel();

    // QuestsTab inherits the default no-op init from SystemTab.
    public void init(int x, int y, int width, int height, Consumer<AbstractWidget> add) {
        if (shadowrelease$quests.isNew()) journalOpen = false;
        shadowrelease$quests.init(new Rect(x, y, width, height), add);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$renderQuests(GuiGraphics g, int x, int y, int w, int h, int mx, int my,
                                            int accent, double fade, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        shadowrelease$quests.render(g, mx, my, () -> arc(client), quest -> {
            List<QuestLine> rows = new ArrayList<>();
            gps(quest, rows);
            return rows;
        }, (category, width, now) -> {
            List<QuestLine> rows = new ArrayList<>();
            switch (category) {
                case STORY -> journalRows(client.font, width, QuestViews.story(client.player), rows);
                case DISTRICT -> district(rows, client.font, width);
                case DAILY -> daily(rows, now);
                case TRAINING -> { }
            }
            return rows;
        });
    }

    @Override public boolean beforeWidgets() { return true; }
    @Override public boolean scrollAt(double x, double y, double delta) {
        return shadowrelease$quests.wheel(x, y, delta);
    }

    @Override public boolean keyAt(int key, GuiEventListener focused) {
        return shadowrelease$quests.keyAt(key, focused);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$questClick(double mx, double my, int button, int x, int y, int w, int h,
                                           CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(button == 0 && shadowrelease$quests.click(mx, my));
    }
}
