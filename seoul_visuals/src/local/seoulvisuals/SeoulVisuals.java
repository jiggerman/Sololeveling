package local.seoulvisuals;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import static local.seoulvisuals.DetailBlock.Kind.*;

@Mod(SeoulVisuals.ID)
public final class SeoulVisuals {
    public static final String ID = "seoulvisuals";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    static final ModConfigSpec.BooleanValue DECORATE;
    private static final ModConfigSpec CONFIG;

    static final DeferredBlock<DetailBlock> CERAMIC = detail("ceramic_trim", WALL, 0, 0, 14, 16, 16, 16);
    static final DeferredBlock<DetailBlock> RIBBED = detail("ribbed_trim", WALL, 3, 0, 14, 13, 16, 16);
    static final DeferredBlock<DetailBlock> CANOPY = detail("canopy", WALL, 0, 10, 0, 16, 15, 16);
    static final DeferredBlock<DetailBlock> BLADE = detail("blade_sign", WALL, 6, 2, 4, 10, 15, 16);
    static final DeferredBlock<DetailBlock> MENU = detail("cafe_menu", WALL, 2, 2, 13, 14, 15, 16);
    static final DeferredBlock<DetailBlock> ENTRY = detail("entry_light", ENTRY_LIGHT, 0, 5, 12, 16, 11, 16);
    static final DeferredBlock<DetailBlock> BLIND = detail("window_blind", WINDOW_LIGHT, 0, 0, 12, 16, 16, 16);
    static final DeferredBlock<DetailBlock> TACTILE = detail("tactile_tile", FLOOR, 0, 0, 0, 16, 1, 16);
    static final DeferredBlock<DetailBlock> PLANTER = detail("wall_planter", WALL, 1, 1, 7, 15, 13, 16);
    static final DeferredBlock<DetailBlock> INTERCOM = detail("intercom", WALL, 4, 3, 13, 12, 14, 16);
    static final DeferredHolder<SoundEvent, SoundEvent> CITY = sound("city");
    static final DeferredHolder<SoundEvent, SoundEvent> TYRES = sound("tyres");
    static final DeferredHolder<SoundEvent, SoundEvent> TYRES_WET = sound("tyres_wet");
    static final DeferredHolder<SoundEvent, SoundEvent> BUS_STOP = sound("bus_stop");
    static final DeferredHolder<SoundEvent, SoundEvent> CROSSING = sound("crossing");

    static {
        var config = new ModConfigSpec.Builder();
        DECORATE = config.comment("Dress newly generated Seoul NET design 3 chunks").define("decorateNewChunks", true);
        CONFIG = config.build();
        TABS.register("street", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.seoulvisuals.street"))
            .icon(() -> ENTRY.get().asItem().getDefaultInstance())
            .displayItems((parameters, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
            .build());
    }

    public SeoulVisuals(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CONFIG);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(StreetPulse::register);
        NeoForge.EVENT_BUS.addListener(StreetPulse::send);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String id) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ID, id)));
    }

    private static DeferredBlock<DetailBlock> detail(String id, DetailBlock.Kind kind, int x0, int y0, int z0,
                                                      int x1, int y1, int z1) {
        var block = BLOCKS.register(id, () -> new DetailBlock(kind, x0, y0, z0, x1, y1, z1,
            BlockBehaviour.Properties.of().strength(0.7F).noCollission().noOcclusion()
                .lightLevel(state -> state.getValue(DetailBlock.LIT) ? kind.light : 0)));
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }
}
