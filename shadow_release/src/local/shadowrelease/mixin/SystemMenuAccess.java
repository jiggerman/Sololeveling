package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.SystemMenuScreen;
import com.monarchslegacy.client.screen.SystemTab;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SystemMenuScreen.class, remap = false)
public interface SystemMenuAccess {
    @Accessor("tabs") List<SystemTab> shadowrelease$tabs();
}
