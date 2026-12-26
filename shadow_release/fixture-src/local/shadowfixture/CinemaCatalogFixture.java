package local.shadowfixture;

import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.core.housing.ResidenceShowroom;
import com.monarchslegacy.entity.HunterEntity;
import com.monarchslegacy.entity.SGEntities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import local.shadowrelease.housing.CinemaEstates;
import local.shadowrelease.housing.CinemaWaterFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class CinemaCatalogFixture {
    private static final BlockPos GARDEN_PICKLE = new BlockPos(23, 6, 7);
    private final Minecraft client=Minecraft.getInstance();
    private final Map<UUID,ResidenceData.Home> retained=new HashMap<>();
    private final StringBuilder route=new StringBuilder();
    private CompletableFuture<Void> pending;
    private boolean start;
    private int age;
    private BlockPos waterSource;
    private BlockPos waterSpill;
    private int lot;
    private int phase;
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
        if (done || client.player==null || client.getSingleplayerServer()==null) return;
        if (pending!=null) {
            if (!pending.isDone()) return;
            try { pending.join(); }
            catch (RuntimeException error) {
                error.printStackTrace();
                System.out.println("CINEMA_ESTATE_FAIL "+error);
                done=true;
                return;
            }
        }
        boolean bukchon = lot == CinemaEstates.ORDER.size() - 1;
        int wait = bukchon && phase == 6 ? 100 : 16;
        if (++age < wait) return;
        age=0;
        var server=client.getSingleplayerServer();
        var uuid=client.player.getUUID();
        if (lot==CinemaEstates.ORDER.size()) {
            done=true;
            pending=server.submit(()-> {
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

    private void visit(ServerPlayer player,int index,int step) {
        var id=CinemaEstates.id(CinemaEstates.ORDER.get(index));
        var access=player.registryAccess();
        var tier=HousingService.tier(access,id).orElseThrow();
        boolean bukchon = id.getPath().equals("bukchon");
        ResourceLocation allowed=HousingService.extensions(access).keySet().stream()
            .filter(candidate->CinemaEstates.extension(id,candidate)).findFirst().orElseThrow();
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
                if (bukchon) verifyBukchonWater(player, arrival.south(3).subtract(tier.door().orElseThrow()));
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
                var ext=HousingService.extension(access,allowed).orElseThrow();
                var fit=HousingRules.fitted(java.util.Optional.of(tier),ext).orElseThrow();
                require(HousingRules.fits(plot,fit),"space for "+id+" / "+allowed+" radius="+plot.radius()+" needed="+fit.requiredRadius());
                var foot=tier.footprint().orElseThrow();
                for (int x=foot[0];x<=foot[2];x++) for(int z=foot[1];z<=foot[3];z++)
                    require(!fit.covers(x,z),"extension overlaps "+id);
                BlockPos centre=HousingRules.centre(home.slot());
                if (bukchon) {
                    verifyBukchonWater(player, centre.offset(home.placed().orElseThrow().origin()));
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
                if (index==0) {
                    purchase(player,2,ResourceLocation.parse("monarchslegacy:radius"));
                    var expanded=HousingService.plot(access,HousingService.home(player).orElseThrow()).orElseThrow();
                    require(expanded.radius()==plot.radius()+16,"paid radius upgrade expands the lot");
                }
                purchase(player,3,ResourceLocation.parse("monarchslegacy:forge"));
                require(!HousingService.home(player).orElseThrow().hasExtension(ResourceLocation.parse("monarchslegacy:forge")),
                    "cross-lot extension refused "+id);
                purchase(player,3,allowed);
                require(HousingService.home(player).orElseThrow().hasExtension(allowed),"qualified extension "+id+"/"+allowed);
            }
            case 3 -> require(HousingService.enter(player),"re-entry "+id);
            case 4 -> {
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
        var npc=(HunterEntity)SGEntities.HUNTER.get().create(player.level());
        require(npc!=null,"housing fixture NPC");
        npc.setNoAi(true);
        npc.moveTo(player.getX()+2,player.getY(),player.getZ());
        player.serverLevel().addFreshEntity(npc);
        try {
            HousingService.open(player,npc);
            HousingService.order(player,action,id,true);
        } finally {
            npc.discard();
        }
    }

    private static void require(boolean condition,String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
