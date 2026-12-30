package local.shadowrelease.mixin;

import com.monarchslegacy.core.shop.SystemInventoryMenu;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SystemInventoryMenu.class, remap = false)
public interface SystemInventoryMenuAccess {
    @Accessor("page")
    Container shadowrelease$page();

    @Accessor("data")
    ContainerData shadowrelease$data();
}
