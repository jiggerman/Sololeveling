package local.shadowrelease;

import local.shadowrelease.housing.ButlerProtocol;
import local.shadowrelease.housing.CinemaWaterFix;
import local.shadowrelease.inventory.InventorySortPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod("shadowrelease")
public final class ShadowReleaseCommon {
    public ShadowReleaseCommon(IEventBus bus) {
        bus.addListener(ButlerProtocol::register);
        bus.addListener(InventorySortPayload::register);
        NeoForge.EVENT_BUS.addListener(CinemaWaterFix::register);
    }
}
