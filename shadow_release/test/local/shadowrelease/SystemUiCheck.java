package local.shadowrelease;

import com.monarchslegacy.core.math.ScalarFunction;
import com.monarchslegacy.core.stat.StatPreview;
import com.monarchslegacy.core.stat.StatType;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.IntStream;
import local.shadowrelease.client.systemui.ActionSelection;
import local.shadowrelease.client.systemui.ScrollRange;
import local.shadowrelease.client.systemui.ReadingPosition;
import local.shadowrelease.client.systemui.SkillSearch;
import local.shadowrelease.client.systemui.StatPlan;
import local.shadowrelease.client.systemui.MenuLayout;
import local.shadowrelease.client.systemui.LevelXp;
import local.shadowrelease.client.systemui.StatAvailability;
import net.minecraft.resources.ResourceLocation;
import static local.shadowrelease.client.systemui.StatAvailability.*;

final class SystemUiCheck {
    static void run() {
        require(LevelXp.remaining(750, 1000) == 250);
        require(LevelXp.remaining(0, 0) == 0);
        require(LevelXp.remaining(1001, 1000) == 0);
        require(LevelXp.remaining(1, 5000000000L) == 4999999999L);
        require(LevelXp.fits(200, 72, 120) && !LevelXp.fits(199, 72, 120));
        for (int scale : new int[]{1, 2, 3, 4}) {
            int width = MenuLayout.of(1280 / scale, 960 / scale, true).body().width();
            require(LevelXp.fits(width, 60, 120));
            require(!LevelXp.fits(width, 240, 180));
        }
        for (int[] screen : new int[][] {{320,240}, {342,214}, {480,270}, {512,320},
                {640,360}, {854,480}, {960,540}, {1280,720}, {1600,240}}) {
            var status = MenuLayout.of(screen[0], screen[1], true);
            var wide = MenuLayout.of(screen[0], screen[1], false);
            require(wide.frame().width() > status.frame().width());
            require(wide.navigation().y() == status.navigation().y());
            for (int rows : new int[] {0, 1, 5, 9}) {
                var layout = MenuLayout.statusRows(status.body(), rows, 9);
                require(layout.count() <= rows && layout.rowHeight() >= 11);
                require(layout.identityDivider() + 1 < layout.facts());
                require(layout.statsDivider() + 1 < layout.heading());
                require(layout.heading() + 9 < layout.list().y());
                require(layout.list().bottom() < layout.detail().y());
                require(layout.detail().bottom() <= status.body().bottom());
                require(!layout.list().contains(layout.list().x(), layout.list().bottom()));
                if (screen[1] >= 320 && rows >= 5) require(layout.count() >= 5);
                if (screen[0] == 320 && rows >= 5) require(layout.count() >= 3 && layout.count() < rows);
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
        search();
        explicitTitleAction();
        readingPosition();
        require(ScrollRange.reveal(0, 4, 5, 3) == 2);
        require(ScrollRange.clamp(999, 12, 5) == 7);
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
        int[] budgets = {0, 1, 4, 5, 20};
        int[] expected = {0, 0, 2, 2, 5};
        for (int i = 0; i < budgets.length; i++) {
            var plan = StatPlan.of(5, budgets[i], before, added -> StatPreview.of(stat, 0, 3 + added));
            require(plan.points() == expected[i] && plan.cost() == 2 * expected[i]);
            require(plan.milestone() == (expected[i] >= 2));
            require(plan.result().raw() == 3 + expected[i]);
        }
        var nearCap = StatPreview.of(stat, 0, 9);
        var cap = StatPlan.of(5, 20, nearCap, added -> StatPreview.of(stat, 0, 9 + added));
        require(cap.points() == 1 && cap.result().capped());
        var unit = new StatType("fixture.unit", 0, 0, 100, true, new ScalarFunction.Constant(1),
            stat.scaling(), stat.attributeLinks(), 0, false);
        for (int budget : budgets) {
            var plan = StatPlan.of(5, budget, StatPreview.of(unit, 0, 3), add -> StatPreview.of(unit, 0, 3 + add));
            require(plan.points() == Math.min(5, budget) && plan.cost() == plan.points());
        }
    }

    private static void search() {
        var heal = new SkillSearch.Entry<>("heal", "mine", "Малое исцеление", true, false);
        var ice = new SkillSearch.Entry<>("ice", "other", "Лёд", true, true);
        var extra = IntStream.range(0, 75).mapToObj(i ->
            new SkillSearch.Entry<>("misc" + i, "system", "Навык " + i, false, false)).toList();
        var entries = new ArrayList<>(List.of(heal, ice));
        entries.addAll(extra);
        require(SkillSearch.find(List.of(), "", SkillSearch.Filter.ALL).isEmpty());
        require(SkillSearch.find(List.of(heal, ice), "", SkillSearch.Filter.ALL).size() == 2);
        require(SkillSearch.find(entries, "  ИСЦЕЛ ", SkillSearch.Filter.ALL).equals(List.of(heal)));
        require(SkillSearch.find(entries, "лед", SkillSearch.Filter.ASSIGNED).equals(List.of(ice)));
        require(SkillSearch.find(entries, "", SkillSearch.Filter.UNLOCKED).equals(List.of(heal, ice)));
        require(SkillSearch.find(entries, "нет совпадения", SkillSearch.Filter.ALL).isEmpty());
        require(SkillSearch.find(entries, "", SkillSearch.Filter.ALL).size() == 77);
    }

    private static void readingPosition() {
        String oldEntry = new String("entry");
        String newEntry = new String("entry");
        var anchor = new ReadingPosition<>(oldEntry, 2);
        var inserted = List.of(new ReadingPosition<>(newEntry, 0), new ReadingPosition<>(newEntry, 2),
            new ReadingPosition<>(oldEntry, 0), new ReadingPosition<>(oldEntry, 1), new ReadingPosition<>(oldEntry, 2));
        require(ReadingPosition.restore(inserted, anchor, 0) == 4);
        require(ReadingPosition.restore(inserted.subList(0, 4), anchor, 0) == 3);
        require(ReadingPosition.restore(inserted.subList(0, 2), anchor, 0) == 0);
        require(ScrollRange.clamp(999, 121, 8) == 113);
    }

    private static void explicitTitleAction() {
        var selection = new ActionSelection<String>();
        var sent = new ArrayList<String>();
        for (String id : List.of("first", "closed", "last")) selection.select(id);
        require(sent.isEmpty());
        selection.select("closed");
        require(!selection.activate(id -> !id.equals("closed"), sent::add));
        selection.select("first");
        require(selection.activate(id -> true, sent::add));
        require(sent.equals(List.of("first")));
        var worn = new java.util.concurrent.atomic.AtomicReference<String>();
        java.util.function.Consumer<String> toggle = id -> worn.set(id.equals(worn.get()) ? null : id);
        require(selection.activate(id -> true, toggle) && "first".equals(worn.get()));
        selection.select("closed");
        require(!selection.activate(id -> !id.equals("closed"), toggle) && "first".equals(worn.get()));
        selection.select("first");
        require(selection.activate(id -> true, toggle) && worn.get() == null);
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Unexpected system menu layout or stat preview");
    }
}
