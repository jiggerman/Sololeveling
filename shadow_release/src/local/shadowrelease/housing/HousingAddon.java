package local.shadowrelease.housing;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("shadowrelease")
public final class HousingAddon {
    public HousingAddon(IEventBus bus) {
        bus.addListener(ButlerProtocol::register);
    }
}
