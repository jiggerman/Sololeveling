package local.shadowrelease;

import com.monarchslegacy.core.shadow.ShadowSoldier;
import java.util.*;

public final class Formation {
    public enum Preset {
        ALL("Вся армия"), BOSSES("Боссы"), FARM("Фарм"), DEFENSE("Защита");

        public final String label;

        Preset(String label) {
            this.label = label;
        }
    }

    private Formation() {}

    public static String squad(int squad) {
        return switch (squad) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            default -> "Без отряда";
        };
    }

    public static List<ShadowSoldier> ordered(List<ShadowSoldier> candidates, Set<UUID> stars, List<UUID> roster) {
        List<ShadowSoldier> eligible = candidates;
        if (roster != null) {
            Map<UUID, ShadowSoldier> byId = new HashMap<>();
            candidates.forEach(soldier -> byId.put(soldier.id(), soldier));
            eligible = roster.stream().distinct().map(byId::get).filter(Objects::nonNull).toList();
        }
        if (stars.isEmpty()) return eligible;
        List<ShadowSoldier> ordered = new ArrayList<>(eligible.size());
        for (ShadowSoldier soldier : eligible) if (stars.contains(soldier.id())) ordered.add(soldier);
        for (ShadowSoldier soldier : eligible) if (!stars.contains(soldier.id())) ordered.add(soldier);
        return ordered;
    }
}

