package local.shadowfixture;

import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceShowroom;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceWorks;
import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.entity.SGEntities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** A live synthetic world. Class loading probes do not exercise these paths. */
final class HousingFixture {
    private static final List<String> TYPES = List.of("studio", "officetel", "apartment", "hanok",
        "villa", "penthouse", "tower");

    private final Minecraft client = Minecraft.getInstance();
    private final boolean restart = Boolean.getBoolean("shadowrelease.fixture.housing.restart");
    private final boolean baseline = Boolean.getBoolean("shadowrelease.fixture.housing.baseline");
    private boolean started;
    private int age;
    private int type;
    private int stage;
    private CompletableFuture<Void> pending;
    private BlockPos origin;
    private Map<BlockPos, BlockState> showroom;
    private Map<BlockPos, BlockState> owned;
    private ResourceLocation extension;
    private boolean legacySeeded;

    void tick(ClientTickEvent.Post event) {
        if (!Files.isRegularFile(Path.of("shadow-test-profile"))) return;
        if (restart && client.screen instanceof BackupConfirmScreen warning
            && warning.getTitle().getContents() instanceof TranslatableContents title
            && title.getKey().equals("selectWorld.backupQuestion.experimental")) {
            warning.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getContents() instanceof TranslatableContents key
                    && key.getKey().equals("selectWorld.backupJoinSkipButton"))
                .findFirst().orElseThrow().onPress();
        }
        if (!restart && !started && client.screen instanceof TitleScreen title) {
            started = true;
            client.options.pauseOnLostFocus = false;
            client.options.hideGui = true;
            flat(client, title, "HousingTest");
        }

        if (client.player == null || client.getSingleplayerServer() == null) return;
        if (pending != null && !pending.isDone()) return;
        if (pending != null) pending.join();
        if (++age < (stage == 0 ? 45 : 27)) return;
        age = 0;
        if (type == TYPES.size()) {
            System.out.println("SHADOW_HOUSING_WORLD_PASS " + (restart ? "restart" : baseline ? "baseline" : "addon"));
            client.stop();
            return;
        }

