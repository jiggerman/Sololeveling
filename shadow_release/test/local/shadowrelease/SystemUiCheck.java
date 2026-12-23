package local.shadowrelease;

import com.monarchslegacy.core.math.ScalarFunction;
import com.monarchslegacy.core.stat.StatPreview;
import com.monarchslegacy.core.stat.StatType;
import java.util.List;
import local.shadowrelease.client.systemui.MenuLayout;
import local.shadowrelease.client.systemui.StatAvailability;
import net.minecraft.resources.ResourceLocation;
import static local.shadowrelease.client.systemui.StatAvailability.*;

final class SystemUiCheck {
    static void run() {
        for (int[] screen : new int[][] {{320,240}, {342,214}, {480,270}, {512,320},
                {640,360}, {854,480}, {960,540}, {1280,720}, {1600,240}}) {
            var status = MenuLayout.of(screen[0], screen[1], true);
            var wide = MenuLayout.of(screen[0], screen[1], false);
            require(wide.frame().width() > status.frame().width());
            require(wide.navigation().y() == status.navigation().y());
            for (int rows : new int[] {0, 1, 5, 9}) {
                var layout = MenuLayout.statusRows(status.body(), rows);
                require(layout.count() <= rows && layout.rowHeight() >= 11);
                require(layout.list().bottom() < layout.detail().y());
                require(layout.detail().bottom() <= status.body().bottom());
                require(!layout.list().contains(layout.list().x(), layout.list().bottom()));
                if (screen[1] >= 320 && rows >= 5) require(layout.count() >= 5);
            }
            int army = wide.body().width();
            require(MenuLayout.armyListWidth(army) + 145 == army);
            require(MenuLayout.armyLevelX(army) >= 90 && MenuLayout.armyLevelX(army) < MenuLayout.armyListWidth(army));
            for (var layout : new MenuLayout[] { status, wide }) {
                var frame = layout.frame();
                require(frame.x() >= 0 && frame.right() <= screen[0]);
                require(frame.y() >= 0 && frame.bottom() <= screen[1]);
                require(layout.heading().bottom() < layout.body().y());
                require(layout.body().bottom() < layout.footer().y());
                require(layout.footer().bottom() == layout.navigation().y());
                var nav = layout.navigation();
                require(nav.contains(nav.x(), nav.y()));
                require(!nav.contains(nav.right(), nav.y()));
                require(!nav.contains(nav.x(), nav.bottom()));
            }
        }
        statPreview();
        System.out.println("SOL-07 layout and stat preview passed");
    }

    private static void statPreview() {
        var mana = new StatType.AttributeLink(ResourceLocation.parse("fixture:mana"), new ScalarFunction.Linear(5, 0));
        var regen = new StatType.AttributeLink(ResourceLocation.parse("fixture:regen"), new ScalarFunction.Linear(0.025, 0));
        var limit = new StatType.AttributeLink(ResourceLocation.parse("fixture:limit"),
            new ScalarFunction.Milestone(0, 5, List.of(new ScalarFunction.Milestone.Tier(5, 1))));
        var stat = new StatType("fixture.stat", 0, 0, 10, true, new ScalarFunction.Constant(2),
            new ScalarFunction.Linear(1, 0), List.of(mana, regen, limit), 1, false);
        var before = StatPreview.of(stat, 0, 3);
        var at = StatPreview.of(stat, 0, 4);
        var after = StatPreview.of(stat, 0, 5);
        require(before.nextCost() == 2 && before.links().size() == 3);
        require(before.links().get(2).milestoneAt() == 5);
        require(at.links().get(2).nextMilestone() && at.links().get(2).nextPoint() == 1);
        require(after.links().get(2).nextPoint() == 0);
        require(Math.abs(at.links().get(1).nextPoint() - 0.025) < 1e-10);
        require(StatAvailability.of(stat, at, true, true, 0) == NO_POINTS);
        require(StatAvailability.of(stat, at, true, true, 1) == INSUFFICIENT);
        for (int total : new int[] {4, 5, 6}) {
            require(StatAvailability.of(stat, at, true, true, total) == AVAILABLE);
        }
        require(StatAvailability.of(stat, at, false, false, 6) == UNMEASURED);
        require(StatAvailability.of(stat, at, false, true, 6) == NEEDS_CLASS);
        require(StatAvailability.of(stat, StatPreview.of(stat, 0, 10), true, true, 6) == CAPPED);
        var retired = new StatType("fixture.retired", 0, 0, 10, true, stat.pointCost(),
            stat.scaling(), List.of(), 0, true);
        require(StatAvailability.of(retired, StatPreview.of(retired, 0, 0), true, true, 6) == FIXED);
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Unexpected system menu layout or stat preview");
    }
}
