package local.shadowfixture;

import com.monarchslegacy.client.screen.HousingScreen;
import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceBuildings;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceExtension;
import com.monarchslegacy.core.housing.ResidenceGrowth;
import com.monarchslegacy.core.housing.ResidenceLayout;
import com.monarchslegacy.core.housing.ResidenceShowroom;
import com.monarchslegacy.core.housing.ResidenceTier;
import com.monarchslegacy.core.housing.ResidenceWorks;
import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.entity.SGEntities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import local.shadowrelease.housing.CinemaAnnexes;
import local.shadowrelease.housing.CinemaEstates;
import local.shadowrelease.housing.CinemaFronts;
import local.shadowrelease.housing.CinemaWaterFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class CinemaCatalogFixture {
    private static final BlockPos GARDEN_PICKLE = new BlockPos(23, 6, 7);
    private static final ResourceLocation RADIUS = ResourceLocation.parse("monarchslegacy:radius");
    private static final List<ResourceLocation> ANNEX_PROGRESSION =
        List.of("vegetable", "library", "garage", "garden", "pool", "dojo", "koi_pond").stream()
            .map(key -> ResourceLocation.fromNamespaceAndPath("monarchslegacy", key)).toList();
    private static final Map<String, BlockPos> MAIN_ENTRANCES = Map.of(
        "hongdae", new BlockPos(11, 1, 21),
        "seongsu", new BlockPos(16, 3, 12),
        "yeouido", new BlockPos(15, 1, 19),
        "yeonnam", new BlockPos(18, 1, 23),
        "hangang", new BlockPos(16, 2, 18),
        "cinema_tower", new BlockPos(19, 1, 23),
        "bukchon", new BlockPos(37, 4, 54)
    );
    private final Minecraft client=Minecraft.getInstance();
    private final Map<UUID,ResidenceData.Home> retained=new HashMap<>();
    private final StringBuilder route=new StringBuilder();
    private CompletableFuture<Void> pending;
    private boolean start;
    private int age;
    private BlockPos waterSource;
    private BlockPos waterSpill;
    private ResourceLocation expectedAnnex;
    private ResidenceData.Site expectedSite;
    private int lot;
    private int phase = -1;
    private int previewIndex;
    private boolean done;
    private int previousX=Integer.MIN_VALUE;
    private ItemStack previousKey=ItemStack.EMPTY;

    void tick(ClientTickEvent.Post event) {
        if (!Files.isRegularFile(Path.of("shadow-test-profile"))) return;
        if (!start && client.screen instanceof TitleScreen title) {
            start=true;
            client.options.pauseOnLostFocus=false;
            client.createWorldOpenFlows().createFreshLevel("Сеул — недвижимость Cinema",
                new LevelSettings("Сеул — недвижимость Cinema",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    new GameRules(),WorldDataConfiguration.DEFAULT),
                new WorldOptions(170079L,true,false),
                registry->registry.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(ResourceKey.create(
                    Registries.WORLD_PRESET,ResourceLocation.parse("monarchslegacy:seoul"))).createWorldDimensions(),title);
        }
        if (client.player==null || client.getSingleplayerServer()==null) return;
        if (pending!=null) {
            if (!pending.isDone()) return;
            try { pending.join(); }
            catch (RuntimeException error) {
                error.printStackTrace();
                System.out.println("CINEMA_ESTATE_FAIL "+error);
                done=true;
                return;
            }
            pending=null;
        }
        if (done) return;
        boolean bukchon = lot == CinemaEstates.ORDER.size() - 1;
        int wait = bukchon && phase == 6 ? 100 : 16;
        if (++age < wait) return;
        age=0;
        var server=client.getSingleplayerServer();
        var uuid=client.player.getUUID();
        if (phase == -1) {
            phase = 0;
            pending = server.submit(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                withAgent(player, agent -> HousingService.open(player, agent));
            });
            return;
        }
        if (lot == 0 && phase == 0 && previewIndex < CinemaEstates.ORDER.size()) {
            if (!checkCataloguePreview(client.screen, previewIndex++)) done = true;
            return;
        }
        if (phase == 3 && !checkAnnexScreen(client.screen)) {
            done = true;
            return;
        }
        if (lot==CinemaEstates.ORDER.size()) {
            done=true;
            pending=server.submit(()-> {
                var player = server.getPlayerList().getPlayer(uuid);
                verifyExistingPlotUpgrade(player);
                require(HousingService.enter(player), "open completed tour at Bukchon");
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                var home = HousingService.home(player).orElseThrow();
                final BlockPos arrival = HousingService.arrival(home);
                player.teleportTo(player.serverLevel(), arrival.getX() + 0.5, arrival.getY() + 48, arrival.getZ() + 12, 180, 50);
                server.saveEverything(false,true,true);
                try {
                    Files.writeString(Path.of("cinema-addresses.tsv"),route);
                    Files.writeString(Path.of("cinema-estate-ready"),"Seven live residence paths passed.\n");
                } catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
                System.out.println("CINEMA_ESTATE_PASS");
            });
            return;
        }
        int current=lot;
        int step=phase;
        if (++phase == (bukchon ? 7 : 5)) {phase=0;lot++;}
        pending=server.submit(()->visit(server.getPlayerList().getPlayer(uuid),current,step));
    }

    private static boolean checkCataloguePreview(net.minecraft.client.gui.screens.Screen screen, int index) {
        try {
            require(screen instanceof HousingScreen, "agency catalogue is open before purchase");
            int left = (screen.width - 360) / 2;
            int top = (screen.height - 236) / 2;
            if (index >= 6) screen.mouseScrolled(left + 16, top + 60, 0, -1);
            screen.mouseClicked(left + 16, top + 60 + Math.min(5, index) * 22, 0);
            var selected = HousingScreen.class.getDeclaredField("selected");
            selected.setAccessible(true);
            var expected = CinemaEstates.id(CinemaEstates.ORDER.get(index));
            require(expected.equals(selected.get(screen)), "selected catalogue lot " + expected);
            int x = left + 205, y = top + 83;
            require(screen.mouseClicked(x, y, 0), "preview accepts a click for " + expected);
            require(screen.mouseDragged(x + 24, y, 0, 24, 0), "preview accepts dragging for " + expected);
            screen.mouseReleased(x + 24, y, 0);
            require(screen.mouseScrolled(x, y, 0, 1), "preview accepts scrolling for " + expected);
            System.out.println("CINEMA_CATALOGUE_PREVIEW " + expected);
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            error.printStackTrace();
            System.out.println("CINEMA_ESTATE_FAIL " + error);
            return false;
        }
    }

    private void visit(ServerPlayer player,int index,int step) {
        var id=CinemaEstates.id(CinemaEstates.ORDER.get(index));
        var access=player.registryAccess();
        var tier=HousingService.tier(access,id).orElseThrow();
        boolean bukchon = id.getPath().equals("bukchon");
        var allowed = ANNEX_PROGRESSION.get(index);
        switch(step) {
            case 0 -> {
                if (index==0) {
                    require(CinemaEstates.active(access),"all catalog tiers must load");
                    require(HousingService.tiers(access).keySet().stream().map(ResourceLocation::getPath)
                        .toList().equals(CinemaEstates.ORDER),"ordered catalog");
                    require(HousingService.tier(access,ResourceLocation.parse("monarchslegacy:villa")).isPresent(),
                        "legacy registry entry retained");
                }
                require(ResidenceShowroom.start(player,tier),"showroom "+id);
            }
            case 1 -> {
                require(ResidenceShowroom.touring(player),"live showroom "+id);
                var arrival=ResidenceShowroom.arrival(player).orElseThrow();
                require(player.serverLevel().getBlockState(arrival).getCollisionShape(player.serverLevel(),arrival).isEmpty(),
                    "showroom path "+id+" "+arrival);
                var base = arrival.south(3).subtract(tier.door().orElseThrow());
                verifyFront(player.serverLevel(), id, tier, base, arrival);
                if (bukchon) verifyBukchonWater(player, base);
                ResidenceShowroom.end(player);
                WonService.account(player).set(2000000000L);
                purchase(player,0,id);
                var home=HousingService.home(player).orElseThrow(()->new IllegalStateException("purchase did not grant "+id));
                require(home.tier().equals(id),"purchase "+id);
                require(!CinemaEstates.wrongLot(player,HousingService.key(player)),"owner's issued lot key");
                if (!previousKey.isEmpty()) require(CinemaEstates.wrongLot(player,previousKey),"foreign lot key refused "+id);
                previousKey=HousingService.key(player);
                require(HousingService.enter(player),"first entry "+id);
            }
            case 2 -> {
                var home=HousingService.home(player).orElseThrow();
                var plot=HousingService.plot(access,home).orElseThrow();
                var annexes = offers(player, home, tier);
                require(annexes.keySet().equals(Set.copyOf(ANNEX_PROGRESSION.subList(0, index + 1))),
                    "current and earlier annexes are offered for " + id);
                var fit = annexes.get(allowed);
                var foot = CinemaAnnexes.installed(access, home).orElseThrow();
                for (int x = foot.minX(); x <= foot.maxX(); x++) for (int z = foot.minZ(); z <= foot.maxZ(); z++)
                    require(!fit.covers(x, z), "extension overlaps " + id);
                BlockPos centre=HousingRules.centre(home.slot());
                var base = centre.offset(home.placed().orElseThrow().origin());
                var raw = CinemaFronts.originalTier(access, id).orElseThrow();
                require(plot.radius() == tier.radius() && plot.radius() < raw.radius(), "compact initial plot for " + id);
                verifyFront(player.serverLevel(), id, tier, base, HousingService.arrival(home));
                verifySoil(player.serverLevel(), centre.offset(tier.radius() - 3, 0, tier.radius() - 4));
                boolean needsRoom = !HousingRules.fits(plot, fit);
                System.out.println("CINEMA_LOT_LAYOUT " + id + " radius=" + plot.radius()
                    + " annex=" + allowed + " needsRadius=" + fit.requiredRadius());
                if (bukchon) {
                    verifyBukchonWater(player, base);
                    require(CinemaWaterFix.repairOwnedBukchon(player) == 0, "new Bukchon needs no water repair");
                }
                if(previousX!=Integer.MIN_VALUE) require(centre.getX()-previousX>=1024,"lot spacing");
                previousX=centre.getX();
                var exit=HousingService.exit(home);
                require(!player.serverLevel().getBlockState(exit).isAir(),"placed exit "+id);
                var upgrades=CinemaEstates.upgrades(tier,HousingService.upgrades(access));
                int max=upgrades.get("radius").levels().getLast().value();
                require(2*max<1024 && upgrades.get("radius").levels().getFirst().value()>plot.radius(),"space for growth");
                require(HousingService.leave(player),"leave "+id);
                long balance = WonService.account(player).balance();
                if (needsRoom) {
                    purchase(player, 3, allowed);
                    require(WonService.account(player).balance() == balance
                        && !HousingService.home(player).orElseThrow().hasExtension(allowed), "locked annex charges nothing");
                }
                if (index==0 || needsRoom) {
                    purchase(player, 2, RADIUS);
                    var expanded=HousingService.plot(access,HousingService.home(player).orElseThrow()).orElseThrow();
                    require(expanded.radius()==plot.radius()+16 && HousingRules.fits(expanded, fit),
                        "first expansion provides space for " + id + " / " + allowed + " needs " + fit.requiredRadius());
                }
                balance = WonService.account(player).balance();
                purchase(player,3,ResourceLocation.parse("monarchslegacy:forge"));
                require(!HousingService.home(player).orElseThrow().hasExtension(ResourceLocation.parse("monarchslegacy:forge")),
                    "cross-lot extension refused "+id);
                require(WonService.account(player).balance() == balance, "wrong-lot extension charges nothing");
                if (index + 1 < ANNEX_PROGRESSION.size()) {
                    var nextAnnex = ANNEX_PROGRESSION.get(index + 1);
                    purchase(player, 3, nextAnnex);
                    require(!HousingService.home(player).orElseThrow().hasExtension(nextAnnex)
                        && WonService.account(player).balance() == balance, "later annex is locked for " + id);
                }
                purchase(player,3,allowed);
                var extended = HousingService.home(player).orElseThrow();
                require(extended.hasExtension(allowed), "qualified extension "+id+"/"+allowed);
                var site = extended.site(allowed).orElseThrow();
                require(site.x() == fit.anchorX() && site.z() == fit.anchorZ(), "advertised annex coordinates " + id);
                if (index == 1 || bukchon) {
                    for (var inherited : ANNEX_PROGRESSION.subList(0, index).reversed()) {
                        buyInheritedAnnex(player, tier, inherited);
                    }
                }
                expectedAnnex = allowed;
                expectedSite = site;
            }
            case 3 -> require(HousingService.enter(player),"re-entry "+id);
            case 4 -> {
                verifyAnnexApproach(player, allowed, tier);
                if (bukchon) {
                    simulateOldBukchon(player);
                    return;
                }
                finishVisit(player, index, allowed);
            }
            case 5 -> {
                var level = player.serverLevel();
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    var adjacent = waterSource.relative(direction);
                    if (level.getFluidState(adjacent).is(Fluids.FLOWING_WATER)) {
                        waterSpill = adjacent;
                        break;
                    }
                }
                require(waterSpill != null, "old decoration on leaves leaks water after a tick");
                require(CinemaWaterFix.repairOwnedBukchon(player) == 1, "existing owner repair fixes the wet decoration");
                require(CinemaWaterFix.repairOwnedBukchon(player) == 0, "existing owner repair is idempotent");
            }
            case 6 -> {
                var home = HousingService.home(player).orElseThrow();
                verifyBukchonWater(player, HousingRules.centre(home.slot()).offset(home.placed().orElseThrow().origin()));
                require(player.serverLevel().getFluidState(waterSpill).isEmpty(), "old spill recedes after repair");
                finishVisit(player, index, allowed);
                require(CinemaWaterFix.repairOwnedBukchon(player) < 0, "repair is denied outside the plot");
                System.out.println("CINEMA_WATER_PASS");
            }
            default->throw new IllegalArgumentException();
        }
    }

    private boolean checkAnnexScreen(net.minecraft.client.gui.screens.Screen screen) {
        try {
            require(screen instanceof HousingScreen, "agency screen received the purchase update");
            var method = HousingScreen.class.getDeclaredMethod("extensions");
            method.setAccessible(true);
            var listed = (Map<?, ?>)method.invoke(screen);
            var catalogue = HousingService.extensions(client.level.registryAccess());
            require(List.copyOf(listed.keySet()).equals(List.copyOf(catalogue.keySet())),
                "full extension catalogue is visible in the original order");
            var shown = (ResidenceExtension)listed.get(expectedAnnex);
            require(shown.anchorX() == expectedSite.x() && shown.anchorZ() == expectedSite.z(),
                "agency plan agrees with the server for " + expectedAnnex);

            int left = (screen.width - 360) / 2;
            int top = (screen.height - 236) / 2;
            screen.mouseClicked(left + 164, top + 39, 0);
            var rowsMethod = HousingScreen.class.getDeclaredMethod("entries");
            rowsMethod.setAccessible(true);
            var rows = (List<?>)rowsMethod.invoke(screen);
            require(rows.size() == catalogue.size() + 1, "all extensions and the butler are listed");
            var catalogueIds = List.copyOf(catalogue.keySet());
            var eligible = ANNEX_PROGRESSION.subList(0, lot + 1);
            var status = rows.getFirst().getClass().getDeclaredMethod("status");
            status.setAccessible(true);
            for (int i = 0; i < catalogueIds.size(); i++) {
                var label = (Component)status.invoke(rows.get(i));
                boolean locked = label.getContents() instanceof TranslatableContents contents
                    && contents.getKey().equals("screen.shadowrelease.housing.annex_locked");
                require(locked != eligible.contains(catalogueIds.get(i)), "agency unlock status " + catalogueIds.get(i));
            }
            int forgeIndex = catalogueIds.indexOf(ResourceLocation.parse("monarchslegacy:forge"));
            require(forgeIndex >= 0 && forgeIndex < 6, "a wrong-lot extension is visible on the first page");
            screen.mouseClicked(left + 16, top + 60 + forgeIndex * 22, 0);
            require(screen.children().stream().filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
                .map(net.minecraft.client.gui.components.AbstractWidget.class::cast).noneMatch(widget ->
                    widget.getMessage().getContents() instanceof TranslatableContents title
                    && title.getKey().startsWith("screen.monarchslegacy.housing.pay_")), "wrong-lot extension exposes no purchase buttons");
            var scrollField = HousingScreen.class.getDeclaredField("scroll");
            scrollField.setAccessible(true);
            for (int i = 0; i < rows.size(); i++) screen.mouseScrolled(left + 16, top + 61, 0, -1);
            require(scrollField.getInt(screen) == rows.size() - 6, "the list scrolls to its last row");
            for (int i = 0; i < rows.size(); i++) screen.mouseScrolled(left + 16, top + 61, 0, 1);
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            error.printStackTrace();
            System.out.println("CINEMA_ESTATE_FAIL " + error);
            return false;
        }
    }

    private static Map<ResourceLocation, ResidenceExtension> offers(ServerPlayer player, ResidenceData.Home home, ResidenceTier tier) {
        var access = player.registryAccess();
        var catalogue = HousingService.extensions(access);
        return CinemaAnnexes.offers(home.tier(), tier, CinemaAnnexes.installed(access, home), catalogue,
            CinemaAnnexes.sites(home, CinemaEstates.plotTier(access, home.tier(), CinemaEstates.legacyPlot(home)), catalogue),
            home::hasExtension);
    }

    private static void buyInheritedAnnex(ServerPlayer player, ResidenceTier tier, ResourceLocation id) {
        var home = HousingService.home(player).orElseThrow();
        var access = player.registryAccess();
        var earlierSites = home.sites();
        var target = offers(player, home, tier).get(id);
        require(target != null, "inherited annex can be planned " + id);
        var plot = HousingService.plot(access, home).orElseThrow();
        while (!HousingRules.fits(plot, target)) {
            purchase(player, 2, RADIUS);
            var expanded = HousingService.plot(access, HousingService.home(player).orElseThrow()).orElseThrow();
            require(expanded.radius() > plot.radius(), "inherited annex fits with available expansions " + id);
            plot = expanded;
        }
        purchase(player, 3, id);
        var purchased = HousingService.home(player).orElseThrow();
        var site = purchased.site(id).orElseThrow(() -> new IllegalStateException("inherited annex purchase " + id));
        require(site.x() == target.anchorX() && site.z() == target.anchorZ(), "added at the offered site " + id);
        require(purchased.sites().entrySet().containsAll(earlierSites.entrySet()), "existing annexes kept their sites");
        var placed = offers(player, purchased, tier);
        require(earlierSites.keySet().stream().noneMatch(other -> target.overlaps(placed.get(other))), "inherited annex does not overlap earlier works " + id);
        System.out.println("CINEMA_INHERITED_ANNEX " + purchased.tier() + " " + id + " radius=" + plot.radius());
    }

    private static void verifySoil(ServerLevel level, BlockPos feet) {
        require(level.getBlockState(feet.below()).is(Blocks.GRASS_BLOCK)
            && level.getBlockState(feet.below(2)).is(Blocks.DIRT)
            && level.getBlockState(feet.below(3)).isAir(), "one layer of soil under the lawn at " + feet);
    }

    private static void verifyFront(ServerLevel level, ResourceLocation id, ResidenceTier tier, BlockPos origin, BlockPos arrival) {
        var goal = origin.offset(MAIN_ENTRANCES.get(id.getPath()));
        require(arrival.getZ() > goal.getZ(), "approach faces the entrance from the south for " + id);
        require(level.getBlockState(arrival.below()).is(Blocks.POLISHED_ANDESITE)
            && level.getBlockState(arrival.below(2)).is(Blocks.DIRT), "supported porch in " + id);
        require(walkTo(level, arrival, goal, tier.radius() + 4), "walk from the exit apron to the front of " + id
            + " at " + goal.toShortString());
        if (id.getPath().equals("yeouido") || id.getPath().equals("yeonnam")) {
            var door = CinemaFronts.originalTier(level.registryAccess(), id).orElseThrow().door().orElseThrow();
            require(ResidenceWorks.leaves(level.getBlockState(origin.offset(door)))
                && level.getBlockState(origin.offset(door.above())).getBlock() == level.getBlockState(origin.offset(door)).getBlock(),
                "both halves of the existing facade exit survive for " + id);
        }
    }

    private static void verifyAnnexApproach(ServerPlayer player, ResourceLocation id, ResidenceTier tier) {
        var home = HousingService.home(player).orElseThrow();
        var level = player.serverLevel();
        var access = player.registryAccess();
        var plot = HousingService.plot(access, home).orElseThrow();
        var site = offers(player, home, tier).get(id);
        var centre = HousingRules.centre(home.slot());
        var path = HousingService.arrival(home);
        require(!ResidenceGrowth.growing(player.getUUID()) && home.built() >= plot.radius(), "annex terrain is built");
        require(HousingRules.fits(plot, site), "annex lies within the purchased area");
        int x = site.anchorX(), z = site.anchorZ(), w = site.width(), d = site.depth();
        var around = new BlockPos[]{
            centre.offset(x - 1, 0, z + d / 2), centre.offset(x + w, 0, z + d / 2),
            centre.offset(x + w / 2, 0, z - 1), centre.offset(x + w / 2, 0, z + d)
        };
        require(java.util.Arrays.stream(around).anyMatch(point -> HousingRules.inPlot(home.slot(), plot, point)
            && walkTo(level, path, point, plot.radius() * 2)), "reachable annex lawn for " + id);
    }

    private static boolean walkTo(ServerLevel level, BlockPos start, BlockPos goal, int range) {
        var open = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        if (!walkable(level, start) || !walkable(level, goal)) return false;
        open.add(start);
        seen.add(start);
        while (!open.isEmpty()) {
            var here = open.remove();
            if (here.equals(goal)) return true;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    var next = here.relative(direction).offset(0, dy, 0);
                    if (Math.abs(start.getX() - next.getX()) <= range && Math.abs(start.getZ() - next.getZ()) <= range
                        && Math.abs(start.getY() - next.getY()) <= 8 && seen.add(next) && walkable(level, next)) open.add(next);
                }
            }
        }
        return false;
    }

    private static boolean walkable(ServerLevel level, BlockPos feet) {
        return level.hasChunkAt(feet) && clear(level, feet) && clear(level, feet.above())
            && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
            && level.getFluidState(feet).isEmpty();
    }

    private static boolean clear(ServerLevel level, BlockPos point) {
        var state = level.getBlockState(point);
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock
            || state.getCollisionShape(level, point).isEmpty();
    }

    private static void verifyExistingPlotUpgrade(ServerPlayer player) {
        var server = player.getServer();
        var access = player.registryAccess();
        var data = ResidenceData.get(server);
        var saved = data.state();
        var level = server.getLevel(com.monarchslegacy.core.gate.SGDimensions.RESIDENCE);
        var oldId = CinemaEstates.id("hongdae");
        var oldTier = CinemaFronts.originalTier(access, oldId).orElseThrow();
        int regressionSlot = 512;
        require(data.homeAt(regressionSlot).isEmpty(), "isolated legacy regression lot");
        var oldHome = new ResidenceData.Home(regressionSlot, oldId, Optional.empty(), 0, Optional.empty(), 0).withPlan(1);
        var centre = HousingRules.centre(oldHome.slot());
        ResidenceLayout.plot((x, y, z, state) -> level.setBlock(centre.offset(x, y, z), state, Block.UPDATE_CLIENTS),
            (x, y, z) -> level.getBlockState(centre.offset(x, y, z)), 0, oldTier.radius());
        var placed = ResidenceBuildings.place(level, oldHome, oldTier).orElseThrow();
        var old = oldHome.withPlaced(Optional.of(placed)).withBuilt(oldTier.radius()).withLayout(8);
        data.put(player.getUUID(), old);

        require(HousingService.enter(player), "installed legacy residence still opens");
        var current = HousingService.home(player).orElseThrow();
        require(current.placed().orElseThrow().equals(placed) && HousingService.plot(access, current).orElseThrow().radius() == oldTier.radius(),
            "legacy geometry and existing land are preserved");
        require(HousingService.leave(player), "return to agency for real upgrade");
        var vegetable = ANNEX_PROGRESSION.getFirst();
        purchase(player, 3, vegetable);
        var vegetableSite = HousingService.home(player).orElseThrow().site(vegetable).orElseThrow();
        var newer = CinemaEstates.id("seongsu");
        purchase(player, 0, newer);
        require(HousingService.enter(player), "new tier after upgrading an existing plot");
        var upgraded = HousingService.home(player).orElseThrow();
        require(upgraded.tier().equals(newer) && CinemaFronts.oriented(upgraded.placed().orElseThrow().building()), "upgrade installs oriented structure");
        require(upgraded.placed().orElseThrow().exit().equals(placed.exit()), "untouched home upgrades in place");
        require(upgraded.site(vegetable).orElseThrow().equals(vegetableSite)
            && offers(player, upgraded, HousingService.tier(access, newer).orElseThrow()).keySet()
                .equals(Set.of(vegetable, ANNEX_PROGRESSION.get(1))), "upgrade keeps the garden plot site and unlocks the library");
        verifySoil(level, centre.offset(12, 0, -12));
        require(HousingService.leave(player), "return after the upgrade");
        data.restore(saved);
        System.out.println("CINEMA_LEGACY_UPGRADE_PASS");
    }

    private void finishVisit(ServerPlayer player, int index, ResourceLocation allowed) {
        var home=HousingService.home(player).orElseThrow();
        var id=home.tier();
        var arrival=HousingService.arrival(home);
        route.append(id).append('\t').append(arrival.getX()).append(' ').append(arrival.getY())
            .append(' ').append(arrival.getZ()).append('\t').append(allowed).append('\n');
        System.out.println("CINEMA_ESTATE_LOT "+id+" slot="+home.slot()+" arrival="+arrival.toShortString()
            +" extension="+allowed);
        require(HousingService.leave(player),"return to Seoul "+id);
        if (index<CinemaEstates.ORDER.size()-1) {
            retained.put(UUID.nameUUIDFromBytes(id.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                HousingService.home(player).orElseThrow());
            var data=ResidenceData.get(player.getServer());
            var state=data.state();
            data.restore(new ResidenceData.State(Map.copyOf(retained),state.next(),Map.of()));
            var inventory=player.getInventory();
            for (int i=0;i<inventory.getContainerSize();i++)
                if (inventory.getItem(i).has(com.monarchslegacy.item.SGDataComponents.RESIDENCE_KEY.get()))
                    inventory.setItem(i,ItemStack.EMPTY);
        }
    }

    private static void verifyBukchonWater(ServerPlayer player, BlockPos base) {
        var level = player.serverLevel();
        var decoration = level.getBlockState(base.offset(GARDEN_PICKLE));
        require(decoration.is(Blocks.SEA_PICKLE) && !decoration.getValue(BlockStateProperties.WATERLOGGED),
            "Bukchon garden has a dry sea pickle at " + base.offset(GARDEN_PICKLE) + ": " + decoration);
        var pond = level.getBlockState(base.offset(31, 3, 24));
        require(pond.is(Blocks.SEA_PICKLE) && pond.getValue(BlockStateProperties.WATERLOGGED),
            "Bukchon pond preserves waterlogged sea pickles");
    }

    private void simulateOldBukchon(ServerPlayer player) {
        var home = HousingService.home(player).orElseThrow();
        var base = HousingRules.centre(home.slot()).offset(home.placed().orElseThrow().origin());
        var level = player.serverLevel();
        waterSource = base.offset(GARDEN_PICKLE);
        require(level.getBlockState(waterSource.below()).is(Blocks.BIRCH_LEAVES), "old decoration sits on leaves");
        var state = level.getBlockState(waterSource);
        level.setBlock(waterSource, state.setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_ALL);
        level.scheduleTick(waterSource, Fluids.WATER, 1);
    }

    private static void purchase(ServerPlayer player,int action,ResourceLocation id) {
        withAgent(player, agent -> {
            HousingService.open(player, agent);
            HousingService.order(player, action, id, true);
        });
    }

    private static void withAgent(ServerPlayer player, java.util.function.Consumer<HunterEntity> action) {
        var npc=(HunterEntity)SGEntities.HUNTER.get().create(player.level());
        require(npc!=null,"housing fixture NPC");
        npc.setNoAi(true);
        npc.moveTo(player.getX()+2,player.getY(),player.getZ());
        player.serverLevel().addFreshEntity(npc);
        try {
            action.accept(npc);
        } finally {
            npc.discard();
        }
    }

    private static void require(boolean condition,String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
