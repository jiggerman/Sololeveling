package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.BlockFiller;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Polygon;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.StreetNet.Kind;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.net.StreetNet;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import com.monarchslegacy.worldgen.region.RegionLot;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.LoadingModList;

import static local.seoulfacades.FacadeRules.Face;
import static local.seoulfacades.FacadeRules.Style;
import static local.seoulfacades.FacadeRules.Use;

public final class Check {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        classifications();
        shell();
        catalog();
        paving();
        pavingAtEntrance();
        outdoorPaving();
        pavementJunction();
        System.out.println("PASS: facade geometry, registry guards, streets, courtyards, plazas and same-height entrances");
    }

    private static void paving() {
        eq(StreetPaving.Walk.BUSINESS, StreetPaving.quarter("gangnam#1"));
        eq(StreetPaving.Walk.BUSINESS, StreetPaving.quarter("downtown#3"));
        eq(StreetPaving.Walk.BRICK, StreetPaving.quarter("residential#2"));
        eq(StreetPaving.Walk.GRAPHITE, StreetPaving.quarter("guilds#1"));
        eq(StreetPaving.Walk.GRAPHITE, StreetPaving.quarter("hongdae#2"));
        eq(StreetPaving.Walk.GRANITE, StreetPaving.quarter("unclassified"));
        eq(Direction.NORTH, StreetPaving.cardinal(0, -1));
        eq(Direction.SOUTH, StreetPaving.cardinal(0, 1));
        eq(Direction.EAST, StreetPaving.cardinal(1, .2));
        eq(Direction.WEST, StreetPaving.cardinal(-1, .2));
        eq(true, StreetPaving.isDiagonal(-.7, .7));
        eq(false, StreetPaving.isDiagonal(-.9, .4));
        eq(true, StreetPaving.fullCube(Blocks.POLISHED_ANDESITE.defaultBlockState()));
        eq(false, StreetPaving.fullCube(Blocks.SMOOTH_STONE_SLAB.defaultBlockState()));
        eq(false, StreetPaving.fullCube(Blocks.CHEST.defaultBlockState()));
        eq(false, StreetPaving.fullCube(Blocks.WATER.defaultBlockState()));
        eq(false, SeoulFacades.pavingEnabled(0));
        eq(false, SeoulFacades.pavingEnabled(1));
        eq(true, SeoulFacades.pavingEnabled(2));
        eq(true, SeoulFacades.pavingEnabled(3));
        eq(false, SeoulFacades.outdoorEnabled(2));
        eq(true, SeoulFacades.outdoorEnabled(3));
        eq(false, SeoulFacades.pavingEnabled(4));
    }

    private static void pavingAtEntrance() {
        int height = 69;
        var building = new Canvas(7, 7, 4);
        var city = CityLayout.builder("seoul-paving-fixture", 170079).center(0, 0).size(128, 128).ground(height)
            .axis(Kind.STREET, -24, 0, 24, 0).axis(Kind.LANE, -24, 18, 24, 18)
            .axis(Kind.ALLEY, -24, -13, 24, -13).axis(Kind.FOOTPATH, -24, -23, 24, -23)
            .parcel("entrance", RegionLot.sized(7, 7, () -> building), -3, 7, Direction.NORTH).build();
        var style = city.style();
        var floor = style.sidewalk();
        building.fill(0, 0, 0, 6, 0, 6, floor);
        var door = Blocks.OAK_DOOR.defaultBlockState();
        building.set(3, 1, 0, door);

        var street = city.sample(0, 0);
        var sidewalk = city.sample(0, 6);
        var entrance = city.sample(0, 7);
        var inside = city.sample(0, 9);
        for (var sample : List.of(street, sidewalk, entrance, inside)) eq(height, sample.y());
        eq(Kind.STREET, street.edge().kind());
        eq(SurfaceKind.SIDEWALK, sidewalk.kind());
        eq(SurfaceKind.PARCEL, entrance.kind());
        eq(SurfaceKind.PARCEL, inside.kind());
        eq(true, StreetPaving.eligible(style, street, style.road()));
        eq(true, StreetPaving.eligible(style, sidewalk, floor));
        eq(false, StreetPaving.eligible(style, entrance, building.get(3, 0, 0)));
        eq(false, StreetPaving.eligible(style, entrance, door));
        eq(false, StreetPaving.eligible(style, inside, building.get(3, 0, 2)));

        var lane = city.sample(0, 18);
        var alley = city.sample(0, -13);
        var footpath = city.sample(0, -23);
        for (var sample : List.of(lane, alley, footpath)) eq(SurfaceKind.ROAD, sample.kind());
        eq(Kind.LANE, lane.edge().kind());
        eq(Kind.ALLEY, alley.edge().kind());
        eq(Kind.FOOTPATH, footpath.edge().kind());
        eq(true, StreetPaving.eligible(style, lane, style.road()));
        eq(true, StreetPaving.eligible(style, alley, style.cobble()));
        eq(false, StreetPaving.eligible(style, footpath, style.path()));
        eq(true, OutdoorPaving.streetGround(style, footpath, style.path()));
    }

    private static void outdoorPaving() {
        int height = 69;
        var building = new Canvas(7, 7, 4);
        var city = CityLayout.builder("seoul-outdoor-fixture", 170079).center(0, 0).size(128, 128).ground(height)
            .axis(Kind.STREET, -30, 0, 30, 0)
            .quarter("residential", Polygon.rect(-28, 7, 28, 28), BlockFiller.PLAZA)
            .quarter("downtown", Polygon.rect(8, -25, 30, -5), BlockFiller.PLAZA)
            .parcel("entrance", RegionLot.sized(7, 7, () -> building), -3, 11, Direction.NORTH).build();
        var floor = Blocks.POLISHED_ANDESITE.defaultBlockState();
        building.fill(0, 0, 0, 6, 0, 6, floor);
        building.set(3, 1, 0, Blocks.OAK_DOOR.defaultBlockState());
        var streetSide = city.sample(0, 6);
        var court = city.sample(0, 8);
        var square = new Sample(SurfaceKind.PLAZA, height, null, 0, 0, null, null);
        var threshold = city.sample(0, 11);
        var inside = city.sample(0, 13);
        for (var sample : List.of(streetSide, court, square, threshold, inside)) eq(height, sample.y());
        eq(SurfaceKind.SIDEWALK, streetSide.kind());
        eq(SurfaceKind.FILLER, court.kind());
        eq(SurfaceKind.PLAZA, square.kind());
        eq(SurfaceKind.PARCEL, threshold.kind());
        eq(SurfaceKind.PARCEL, inside.kind());
        eq(floor, building.get(3, 0, 0));
        eq(floor, building.get(3, 0, 2));
        String islet = court.fillerId();
        eq(true, OutdoorPaving.openGround(city, islet, 0, height, 8, List.of()));
        eq(false, OutdoorPaving.openGround(city, "other-quarter", 0, height, 8, List.of()));
        eq(false, OutdoorPaving.openGround(city, islet, 0, height + 1, 8, List.of()));
        for (int z : new int[]{6, 10, 11, 13}) {
            eq(false, OutdoorPaving.openGround(city, islet, 0, height, z, List.of()));
        }
        var facade = new SeoulQuarters.Placed(islet, -1, 8, 3, 3, Direction.NORTH,
            "FIXTURE", List.of(), 0, 0, 0, true, 3);
        eq(false, OutdoorPaving.openGround(city, islet, 0, height, 8, List.of(facade)));
        eq(false, OutdoorPaving.openGround(city, islet, 0, height, 7, List.of(facade)));
        eq(true, OutdoorPaving.streetGround(city.style(), square, floor));
        eq(false, OutdoorPaving.streetGround(city.style(), inside, floor));
        eq(false, OutdoorPaving.streetGround(city.style(), square, Blocks.GRASS_BLOCK.defaultBlockState()));
        eq(false, OutdoorPaving.streetGround(city.style(), square, Blocks.STONE_BRICK_STAIRS.defaultBlockState()));
        eq(StreetPaving.Walk.BRICK, OutdoorPaving.palette(city.quarterAt(0, 8).orElseThrow()));
        eq(StreetPaving.Walk.BUSINESS, OutdoorPaving.palette(city.quarterAt(20, -14).orElseThrow()));
        eq(StreetPaving.Walk.GRAPHITE, OutdoorPaving.palette("hongdae#2"));
        eq(StreetPaving.Walk.HOSPITAL, OutdoorPaving.palette("hospital#0"));
        eq(StreetPaving.Walk.GRANITE, OutdoorPaving.palette("unknown"));

        var plaza = new Canvas(9, 9, 3);
        eq(true, OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION_PLAZA, plaza, 4, 0, 1, floor));
        eq(false, OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION, plaza, 4, 0, 1, floor));
        eq(false, OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION_PLAZA, plaza, 4, 1, 1, floor));
        eq(false, OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION_PLAZA, plaza, 1, 0, 1, floor));
        plaza.set(4, 1, 1, Blocks.SPRUCE_STAIRS.defaultBlockState());
        eq(false, OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION_PLAZA, plaza, 4, 0, 1, floor));
    }

    private static void pavementJunction() {
        int y = 69;
        var road = new Sample(SurfaceKind.ROAD, y, null, 0, 0, null, null);
        var curb = new Sample(SurfaceKind.CURB, y, null, 0, 0, null, null);
        var sidewalk = new Sample(SurfaceKind.SIDEWALK, y, null, 0, 0, null, null);
        var yard = new Sample(SurfaceKind.FILLER, y, null, 0, 0, null, "yard");
        var alleyEdge = new StreetNet.Edge(1, 0, 1, Kind.ALLEY, List.of(), "", false, false);
        var alley = new Sample(SurfaceKind.ROAD, y, alleyEdge, 0, 0, null, null);
        var quay = new Sample(SurfaceKind.QUAY, y, null, 0, 0, null, null);
        var water = new Sample(SurfaceKind.WATER, y - 3, null, 0, 0, null, null);
        var plan = Map.of("15,0", road, "16,0", road, "16,1", curb, "15,1", sidewalk,
            "17,1", curb, "17,0", sidewalk, "16,2", yard, "17,2", quay, "18,2", quay, "19,2", water);
        java.util.function.BiFunction<Integer, Integer, Sample> samples =
            (x, z) -> x == 16 && z == 3 ? alley : plan.getOrDefault(x + "," + z, Sample.none(y));
        var district = StreetPaving.Walk.BRICK;
        eq(StreetPaving.Material.CURB, OutdoorPaving.material(samples, sidewalk, 15, 1, district));
        eq(StreetPaving.Material.CURB, OutdoorPaving.material(samples, curb, 16, 1, district));
        eq(StreetPaving.Material.CURB, OutdoorPaving.material(samples, sidewalk, 17, 0, district));
        eq(StreetPaving.Material.BRICK, OutdoorPaving.material(samples, curb, 17, 1, district));
        eq(StreetPaving.Material.BRICK, OutdoorPaving.material(samples, yard, 16, 2, district));
        eq(StreetPaving.Material.BRICK, OutdoorPaving.material(samples, alley, 16, 3, district));
        eq(StreetPaving.Material.BRICK, OutdoorPaving.material(samples, quay, 17, 2, district));
        eq(StreetPaving.Material.QUAY_EDGE, OutdoorPaving.material(samples, quay, 18, 2, district));
        eq(StreetPaving.Material.RUNNING_PAVERS, StreetPaving.pedestrianMaterial(StreetPaving.Walk.GRANITE));
        eq(StreetPaving.Material.PALE_PAVERS, StreetPaving.pedestrianMaterial(StreetPaving.Walk.BUSINESS));
    }

    private static void classifications() {
        eq(Use.HOSPITAL, FacadeRules.landmark(SeoulKeys.HOSPITAL));
        eq(Use.ASSOCIATION, FacadeRules.landmark(SeoulKeys.ASSOCIATION));
        eq(Use.GUILD, FacadeRules.landmark(SeoulKeys.guild(0)));
        eq(Use.MALL, FacadeRules.building("MALL", "commercial#1"));
        eq(Use.PREMIUM, FacadeRules.building("MODERN_VILLA", "modern_estate#1"));
        eq(Use.FOOD, FacadeRules.tenant("CAFE"));
        eq(Use.FOOD, FacadeRules.tenant("bbq"));
        eq(Use.GEAR, FacadeRules.tenant("HUNTER_GEAR"));
        eq(null, FacadeRules.tenant("MANA_STONES"));
        eq(null, FacadeRules.tenant("unknown"));
        for (String key : new String[]{SeoulKeys.PALACE, SeoulKeys.CAMPUS, SeoulKeys.SUNG_HOME, SeoulKeys.MARKET}) {
            eq(null, FacadeRules.landmark(key));
        }
        for (String type : new String[]{"CAMPUS", "PALACE", "HANOK_MANOR", "TEMPLE", "METRO",
                "PARKING", "CAR_DEALER", "MARKET_HALL", "unknown"}) {
            eq(null, FacadeRules.building(type, "modern_estate#1"));
        }
        Use flats = FacadeRules.building("APARTMENT", "residential#1");
        eq(Style.BRICK, FacadeRules.style(flats, 2, 0));
        eq(Style.STONE, FacadeRules.style(flats, 12, 0));
        Use office = FacadeRules.building("GANGNAM_TOWER", "downtown#1");
        eq(Style.GLASS, FacadeRules.style(office, 12, 0));
        eq(Style.METAL, FacadeRules.style(office, 12, 1));
        eq(Style.STONE, FacadeRules.style(Use.MIXED, 10, 0));
    }

    private static void shell() {
        var buffer = new Canvas(9, 9, 8);
        var stone = Blocks.WHITE_CONCRETE.defaultBlockState();
        buffer.fill(0, 1, 0, 8, 4, 0, stone);
        buffer.fill(0, 1, 1, 0, 4, 8, stone);
        buffer.fill(8, 1, 1, 8, 4, 8, stone);
        buffer.fill(1, 1, 8, 7, 4, 8, stone);
        buffer.fill(4, 1, 3, 4, 4, 3, stone);
        eq(Face.FRONT, FacadePaint.exterior(buffer, 0, 2, 0, 4));
        eq(Face.LEFT, FacadePaint.exterior(buffer, 0, 2, 3, 4));
        eq(Face.RIGHT, FacadePaint.exterior(buffer, 8, 2, 3, 4));
        eq(Face.BACK, FacadePaint.exterior(buffer, 3, 2, 8, 4));
        eq(null, FacadePaint.exterior(buffer, 4, 2, 3, 4));
        var inset = new Canvas(9, 9, 8);
        inset.fill(2, 1, 2, 6, 4, 2, stone);
        eq(Face.FRONT, FacadePaint.exterior(inset, 4, 2, 2, 4));
        eq(null, FacadePaint.exterior(inset, 4, 2, 2, 1));
        for (Direction side : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            for (int border : new int[]{-16, 0, 16, 32}) {
                var frame = new Frame(border - 1, border - 1, 9, 9, side);
                for (int u : new int[]{0, 4, 8}) {
                    for (int v : new int[]{0, 4, 8}) {
                        int x = frame.x(u, v), z = frame.z(u, v);
                        eq(u, frame.u(x, z));
                        eq(v, frame.v(x, z));
                        eq(Math.floorDiv(x, 16), x >> 4);
                        eq(Math.floorDiv(z, 16), z >> 4);
                    }
                }
            }
        }
    }

    private static void catalog() {
        eq(null, FacadePalette.resolve(ResourceLocation.parse("seoulfacades:deliberately_missing"), FacadePalette.Form.WALL));
        eq(null, FacadePalette.resolve(ResourceLocation.parse("minecraft:air"), FacadePalette.Form.WALL));
        eq(null, FacadePalette.resolve(ResourceLocation.parse("minecraft:glass_pane"), FacadePalette.Form.GLASS));
        eq(true, FacadePalette.validShape(Blocks.GLASS_PANE.defaultBlockState(), FacadePalette.Form.PANE));
        eq(false, FacadePalette.wall(Blocks.RED_CONCRETE.defaultBlockState(), true));
        eq(false, FacadePalette.wall(Blocks.CHEST.defaultBlockState(), true));
        eq(false, FacadePalette.window(Blocks.TINTED_GLASS.defaultBlockState()));
    }

    private static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
