package local.shadowrelease;

import local.shadowrelease.Formation.Preset;
import java.util.*;

final class AutoRoster {
    record Choice(UUID id, boolean favorite, double health, double attack, CombatProfile.Profile profile) {}
    record Pick(Choice choice, String reason) {}
    private record Slot(int percent, String reason) {}

    private AutoRoster() {}

    static List<Pick> choose(Preset preset, List<Choice> choices, int limit) {
        if (preset == Preset.ALL || limit <= 0 || choices.isEmpty()) return List.of();
        int count = Math.min(limit, choices.size());
        List<Slot> slots = switch (preset) {
            case BOSSES -> List.of(new Slot(30, "Живучесть и прикрытие"), new Slot(50, "Атака по приоритетной цели"),
                new Slot(20, "Дальний бой или поддержка"));
            case FARM -> List.of(new Slot(20, "Передняя линия"), new Slot(60, "Атаки по площади, рывок или контроль"),
                new Slot(20, "Дальний бой или поддержка"));
            case DEFENSE -> List.of(new Slot(45, "Щит и живучесть"), new Slot(20, "Контроль и перехват"),
                new Slot(35, "Дальний бой или поддержка"));
            default -> throw new IllegalArgumentException("Expected a preset");
        };
        double maxHealth = Math.max(1, choices.stream().mapToDouble(Choice::health).max().orElse(1));
        double maxAttack = Math.max(1, choices.stream().mapToDouble(Choice::attack).max().orElse(1));
        var used = new HashSet<UUID>();
        var picks = new ArrayList<Pick>();
        int cumulative = 0;
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            int previous = cumulative;
            cumulative += slot.percent();
            int quota = (count * cumulative + 50) / 100 - (count * previous + 50) / 100;
            if (quota == 0) continue;
            int group = i;
            var order = Comparator.comparing(Choice::favorite).thenComparingDouble(
                choice -> score(preset, group, choice, maxHealth, maxAttack)).reversed();
            choices.stream().filter(choice -> qualifies(preset, group, choice.profile())).sorted(order)
                .filter(choice -> !used.contains(choice.id())).limit(quota).forEach(choice -> {
                    used.add(choice.id());
                    picks.add(new Pick(choice, slot.reason()));
                });
        }
        var remaining = Comparator.comparing(Choice::favorite).thenComparingDouble(
            choice -> score(preset, -1, choice, maxHealth, maxAttack)).reversed();
        choices.stream().sorted(remaining).filter(choice -> !used.contains(choice.id())).forEach(choice -> {
            if (picks.size() < count && used.add(choice.id())) {
                picks.add(new Pick(choice, "Свободное место · ОЗ, атака и подходящие навыки"));
            }
        });
        return List.copyOf(picks);
    }

    private static boolean qualifies(Preset preset, int slot, CombatProfile.Profile profile) {
        return switch (slot) {
            case 0 -> profile.guard();
            case 1 -> switch (preset) {
                case FARM -> profile.area() || profile.mobile() || profile.control();
                case DEFENSE -> profile.control() || profile.mobile();
                default -> !profile.support() || profile.special().damage() > 0;
            };
            default -> profile.ranged() || profile.support();
        };
    }

    private static double score(Preset preset, int slot, Choice choice, double maxHealth, double maxAttack) {
        var p = choice.profile();
        double health = choice.health() / maxHealth;
        double attack = choice.attack() / maxAttack;
        double reach = p.ranged() ? .22 : 0;
        double support = p.support() ? .25 : 0;
        double area = p.area() ? .24 : 0;
        double mobility = p.mobile() ? .17 : 0;
        double control = p.control() ? .24 : 0;
        double shield = p.special().shield() > 0 ? .25 : 0;
        return switch (slot) {
            case 0 -> .75 * health + .25 * attack + shield;
            case 1 -> switch (preset) {
                case FARM -> .15 * health + .55 * attack + area + mobility + control;
                case DEFENSE -> .45 * health + .25 * attack + control + mobility;
                default -> .20 * health + .75 * attack + (p.special().damage() > 0 ? .1 : 0);
            };
            case 2 -> .20 * health + .35 * attack + reach + support;
            default -> switch (preset) {
                case FARM -> .25 * health + .55 * attack + area + mobility + control;
                case DEFENSE -> .55 * health + .25 * attack + control + shield + reach + support;
                default -> .35 * health + .65 * attack + shield + reach + support;
            };
        };
    }
}

