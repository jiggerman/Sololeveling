package local.seoulfacades;

import com.mojang.logging.LogUtils;
import com.monarchslegacy.worldgen.city.seoul.SeoulEra;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;

@Mod(SeoulFacades.ID)
public final class SeoulFacades {
    public static final String ID = "seoulfacades";
    static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation KOREA = ResourceLocation.parse("monarchslegacy:korea");
    private static final int FACADES_VERSION = 1;
    private static final int PAVING_VERSION = 2;
    private static final int OUTDOOR_VERSION = 3;
    private static final String DATA_NAME = "seoulfacades_rules";
    private static final Map<ServerLevel, Integer> ENABLED = new ConcurrentHashMap<>();
    private final ModConfigSpec.BooleanValue enableForNewWorld;
    private final ModConfigSpec.BooleanValue paveNewWorld;

    public SeoulFacades(IEventBus modBus, ModContainer container) {
        PavingBlocks.BLOCKS.register(modBus);
        var config = new ModConfigSpec.Builder();
        enableForNewWorld = config.comment("Облицовка при создании мира Сеул. Версия правил сохраняется в мире.")
            .define("facadesForNewWorlds", true);
        paveNewWorld = config.comment("Новое покрытие улиц, дворов и площадей при создании мира с облицовкой.")
            .define("pavingForNewWorlds", true);
        container.registerConfig(ModConfig.Type.COMMON, config.build());
        NeoForge.EVENT_BUS.addListener(this::onLoad);
        NeoForge.EVENT_BUS.addListener(this::onUnload);
    }

    private void onLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || !isSeoul(level.getChunkSource().getGenerator()) || SeoulEra.of(level) != SeoulEra.Era.NET) return;
        var storage = level.getDataStorage();
        var rules = storage.get(WorldRules.FACTORY, DATA_NAME);
        boolean initialized = level.getServer().getWorldData().overworldData().isInitialized();
        if (rules == null && !initialized && enableForNewWorld.get()) {
            rules = new WorldRules(paveNewWorld.get() ? OUTDOOR_VERSION : FACADES_VERSION);
            rules.setDirty();
            storage.set(DATA_NAME, rules);
            storage.save();
        }
        LOGGER.info("SOL-03: seed={}, initialized={}, rules={}", level.getSeed(), initialized,
            rules == null ? 0 : rules.version);
        if (rules != null && (rules.version == FACADES_VERSION || pavingEnabled(rules.version))) {
            FacadePalette.validate();
            if (pavingEnabled(rules.version)) StreetPaving.validate();
            ENABLED.put(level, rules.version);
        }
    }

    private void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ENABLED.remove(level);
    }

    static int rulesVersion(ServerLevel level) {
        return ENABLED.getOrDefault(level, 0);
    }

    static boolean pavingEnabled(int version) {
        return version == PAVING_VERSION || outdoorEnabled(version);
    }

    static boolean outdoorEnabled(int version) {
        return version == OUTDOOR_VERSION;
    }

    private static boolean isSeoul(ChunkGenerator generator) {
        return generator instanceof NoiseBasedChunkGenerator noise
            && noise.generatorSettings().unwrapKey().filter(key -> key.location().equals(KOREA)).isPresent();
    }

    private static final class WorldRules extends SavedData {
        static final Factory<WorldRules> FACTORY = new Factory<>(() -> new WorldRules(0),
            (tag, registries) -> new WorldRules(tag.getInt("version")));
        final int version;

        private WorldRules(int version) {
            this.version = version;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("version", version);
            return tag;
        }
    }
}
