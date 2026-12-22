package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.StreetNet.Kind;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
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
        System.out.println("PASS: facade geometry, registry guards, streets and same-height street/entrance/interior boundary");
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
