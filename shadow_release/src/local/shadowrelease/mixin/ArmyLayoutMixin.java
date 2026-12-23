package local.shadowrelease.mixin;

import com.monarchslegacy.client.screen.ArmyTab;
import local.shadowrelease.client.systemui.MenuLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = ArmyTab.class, remap = false)
public abstract class ArmyLayoutMixin {
    @Shadow private int width;

    @ModifyConstant(method = {"renderList", "rowAt"}, constant = @Constant(intValue = 196), require = 3)
    private int shadowrelease$listWidth(int original) {
        return MenuLayout.armyListWidth(width);
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 98))
    private int shadowrelease$listCenter(int original) {
        return MenuLayout.armyListWidth(width) / 2;
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 90), require = 2)
    private int shadowrelease$levelColumn(int original) {
        return MenuLayout.armyLevelX(width);
    }

    @ModifyConstant(method = "renderList", constant = @Constant(intValue = 69))
    private int shadowrelease$nameColumn(int original) {
        return MenuLayout.armyLevelX(width) - 21;
    }

}
