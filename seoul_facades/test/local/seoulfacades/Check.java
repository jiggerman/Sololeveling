package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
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
        System.out.println("PASS: matrix, facade geometry, negative chunk boundaries, source and registry guards");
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
