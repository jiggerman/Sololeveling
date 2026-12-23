package local.shadowrelease.client.systemui;

import com.monarchslegacy.core.stat.StatPreview;
import java.util.function.IntFunction;

public record StatPlan(int points, int cost, StatPreview.Preview result, boolean milestone) {
    public static StatPlan of(int requested, int budget, StatPreview.Preview initial, IntFunction<StatPreview.Preview> at) {
        int points = 0;
        int cost = 0;
        var preview = initial;
        boolean milestone = false;
        while (points < requested && !preview.capped() && preview.nextCost() <= budget - cost) {
            cost += preview.nextCost();
            milestone |= preview.links().stream().anyMatch(StatPreview.Link::nextMilestone);
            preview = at.apply(++points);
        }
        return new StatPlan(points, cost, preview, milestone);
    }
}
