package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ArmyTab;
import com.monarchslegacy.client.screen.ArmyView;
import com.monarchslegacy.client.ui.SystemButton;
import com.monarchslegacy.client.ui.SystemTheme;
import com.monarchslegacy.core.shadow.ShadowArmy;
import com.monarchslegacy.core.shadow.ShadowProgression;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import com.monarchslegacy.network.payload.ArmyTogglePayload;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import local.shadowrelease.ShadowRelease;
import local.shadowrelease.client.systemui.MenuLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ArmyTab.class, remap = false)
public abstract class ArmyTabMixin {
    @Shadow private SystemButton special;
    @Shadow private SystemButton summonOne;
    @Shadow private SystemButton toggle;
    @Shadow private int left;
    @Shadow private int width;
    @Shadow private UUID lastClicked;
    @Shadow private static int scroll;
    @Shadow private static int squad;
    @Shadow private static String query;
    @Shadow private static Set<String> roles;
    @Shadow private static boolean summonedOnly;
    @Shadow private static ShadowSoldier selectedSoldier() { throw new AssertionError(); }
    @Shadow private static ShadowArmy army() { throw new AssertionError(); }
    @Shadow private static ShadowProgression progression() { throw new AssertionError(); }
    @Shadow private static ArmyView.Filter filter() { throw new AssertionError(); }
    @Shadow private static List<ArmyView.Line> lines(ShadowArmy army, ShadowProgression progression) { throw new AssertionError(); }
    @Shadow private static void send(CustomPacketPayload payload) { throw new AssertionError(); }
    @Shadow private int visibleRows(int height) { throw new AssertionError(); }
    @Shadow private int rowAt(double x, double y, int left, int top, int height, int size) { throw new AssertionError(); }

    @Unique private SystemButton shadowrelease$button;
    @Unique private SystemButton shadowrelease$star;

    @Inject(method = "init", at = @At("TAIL"))
    private void shadowrelease$init(int left, int top, int width, int height,
                                    Consumer<AbstractWidget> add, CallbackInfo ci) {
        shadowrelease$button = null;
        shadowrelease$star = null;
        if (!ShadowRelease.local()) return;
        Font font = Minecraft.getInstance().font;
        String label = "Управление";
        int managementWidth = shadowrelease$managementWidth(font);
        int x = left + width - managementWidth;
        int y = x < toggle.getRight() + 3 ? top + 15 : top;
        add.accept(SystemButton.builder(Component.literal(label),
            button -> ShadowRelease.open(selectedSoldier(), squad, query, roles, summonedOnly))
            .bounds(x, y, managementWidth, 12).primary()
            .tooltip(Tooltip.create(Component.literal("Составы для призыва, избранное и сравнение теней"))).build());

        int right = special.getRight();
        int buttonWidth = 13;
        special.setWidth(special.getWidth() - 2 * (buttonWidth + 2));
        shadowrelease$star = SystemButton.builder(Component.literal("☆"), button -> ShadowRelease.star(selectedSoldier()))
            .bounds(right - 2 * buttonWidth - 2, special.getY(), buttonWidth, special.getHeight()).build();
        shadowrelease$button = SystemButton.builder(Component.literal("×"), button -> ShadowRelease.ask(selectedSoldier()))
            .bounds(right - buttonWidth, special.getY(), buttonWidth, special.getHeight()).danger().build();
        add.accept(shadowrelease$star);
        add.accept(shadowrelease$button);
        shadowrelease$updateButtons();
    }

    @Unique
    private static int shadowrelease$managementWidth(Font font) {
        return font.width("Управление") + 8;
    }

