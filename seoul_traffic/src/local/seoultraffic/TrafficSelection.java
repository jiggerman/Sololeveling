package local.seoultraffic;

import java.util.UUID;

public enum TrafficSelection {
    SONATA("hyundai_sonata_new_rise", "_silver", 4, 1.9F, 4.2F),
    K5("kia_k5", "_silver", 4, 1.9F, 4.2F),
    TAXI("hyundai_sonata_new_rise", "_orange", 4, 1.9F, 4.2F),
    BUS("hyundai_eleccity", "_blue", 6, 2.4F, 8.4F),
    SANTA_FE("hyundai_santafe_tm", "_gray", 4, 1.9F, 4.2F),
    GRANDEUR("hyundai_grandeur_gn7", "_black", 4, 1.9F, 4.2F),
    COUNTY("hyundai_new_county_transit", "", 6, 2.4F, 6.2F);

    final String name;
    final String variant;
    final int wheels;
    final float width;
    final float length;

    TrafficSelection(String name, String variant, int wheels, float width, float length) {
        this.name = name;
        this.variant = variant;
        this.wheels = wheels;
        this.width = width;
        this.length = length;
    }

    public static TrafficSelection select(String kind, UUID id) {
        int bucket = id == null ? 0 : Math.floorMod(id.hashCode() ^ 0x534F4C04, 100);
        return switch (kind) {
            case "SEDAN" -> {
                if (bucket < 48) yield SONATA;
                if (bucket < 80) yield K5;
                if (bucket < 93) yield SANTA_FE;
                yield GRANDEUR;
            }
            case "TAXI" -> TAXI;
            case "BUS" -> bucket < 78 ? BUS : COUNTY;
            default -> null;
        };
    }

    float scale(float actualWidth, float actualLength) {
        return Math.min(width / actualWidth, length / actualLength);
    }
}
