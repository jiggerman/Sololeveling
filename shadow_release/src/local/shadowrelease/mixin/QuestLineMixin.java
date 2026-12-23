package local.shadowrelease.mixin;

import local.shadowrelease.client.systemui.QuestLine;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.monarchslegacy.client.screen.QuestsTab$Row", remap = false)
public interface QuestLineMixin extends QuestLine {
    @Override @Accessor("text") Component shadowrelease$text();
    @Override @Accessor("sequence") FormattedCharSequence shadowrelease$sequence();
    @Override @Accessor("right") String shadowrelease$right();
    @Override @Accessor("colour") int shadowrelease$colour();
    @Override @Accessor("label") Component shadowrelease$label();
    @Override @Accessor("action") Runnable shadowrelease$action();
    @Override @Accessor("urgent") boolean shadowrelease$urgent();
}