    @ModifyArg(method = "init", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/ui/SystemTextField;<init>(Lnet/minecraft/client/gui/Font;IIIILnet/minecraft/network/chat/Component;)V",
        ordinal = 0), index = 3)
    private int shadowrelease$searchWidth(int original) {
        if (!ShadowRelease.local()) return original;
        int reserved = shadowrelease$managementWidth(Minecraft.getInstance().font) + 3;
        return left + width - reserved < toggle.getRight() ? Math.max(12, original - reserved) : original;
    }

    @ModifyVariable(method = "renderHeadcount", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int shadowrelease$leaveRoomForManagement(int width) {
        if (!ShadowRelease.local()) return width;
        int button = shadowrelease$managementWidth(Minecraft.getInstance().font);
        return left + width - button >= toggle.getRight() + 3 ? width - button - 5 : width;
    }

    @Inject(method = "sync", at = @At("TAIL"))
    private void shadowrelease$sync(CallbackInfo ci) {
        if (shadowrelease$button != null) shadowrelease$updateButtons();
    }

    @Unique
    private void shadowrelease$updateButtons() {
        ShadowRelease.refresh();
        ShadowSoldier soldier = selectedSoldier();
        boolean starred = soldier != null && ShadowRelease.starred(soldier.id());
        boolean ready = ShadowRelease.available();
        shadowrelease$button.visible = shadowrelease$star.visible = summonOne.visible;
        shadowrelease$button.active = ready && soldier != null && !starred;
        shadowrelease$star.active = ready && soldier != null;
        shadowrelease$star.setMessage(Component.literal(starred ? "★" : "☆"));
        shadowrelease$star.setVariant(starred ? SystemTheme.Variant.PRIMARY : SystemTheme.Variant.NORMAL);
        shadowrelease$star.setTooltip(Tooltip.create(Component.literal(!ready ? ShadowRelease.dataStatus() :
            starred ? "Снять звезду" : "В избранное · защита от удаления и приоритет призыва")));
        shadowrelease$button.setTooltip(Tooltip.create(Component.literal(!ready ? ShadowRelease.dataStatus() :
            starred ? "Сначала сними звезду" : "Удалить выбранную тень из армии навсегда")));
        toggle.setTooltip(Tooltip.create(Component.literal(squad == 0 ?
            "Ручной призыв всей армии. Активный состав применяется клавишей призыва." :
            "Ручной призыв или отзыв этого отряда. Лимит общий для всех отрядов.")));
    }

    @Redirect(method = "lambda$init$3(Lcom/monarchslegacy/client/ui/SystemButton;)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/client/screen/ArmyTab;send(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private static void shadowrelease$manualToggle(CustomPacketPayload payload) {
        if (ShadowRelease.local() && payload instanceof ArmyTogglePayload command) {
            ShadowRelease.toggle(false, command.squad());
        } else {
            send(payload);
        }
    }

    @ModifyArg(method = "renderList", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/ArmyTab;line(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIID)V",
        ordinal = 0), index = 5)
    private int shadowrelease$nameWidth(int original) {
        return ShadowRelease.local() ? original - 10 : original;
    }

    @Inject(method = "renderList", at = @At("RETURN"))
    private void shadowrelease$rowStars(GuiGraphics graphics, Font font, ShadowArmy army, ShadowProgression progression,
            List<ArmyView.Line> lines, int left, int top, int height, int mouseX, int mouseY, int accent, double fade,
            CallbackInfoReturnable<ArmyView.Line> cir) {
        if (!ShadowRelease.local()) return;
        int end = Math.min(lines.size(), scroll + visibleRows(height));
        for (int i = scroll; i < end; i++) {
            int y = top + 33 + (i - scroll) * 11;
            boolean favorite = ShadowRelease.starred(lines.get(i).id());
            int color = favorite ? 0xFFFFCF68 : 0xFF8895AC;
            graphics.drawString(font, favorite ? "★" : "☆", shadowrelease$starX() + 2, y + 1, SystemTheme.fade(color, fade), false);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$rowStarClick(double x, double y, int button, int left, int top, int width, int height,
            CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 || !ShadowRelease.local() || x < shadowrelease$starX() || x >= shadowrelease$starX() + 12) return;
        ShadowArmy current = army();
        if (current == null || current.isEmpty()) return;
        var rows = ArmyView.apply(lines(current, progression()), filter());
        int index = rowAt(x, y, left, top, height, rows.size());
        if (index >= 0) {
            current.find(rows.get(index).id()).ifPresent(ShadowRelease::star);
            lastClicked = null;
            cir.setReturnValue(true);
        }
    }

    @Unique
    private int shadowrelease$starX() {
        return left + MenuLayout.armyLevelX(width) - 14;
    }

    @Inject(method = "renderRowTooltip", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$starTooltip(GuiGraphics graphics, Font font, ArmyView.Line line, int x, int y,
            CallbackInfo ci) {
        if (!ShadowRelease.local() || x < shadowrelease$starX() || x >= shadowrelease$starX() + 12) return;
        String text = !ShadowRelease.available() ? ShadowRelease.dataStatus() :
            ShadowRelease.starred(line.id()) ? "Снять звезду" : "В избранное";
        graphics.renderTooltip(font, Component.literal(text), x, y);
        ci.cancel();
    }
}

