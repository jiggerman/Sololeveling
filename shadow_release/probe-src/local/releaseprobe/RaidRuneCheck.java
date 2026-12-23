package local.releaseprobe;

import com.monarchslegacy.core.quest.arc.StoryArc;
import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class RaidRuneCheck {
    public static void run(Class<?> arc) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var match = Arrays.stream(arc.getDeclaredMethods())
            .filter(m -> m.getName().contains("$raidRune") && m.getParameterCount() == 4)
            .findFirst().orElseThrow();
        match.setAccessible(true);
        var step = StoryArc.step("ch5_rune").orElseThrow();
        if (!step.items().contains("monarchslegacy:rune_stone")) throw new AssertionError("Unexpected rune step");
        // Stand in for the unregistered mod item with two stacks of the same vanilla item.
        var inventory = new Inventory(null);
        var sample = new ItemStack(Items.STONE);
        var engraved = sample.copy();
        engraved.set(DataComponents.ITEM_NAME, Component.literal("Скрытность"));
        inventory.offhand.set(0, engraved);
        if (inventory.contains(sample) || !(boolean) match.invoke(null, inventory, sample, null, step)
                || (boolean) match.invoke(null, inventory, new ItemStack(Items.DIRT), null, step)
                || (boolean) match.invoke(null, inventory, sample, null, StoryArc.step("ch5_woo").orElseThrow())
                || engraved.getCount() != 1) throw new AssertionError("Rune matching");
        inventory.offhand.set(0, ItemStack.EMPTY);
        if ((boolean) match.invoke(null, inventory, sample, null, step)) throw new AssertionError("Empty inventory");
        System.out.println("SHADOWRELEASE_RUNE_PASS");
    }
}
