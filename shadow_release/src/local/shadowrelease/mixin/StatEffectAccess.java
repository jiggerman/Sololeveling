package local.shadowrelease.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "com.monarchslegacy.client.screen.StatEffectText", remap = false)
public interface StatEffectAccess {
    @Invoker("name") static Component name(ResourceLocation attribute) { throw new AssertionError(); }
    @Invoker("amount") static String amount(ResourceLocation attribute, double value) { throw new AssertionError(); }
    @Invoker("number") static String number(double value) { throw new AssertionError(); }
    @Invoker("scaled") static double scaled(ResourceLocation attribute, double value) { throw new AssertionError(); }
}