        var server = client.getSingleplayerServer();
        UUID owner = client.player.getUUID();
        String kind = TYPES.get(type);
        int phase = stage;
        if (!restart && (stage == 1 || stage == 2)) client.setScreen(null);
        if (!restart && stage == 1) capture(kind + "-facade");
        if (!restart && stage == 2) capture(kind + "-interior");
        if (++stage == (restart ? 3 : 7)) {
            stage = 0;
            type++;
        }
        pending = server.submit(() -> {
            var player = server.getPlayerList().getPlayer(owner);
            if (restart) reloaded(player, kind, phase);
            else run(player, kind, phase);
        });
    }

    static void flat(Minecraft client, TitleScreen title, String name) {
        client.createWorldOpenFlows().createFreshLevel(name,
                new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(120L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                    .getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, ResourceLocation.withDefaultNamespace("flat")))
                    .createWorldDimensions(), title);
    }

    private void run(ServerPlayer player, String kind, int phase) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("monarchslegacy", kind);
        ResidenceTier tier = HousingService.tier(player.registryAccess(), id).orElseThrow();
        BlockPos door = tier.door().orElseThrow();
        var data = ResidenceData.get(player.getServer());
        switch (phase) {
            case 0 -> {
                purchaseOption(player, 4, id);
                require(ResidenceShowroom.touring(player), "showroom " + kind);
                origin = ResidenceShowroom.arrival(player).orElseThrow().south(3).subtract(door);
                if (baseline) compareOriginal(player, kind, origin, "showroom-immediate");
                else showroom = controls(player, tier);
                if (kind.equals("tower")) {
                    camera(player, origin.offset(door.getX() + 10, 23, door.getZ() + 17), 151, 0);
                } else camera(player, origin.offset(door.getX() + 8, 7, door.getZ() + 6), 139, 15);
            }
            case 1 -> camera(player, origin.offset(door.getX(), 1, door.getZ() - 3), 174, 2);
            case 2 -> {
                if (baseline) compareOriginal(player, kind, origin, "showroom-settled");
                ResidenceShowroom.end(player);
                var account = WonService.account(player);
                account.set(700_000_000);
                purchaseOption(player, 0, id);
                require(account.balance() < 700_000_000 && data.home(player.getUUID()).orElseThrow().tier().equals(id),
                    "purchase " + kind);
                purchaseOption(player, 5, ResidenceButler.SERVICE);
                var home = data.home(player.getUUID()).orElseThrow();
                require(ResidenceButler.hired(home), "hire " + kind);
                require(HousingService.enter(player), "first entry " + kind);
                home = data.home(player.getUUID()).orElseThrow();
                origin = HousingRules.centre(home.slot()).offset(home.placed().orElseThrow().origin());
                if (baseline) compareOriginal(player, kind, origin, "owned-immediate");
                else {
                    owned = controls(player, tier);
                    require(owned.equals(showroom), "showroom and first entry controls differ: " + kind
                        + " " + differences(showroom, owned));
                    HousingRouteCheck.verify(player.serverLevel(), origin, tier);
                }
            }
            case 3 -> {
                if (baseline) compareOriginal(player, kind, origin, "owned-settled");
                require(!HousingService.key(player).isEmpty(), "key " + kind);
                require(HousingService.leave(player), "leave " + kind);
                if (!baseline) {
                    purchaseOption(player, 2, ResourceLocation.fromNamespaceAndPath("monarchslegacy", "radius"));
                    require(data.home(player.getUUID()).orElseThrow().level("radius") == 1, "plot growth " + kind);
                }
            }
            case 4 -> {
                if (!baseline) {
                    var home = data.home(player.getUUID()).orElseThrow();
                    var plot = HousingService.plot(player.registryAccess(), home).orElseThrow();
                    for (var candidate : HousingService.extensions(player.registryAccess()).entrySet()) {
                        if (HousingRules.extensionRefusal(true, false, plot, java.util.Optional.of(tier),
                                candidate.getValue()).isPresent()) continue;
                        purchaseOption(player, 3, candidate.getKey());
                        if (data.home(player.getUUID()).orElseThrow().hasExtension(candidate.getKey())) {
                            extension = candidate.getKey();
                            break;
                        }
                    }
                    require(extension != null, "extension purchase " + kind);
                }
                require(HousingService.enter(player), "reentry " + kind);
            }
            case 5 -> {
                if (baseline) compareOriginal(player, kind, origin, "owned-reentered");
                else {
                    var live = controls(player, tier);
                    require(live.equals(owned), "controls changed on reentry or extension " + kind + " " + differences(owned, live));
                    var home = data.home(player.getUUID()).orElseThrow();
                    require(butlers(player, home).size() == 1, "butler count " + kind);
                    var site = home.site(extension).orElseThrow();
                    HousingRouteCheck.verifyExtension(player.serverLevel(), home, extension);
                    System.out.println("SHADOW_HOUSING_CONTROLS " + kind + " " + live.size() + " extension=" + extension
                        + " at " + site.x() + "," + site.z());
                    extension = null;
                    player.getPersistentData().putInt("shadow_housing_check_" + kind, stableHash(live));
                    if (kind.equals("studio")) {
                        seedLegacyEdits(player, home, data, site);
                        player.getPersistentData().putIntArray("shadow_housing_legacy_site", new int[] {site.x(), site.z()});
                    }
                }
                require(HousingService.leave(player), "leave after reentry " + kind);
            }
            case 6 -> {
                Map<UUID, ResidenceData.Home> homes = new HashMap<>(data.state().homes());
                ResidenceData.Home home = homes.remove(player.getUUID());
                if (!kind.equals("tower")) {
                    var level = player.getServer().getLevel(com.monarchslegacy.core.gate.SGDimensions.RESIDENCE);
                    level.getEntitiesOfClass(HunterEntity.class, new AABB(HousingService.arrival(home)).inflate(12),
                        ResidenceButler::isButler).forEach(HunterEntity::discard);
                }
                homes.put(UUID.nameUUIDFromBytes(kind.getBytes(java.nio.charset.StandardCharsets.UTF_8)), home);
                data.restore(new ResidenceData.State(homes, data.state().next(), data.state().visits()));
                data.setDirty();
            }
            default -> throw new AssertionError(phase);
        }
    }

    private static void purchaseOption(ServerPlayer player, int option, ResourceLocation id) {
        var npc = (HunterEntity)SGEntities.HUNTER.get().create(player.level());
        require(npc != null, "fixture agent");
        npc.setNoAi(true);
        npc.moveTo(player.getX() + 2, player.getY(), player.getZ());
        player.serverLevel().addFreshEntity(npc);
        try {
            HousingService.open(player, npc);
            HousingService.order(player, option, id, true);
        } finally {
            npc.discard();
        }
    }

    private Map<BlockPos, BlockState> controls(ServerPlayer player, ResidenceTier tier) {
        var result = new HashMap<BlockPos, BlockState>();
        var size = tier.size().orElseThrow();
        var door = tier.door().orElseThrow();
        for (BlockPos index : BlockPos.betweenClosed(BlockPos.ZERO, size.offset(-1,-1,-1))) {
            BlockState state = player.serverLevel().getBlockState(origin.offset(index));
            var name = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (name.getNamespace().equals("monarchslegacy") || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.BedBlock || state.is(Blocks.LANTERN)
                || state.is(Blocks.SMOOTH_STONE) && index.getY() > 0 || index.equals(door) || index.equals(door.below())) {
                if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) {
                    state = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false);
                }
                result.put(index.immutable(), state);
            }
        }
        require(result.keySet().stream().anyMatch(pos -> ResidenceWorks.leaves(result.get(pos))), "exit door");
        require(result.values().stream().anyMatch(s -> s.is(com.monarchslegacy.block.SGBlocks.DELIVERY_CHEST.get())),
            "delivery chest");
        return result;
    }

    private static List<String> differences(Map<BlockPos, BlockState> before, Map<BlockPos, BlockState> after) {
        var keys = new java.util.HashSet<>(before.keySet());
        keys.addAll(after.keySet());
        return keys.stream().filter(p -> before.get(p) != after.get(p)).sorted().limit(10)
            .map(p -> p.toShortString() + " " + before.get(p) + " -> " + after.get(p)).toList();
    }

    private static List<HunterEntity> butlers(ServerPlayer player, ResidenceData.Home home) {
        return player.serverLevel().getEntitiesOfClass(HunterEntity.class, new AABB(HousingService.arrival(home)).inflate(12),
            ResidenceButler::isButler);
    }

    private void seedLegacyEdits(ServerPlayer player, ResidenceData.Home home, ResidenceData data,
                                 ResidenceData.Site site) {
        if (legacySeeded) return;
        legacySeeded = true;
        var level = player.serverLevel();
        var wall = origin.offset(8, 2, 20);
        var chest = origin.offset(11, 1, 18);
        var marker = HousingRules.centre(home.slot()).offset(site.x() + 3, 2, site.z() + 3);
        level.setBlockAndUpdate(wall, Blocks.EMERALD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(marker, Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(9, 1, 4), Blocks.AIR.defaultBlockState());
        ((ChestBlockEntity)level.getBlockEntity(chest)).setItem(3, new ItemStack(Items.DIAMOND, 5));
        var legacy = home.placed().orElseThrow();
        var oldId = legacy.building().withPath(path -> "residence/v7/studio");
        data.put(player.getUUID(), home.withLayout(7).withPlaced(java.util.Optional.of(
            new ResidenceData.Placed(oldId, legacy.origin(), legacy.exit()))));
    }

    private static int stableHash(Map<BlockPos, BlockState> states) {
        int hash = 1;
        for (var pos : states.keySet().stream().sorted().toList()) {
            hash = hash * 31 + pos.hashCode();
            hash = hash * 31 + states.get(pos).toString().hashCode();
        }
        return hash;
    }

    private void reloaded(ServerPlayer player, String kind, int phase) {
        var data = ResidenceData.get(player.server);
        UUID stored = UUID.nameUUIDFromBytes(kind.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var tier = HousingService.tier(player.registryAccess(),
            ResourceLocation.fromNamespaceAndPath("monarchslegacy", kind)).orElseThrow();
        if (phase == 0) {
            var state = data.state();
            var homes = new HashMap<>(state.homes());
            var home = homes.remove(stored);
            require(home != null, "persisted home " + kind);
            homes.put(player.getUUID(), home);
            data.restore(new ResidenceData.State(homes, state.next(), state.visits()));
            require(HousingService.enter(player), "restart entry " + kind);
            return;
        }
        var home = data.home(player.getUUID()).orElseThrow();
        origin = HousingRules.centre(home.slot()).offset(home.placed().orElseThrow().origin());
        if (phase == 1) {
            require(butlers(player, home).size() == 1, "restart butler count " + kind);
            if (kind.equals("studio")) {
                var level = player.serverLevel();
                require(level.getBlockState(origin.offset(8, 2, 20)).is(Blocks.EMERALD_BLOCK), "legacy wall");
                require(level.getBlockState(origin.offset(9, 1, 4)).isAir(), "intentional hole");
                var chest = (ChestBlockEntity)level.getBlockEntity(origin.offset(11, 1, 18));
                require(chest != null && chest.getItem(3).is(Items.DIAMOND) && chest.getItem(3).getCount() == 5,
                    "legacy container contents");
                var site = player.getPersistentData().getIntArray("shadow_housing_legacy_site");
                require(level.getBlockState(HousingRules.centre(home.slot()).offset(site[0] + 3, 2, site[1] + 3))
                    .is(Blocks.GOLD_BLOCK), "legacy extension");
            } else {
                require(stableHash(controls(player, tier)) == player.getPersistentData().getInt("shadow_housing_check_" + kind),
                    "restart exact controls " + kind);
            }
            HousingRouteCheck.verify(player.serverLevel(), origin, tier);
            for (var id : home.sites().keySet()) HousingRouteCheck.verifyExtension(player.serverLevel(), home, id);
            System.out.println("SHADOW_HOUSING_RESTART " + kind);
        } else {
            butlers(player, home).forEach(HunterEntity::discard);
            require(HousingService.leave(player), "restart exit " + kind);
            var state = data.state();
            var homes = new HashMap<>(state.homes());
            homes.put(stored, homes.remove(player.getUUID()));
            data.restore(new ResidenceData.State(homes, state.next(), state.visits()));
        }
    }

    private void capture(String name) {
        String file = (baseline ? "before-" : "after-") + name + ".png";
        Screenshot.grab(client.gameDirectory, file, client.getMainRenderTarget(),
            result -> System.out.println("SHADOW_HOUSING_FRAME " + result.getString()));
    }

    private static void camera(ServerPlayer player, BlockPos position, float yaw, float pitch) {
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(player.serverLevel(), position.getX() + 0.5, position.getY(), position.getZ() + 0.5,
            yaw, pitch);
    }

    private static void compareOriginal(ServerPlayer player, String kind, BlockPos origin, String phase) {
        String resource = "/data/monarchslegacy/structure/residence/" + kind + ".nbt";
        int unknown = 0, changed = 0;
        List<String> controls = new ArrayList<>();
        try (var in = ResidenceTier.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException(resource);
            CompoundTag nbt = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            var palette = nbt.getList("palette", 10);
            var states = new ArrayList<BlockState>();
            for (int i = 0; i < palette.size(); i++) {
                states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i)));
            }
            var blocks = nbt.getList("blocks", 10);
            for (int i = 0; i < blocks.size(); i++) {
                var block = blocks.getCompound(i);
                var pos = block.getList("pos", 3);
                var local = new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
                int index = block.getInt("state");
                var raw = palette.getCompound(index);
                var actual = player.serverLevel().getBlockState(origin.offset(local));
                boolean missingId = !BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(raw.getString("Name")));
                if (missingId) unknown++;
                if (actual != states.get(index)) changed++;
                if ((missingId || actual != states.get(index)) && controls.size() < 12) {
                    controls.add(local.toShortString() + " " + raw + " => " + actual);
                }
            }
        } catch (Exception error) {
            throw new IllegalStateException("Reading baseline " + kind, error);
        }
        System.out.printf("SHADOW_HOUSING_BASE %s %s unknown=%d changed=%d %s%n", kind, phase, unknown, changed, controls);
    }

    private static void require(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }
}
