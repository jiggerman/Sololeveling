package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ArmyTab;
import com.monarchslegacy.core.shadow.ShadowProgression;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ArmyTab.class, remap = false)
public interface ArmyStats {
    @Invoker("progression")
    static ShadowProgression shadowrelease$progression() { throw new AssertionError(); }

    @Invoker("health")
    static long shadowrelease$health(ShadowProgression progression, ShadowSoldier soldier) { throw new AssertionError(); }

    @Invoker("attack")
    static double shadowrelease$attack(ShadowProgression progression, ShadowSoldier soldier) { throw new AssertionError(); }
}

