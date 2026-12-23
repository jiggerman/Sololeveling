package local.shadowrelease.client.systemui;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public interface QuestLine {
    Component shadowrelease$text();
    FormattedCharSequence shadowrelease$sequence();
    String shadowrelease$right();
    int shadowrelease$colour();
    Component shadowrelease$label();
    Runnable shadowrelease$action();
    boolean shadowrelease$urgent();
}
