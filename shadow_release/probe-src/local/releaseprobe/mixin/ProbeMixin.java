package local.releaseprobe.mixin;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.main.Main", remap = false)
public abstract class ProbeMixin {
    @Inject(method = "main([Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private static void testRelease(String[] args, CallbackInfo ci) throws Exception {
        ci.cancel();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> tab = Class.forName("com.monarchslegacy.client.screen.ArmyTab", false, loader);
        if (!Arrays.stream(tab.getDeclaredFields()).anyMatch(f -> f.getName().equals("shadowrelease$button"))) {
            throw new AssertionError("Delete button missing");
        }
        check(tab, "$rowStarClick", "$rowStars", "$starTooltip", "$searchWidth", "$nameWidth", "$manualToggle", "$wrapSpecial", "$armySearch",
            "health$shadowrelease", "attack$shadowrelease", "progression$shadowrelease");
        check(Class.forName("com.monarchslegacy.client.SGClient", false, loader), "$shortcut");
        check(Class.forName("com.monarchslegacy.core.shadow.ShadowArmyService", false, loader),
            "$order", "$assignment", "orders$shadowrelease");
        check(Class.forName("com.monarchslegacy.core.gate.GateService", false, loader), "$gateHint");
        check(Class.forName("com.monarchslegacy.core.quest.district.DistrictQuestService", false, loader),
            "$courierTalk", "$courierTarget");
        check(Class.forName("com.monarchslegacy.core.quest.QuestService", false, loader),
            "$training", "$begin", "$countdown", "$warnings", "$runDistance");
        check(Class.forName("com.monarchslegacy.core.dungeon.trial.TrialDirector", false, loader),
                "$trialWaves", "$trialEvents", "$trialCredit");
        check(Class.forName("com.monarchslegacy.core.dungeon.trial.TrialDirector$Trial", false, loader),
                "$machine", "$kinds", "$owner");
        check(Class.forName("com.monarchslegacy.core.penalty.PenaltyZoneService", false, loader), "$penaltyWaves");
        check(Class.forName("com.monarchslegacy.core.spell.SummonEffect", false, loader), "$trialSummon");
        check(Class.forName("com.monarchslegacy.core.dungeon.castle.CastleTower", false, loader), "$castleWaves");
        check(Class.forName("com.monarchslegacy.client.screen.SystemMenuScreen", false, loader),
            "$measure", "$frame", "$contentHeight", "$renderTab", "$navClick", "keyPressed");
        check(Class.forName("com.monarchslegacy.client.screen.StatusTab", false, loader),
            "$layoutStatus", "$renderStatus");
        check(Class.forName("com.monarchslegacy.client.screen.QuestsTab", false, loader), "$renderQuests", "init", "scrollAt");
        Class.forName("com.monarchslegacy.client.screen.QuestsTab$Row", false, loader);
        if (!java.lang.reflect.Modifier.isPublic(
            Class.forName("com.monarchslegacy.client.screen.StatEffectText", false, loader).getModifiers())) {
            throw new AssertionError("StatEffectText is inaccessible to the client invoker");
        }
        check(Class.forName("com.monarchslegacy.client.screen.TitlesTab", false, loader), "$titles", "$stockActivate", "init", "keyAt");
        check(Class.forName("com.monarchslegacy.client.screen.ShopTab", false, loader), "$stockRender", "$cartClick", "$sortLabel", "$sortBounds");
        check(Class.forName("com.monarchslegacy.client.screen.SkillsTab", false, loader),
            "$skillsInit", "$renderSkills", "$slotAt", "$passiveAt");
        check(Class.forName("com.monarchslegacy.client.screen.SkillsTab$CardLine", false, loader), "$text", "$colour");
        check(Class.forName("com.monarchslegacy.client.screen.JournalTab", false, loader), "$journal", "init", "keyAt");
        check(Class.forName("com.monarchslegacy.client.screen.HunterTreeTab", false, loader), "$treeRender", "$nodeDetail", "$chosenNode", "$previewNode", "init", "keyAt");
        check(Class.forName("com.monarchslegacy.client.screen.HunterTreeTab$Spot", false, loader), "$node", "$x", "$y");
        Class.forName("com.monarchslegacy.client.screen.BoonText", false, loader);
        Class.forName("local.shadowrelease.ManagementScreen", false, loader);
        Class.forName("local.shadowrelease.ShadowRelease", false, loader);
        Class<?> arc = Class.forName("com.monarchslegacy.core.quest.arc.ArcProgress", false, loader);
        check(arc, "$raidRune");
        local.releaseprobe.RaidRuneCheck.run(arc);
        check(Class.forName("com.monarchslegacy.core.housing.ResidenceButler", false, loader), "$open", "$tidy");
        check(Class.forName("com.monarchslegacy.client.screen.HousingScreen", false, loader), "$labelLockedAnnex", "$explainLockedAnnex");
        check(Class.forName("com.monarchslegacy.core.housing.ResidenceBuildings", false, loader), "$ownedTemplate", "$ownedPlacementFlags");
        check(Class.forName("com.monarchslegacy.core.housing.ResidenceShowroom", false, loader), "$showroomTemplate", "$showroomPlacementFlags");
        check(Class.forName("com.monarchslegacy.core.housing.HousingService", false, loader), "$preserveExisting", "$preserveEdits");
        check(Class.forName("com.monarchslegacy.core.housing.ResidenceExtensions", false, loader), "$registeredState");
        check(Class.forName("com.monarchslegacy.core.housing.ResidenceTemplates", false, loader), "$registeredState");
        check(Class.forName("com.monarchslegacy.core.shop.SystemInventoryMenu", false, loader), "shadowrelease$page", "shadowrelease$data");
        check(Class.forName("com.monarchslegacy.core.shop.SystemInventoryMenu$PageContainer", false, loader), "shadowrelease$storage");
        System.out.println("SHADOWRELEASE_PROBE_PASS ArmyTab SGClient ShadowArmyService GateService");
    }

    private static void check(Class<?> target, String... callbacks) {
        var methods = Arrays.stream(target.getDeclaredMethods()).map(Method::getName).toList();
        for (String callback : callbacks) {
            if (methods.stream().noneMatch(name -> name.contains(callback))) {
                throw new AssertionError(target.getName() + " missing method " + callback);
            }
        }
        System.out.println("SHADOWRELEASE_MIXIN_PASS " + target.getName());
    }
}

