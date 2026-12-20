package local.shadowrelease.mixin;

import com.monarchslegacy.core.shadow.ArmyOrders;
import com.monarchslegacy.core.shadow.ShadowArmyService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ShadowArmyService.class, remap = false)
public interface ArmyOrdersAccess {
    @Accessor("ORDERS")
    static ArmyOrders shadowrelease$orders() { throw new AssertionError(); }
}

