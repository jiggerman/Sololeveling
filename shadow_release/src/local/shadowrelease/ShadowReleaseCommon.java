package local.shadowrelease;

import local.shadowrelease.housing.ButlerProtocol;
import local.shadowrelease.inventory.InventorySortPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("shadowrelease")
public final class ShadowReleaseCommon {
    public ShadowReleaseCommon(IEventBus bus) {
        bus.addListener(ButlerProtocol::register);
        bus.addListener(InventorySortPayload::register);
    }
}
