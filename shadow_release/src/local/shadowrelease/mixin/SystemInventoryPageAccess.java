package local.shadowrelease.mixin;

import com.monarchslegacy.core.shop.SystemInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.monarchslegacy.core.shop.SystemInventoryMenu$PageContainer", remap = false)
public interface SystemInventoryPageAccess {
    @Accessor("storage")
    SystemInventory shadowrelease$storage();
}
