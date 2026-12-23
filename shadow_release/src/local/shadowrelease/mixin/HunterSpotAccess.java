package local.shadowrelease.mixin;

import com.monarchslegacy.core.hunter.HunterSkillTree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.monarchslegacy.client.screen.HunterTreeTab$Spot", remap = false)
public interface HunterSpotAccess {
    @Accessor("node") HunterSkillTree.Node shadowrelease$node();
    @Accessor("x") int shadowrelease$x();
    @Accessor("y") int shadowrelease$y();
}
