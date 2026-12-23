package local.shadowrelease.mixin;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.SkillCard.Group;
import com.monarchslegacy.client.screen.SkillsTab;
import com.monarchslegacy.client.screen.SystemTab;
import com.monarchslegacy.core.progression.HunterPower;
import com.monarchslegacy.core.progression.PlayerProgression;
import com.monarchslegacy.core.skill.SkillDefinition;
import com.monarchslegacy.core.skill.SkillLoadout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import local.shadowrelease.client.systemui.MenuLayout.Rect;
import local.shadowrelease.client.systemui.MenuSkin;
import local.shadowrelease.client.systemui.SkillsPanel;
import local.shadowrelease.client.systemui.TabInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SkillsTab.class, remap = false)
public abstract class SkillsTabMixin implements TabInput {
    @Shadow private List<Reference<SkillDefinition>> all;
    @Shadow private List<Group> groups;
    @Shadow private ResourceKey<SkillDefinition> selected;
    @Shadow private long listSignature;
    @Shadow private void refresh(Minecraft client) { throw new AssertionError(); }
    @Shadow private List<?> header(Minecraft client, ResourceKey<SkillDefinition> key, SkillDefinition skill,
        SkillLoadout loadout, PlayerProgression progression, RegistryAccess access, int level) { throw new AssertionError(); }
    @Shadow private List<?> body(Minecraft client, ResourceKey<SkillDefinition> key, SkillDefinition base, SkillDefinition skill,
        SkillLoadout loadout, PlayerProgression progression, RegistryAccess access, int level, int mastery, boolean unlocked) {
        throw new AssertionError();
    }

    @Unique private final SkillsPanel shadowrelease$skills = new SkillsPanel();
    @Unique private Rect shadowrelease$bounds;
    @Unique private Registry<SkillDefinition> shadowrelease$registry;
    @Unique private java.util.Set<ResourceKey<SkillDefinition>> shadowrelease$unlocked = java.util.Set.of();
    @Unique private ResourceKey<SkillDefinition> shadowrelease$passiveAction;

    @Inject(method = "init", at = @At("RETURN"))
    private void shadowrelease$skillsInit(int x, int y, int w, int h, Consumer<AbstractWidget> add, CallbackInfo ci) {
        shadowrelease$bounds = new Rect(x, y, w, h);
        shadowrelease$skills.init(shadowrelease$bounds, add, this::shadowrelease$equipFromKey, this::shadowrelease$togglePassive);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$renderSkills(GuiGraphics g, int x, int y, int w, int h, int mx, int my,
                                             int accent, double openness, CallbackInfo ci) {
        ci.cancel();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        var registry = client.level.registryAccess().registryOrThrow(com.monarchslegacy.core.SGRegistries.SKILL);
        var unlocked = SGAttachments.skillLoadout(client.player).unlocked();
        if (registry != shadowrelease$registry || !shadowrelease$unlocked.equals(unlocked)) {
            listSignature = -1;
            shadowrelease$registry = registry;
            shadowrelease$unlocked = java.util.Set.copyOf(unlocked);
        }
        refresh(client);
        shadowrelease$skills.render(g, mx, my, all, groups, this::shadowrelease$skillDetails);
    }

    @Unique
    private List<Component> shadowrelease$skillDetails(Reference<SkillDefinition> holder) {
        Minecraft client = Minecraft.getInstance();
        var loadout = SGAttachments.skillLoadout(client.player);
        var progression = SGAttachments.progression(client.player);
        var access = client.player.registryAccess();
        int level = HunterPower.effectiveLevel(progression, access);
        var key = holder.key();
        int mastery = loadout.masteryLevel(key);
        var skill = holder.value().at(mastery);
        var lines = new ArrayList<Component>();
        var head = header(client, key, skill, loadout, progression, access, level);
        for (Object item : head) {
            var line = (SkillCardLineAccess)item;
            var text = line.shadowrelease$text();
            // The stock card's "ready" covers static requirements, not cooldown, mana or aim.
            if (text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents trans
                    && trans.getKey().equals("screen.monarchslegacy.skills.ready")) continue;
            lines.add(text.copy().withColor(line.shadowrelease$colour() & 0xffffff));
        }
        lines.add(SkillsPanel.label(loadout.isUnlocked(key) ? "unlocked" : "locked")
            .withColor((loadout.isUnlocked(key) ? MenuSkin.MUTED : MenuSkin.WARNING) & 0xffffff));
        for (Object item : body(client, key, holder.value(), skill, loadout, progression, access, level, mastery, loadout.isUnlocked(key))) {
            var line = (SkillCardLineAccess)item;
            lines.add(line.shadowrelease$text().copy().withColor(line.shadowrelease$colour() & 0xffffff));
        }
        return lines;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void shadowrelease$beginSkillClick(double mx, double my, int button, int x, int y, int w, int h,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 && button != 1) {
            cir.setReturnValue(false);
            return;
        }
        selected = shadowrelease$skills.assignable();
        if (button == 0 && shadowrelease$passiveAction == null && shadowrelease$skills.slotAt(mx, my) < 0) {
            shadowrelease$skills.previewAt(mx, my);
        }
    }

    @Redirect(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/SkillsTab;slotAt(DDIIII)I"))
    private int shadowrelease$slotAt(SkillsTab self, double x, double y, int left, int top, int w, int h) {
        return shadowrelease$skills.slotAt(x, y);
    }

    @Redirect(method = "mouseClicked", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/client/screen/SkillsTab;cellAt(DDIII)I"))
    private int shadowrelease$passiveAt(SkillsTab self, double x, double y, int left, int top, int h) {
        if (shadowrelease$passiveAction == null) return -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).key().equals(shadowrelease$passiveAction) && all.get(i).value().isPassive()) return i;
        }
        return -1;
    }

    @Unique private void shadowrelease$equipFromKey(int slot, int button) {
        var target = shadowrelease$skills.slot(slot);
        shadowrelease$stockClick(target.x() + 1, target.y() + 1, button);
    }

    @Unique private void shadowrelease$togglePassive(ResourceKey<SkillDefinition> key) {
        shadowrelease$passiveAction = key;
        try {
            shadowrelease$stockClick(-1, -1, 0);
        } finally {
            shadowrelease$passiveAction = null;
        }
    }

    @Unique private void shadowrelease$stockClick(double mx, double my, int button) {
        Rect bounds = shadowrelease$bounds;
        ((SystemTab)(Object)this).mouseClicked(mx, my, button, bounds.x(), bounds.y(), bounds.width(), bounds.height());
    }

    @Override public boolean beforeWidgets() { return true; }
    @Override public boolean scrollAt(double x, double y, double delta) { return shadowrelease$skills.scrollAt(x, y, delta); }
    @Override public boolean keyAt(int key, GuiEventListener focused) { return shadowrelease$skills.keyAt(key, focused); }
    @Override public boolean dismiss(GuiEventListener focused) { return shadowrelease$skills.dismiss(focused); }
}
