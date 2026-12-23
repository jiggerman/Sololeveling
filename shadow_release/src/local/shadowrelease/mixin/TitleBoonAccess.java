package local.shadowrelease.mixin;

import java.util.List;
import com.monarchslegacy.core.boon.Boon;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "com.monarchslegacy.client.screen.BoonText", remap = false)
public interface TitleBoonAccess {
    @Invoker("lines") static List<Component> lines(Boon boon) { throw new AssertionError(); }
}
