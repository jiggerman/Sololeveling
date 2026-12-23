package local.shadowrelease.mixin;

import com.monarchslegacy.core.quest.arc.ArcProgress;
import com.monarchslegacy.core.quest.arc.StoryArc;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ArcProgress.class, remap = false)
public abstract class RaidRuneMixin {
    @Redirect(method = "collected", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Inventory;contains(Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean shadowrelease$raidRune(Inventory inventory, ItemStack expected,
            Player player, StoryArc.Step step) {
        // Engraving adds skill and name components absent from the quest's sample stack.
        if ("ch5_rune".equals(step.id()) && "story_taeshik_raid".equals(step.quest())) {
            return inventory.contains(stack -> !stack.isEmpty() && stack.is(expected.getItem()));
        }
        return inventory.contains(expected);
    }
}
