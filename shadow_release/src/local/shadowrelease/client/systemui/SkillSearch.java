package local.shadowrelease.client.systemui;

import java.util.List;
import java.util.Locale;

public final class SkillSearch {
    public enum Filter { ALL, UNLOCKED, ASSIGNED }

    public record Entry<K, G>(K id, G group, String name, boolean unlocked, boolean assigned) {}

    private SkillSearch() {}

    public static <K, G> List<Entry<K, G>> find(List<Entry<K, G>> entries, String query, Filter filter) {
        String needle = normalize(query.strip());
        return entries.stream().filter(entry -> switch (filter) {
            case ALL -> true;
            case UNLOCKED -> entry.unlocked();
            case ASSIGNED -> entry.assigned();
        }).filter(entry -> needle.isEmpty() || normalize(entry.name()).contains(needle)).toList();
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }
}
