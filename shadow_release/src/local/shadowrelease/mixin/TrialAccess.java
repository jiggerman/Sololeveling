package local.shadowrelease.mixin;

import com.monarchslegacy.core.dungeon.trial.TrialMachine;
import java.util.Map;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.monarchslegacy.core.dungeon.trial.TrialDirector$Trial", remap = false)
public interface TrialAccess {
    @Accessor("machine") TrialMachine shadowrelease$machine();
    @Accessor("owner") UUID shadowrelease$owner();
    @Accessor("kinds") Map<UUID, TrialMachine.Kind> shadowrelease$kinds();
}
