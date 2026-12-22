package local.seoulfacades;

import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import java.util.Locale;
import java.util.Set;

final class FacadeRules {
    enum Use { HOSPITAL, ASSOCIATION, GUILD, MALL, HOUSING, VILLA, OFFICE, MIXED, RETAIL, FOOD, GEAR, PREMIUM }
    enum Style { STONE, GLASS, BRICK, METAL }
    enum Role { WALL, BASE, BELT, PIER, ENTRY, WINDOW, STOREFRONT }
    enum Face { FRONT, LEFT, RIGHT, BACK }

    private static final Set<String> FOOD = Set.of(
        "cafe", "bbq", "stew", "noodles", "chinese", "snack", "chicken", "bakery", "street_food");

    private FacadeRules() {}

    static Use landmark(String key) {
        if (SeoulKeys.HOSPITAL.equals(key)) return Use.HOSPITAL;
        if (SeoulKeys.ASSOCIATION.equals(key)) return Use.ASSOCIATION;
        for (int guild = 0; guild < SeoulKeys.GUILDS; guild++) {
            if (SeoulKeys.guild(guild).equals(key)) return Use.GUILD;
        }
        return null;
    }

    static Use building(String type, String quarter) {
        return switch (type) {
            case "APARTMENT" -> Use.HOUSING;
            case "MODERN_VILLA", "VILLA" -> quarter.startsWith("modern_estate") ? Use.PREMIUM : Use.VILLA;
            case "MIXED_USE" -> Use.MIXED;
            case "GUILD_TOWER", "AHJIN" -> Use.GUILD;
            case "OFFICE_TOWER", "GANGNAM_TOWER", "SUPERTALL" -> Use.OFFICE;
            case "MALL" -> Use.MALL;
            case "SHOP", "HONGDAE_STREET", "HONGDAE_CLUB", "MYEONGDONG_SHOP" -> Use.RETAIL;
            default -> null;
        };
    }

    static Use tenant(String shop) {
        String key = shop.toLowerCase(Locale.ROOT);
        if (FOOD.contains(key)) return Use.FOOD;
        return "hunter_gear".equals(key) ? Use.GEAR : null;
    }

    static Style style(Use use, int height, int variation) {
        return switch (use) {
            case HOSPITAL, VILLA -> Style.STONE;
            case HOUSING, MIXED -> height <= 4 || variation == 1 ? Style.BRICK : Style.STONE;
            case ASSOCIATION, MALL -> Style.GLASS;
            case OFFICE -> variation == 1 ? Style.METAL : Style.GLASS;
            case RETAIL, FOOD -> Style.BRICK;
            case GUILD, GEAR, PREMIUM -> Style.METAL;
        };
    }

    static int variant(long seed, int x, int z) {
        return Math.floorMod(Long.hashCode(seed ^ (341873128712L * x) ^ (132897987541L * z)), 5);
    }

    static Role role(Use use, Face face, int h, int along, int width, boolean window) {
        if (window) {
            return h <= 4 && (use == Use.FOOD || use == Use.GEAR || use == Use.MALL || use == Use.RETAIL)
                ? Role.STOREFRONT : Role.WINDOW;
        }
        int centre = along - width / 2;
        if (face == Face.FRONT && h >= 2 && h <= 4 && Math.abs(centre) == 2) return Role.ENTRY;
        if (h <= 2) return Role.BASE;
        int span = use == Use.HOSPITAL || use == Use.GUILD ? 7 : 6;
        if (along < 2 || width - along <= 2 || Math.floorMod(along, span) == 0) return Role.PIER;
        return Role.WALL;
    }
}
