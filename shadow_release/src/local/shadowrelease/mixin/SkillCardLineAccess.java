package local.shadowrelease.mixin;

import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.monarchslegacy.client.screen.SkillsTab$CardLine", remap = false)
public interface SkillCardLineAccess {
    @Accessor("text") Component shadowrelease$text();
    @Accessor("colour") int shadowrelease$colour();
}
