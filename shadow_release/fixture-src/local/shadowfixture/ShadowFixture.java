package local.shadowfixture;

import com.monarchslegacy.core.shadow.ShadowArmyService;
import com.monarchslegacy.core.shadow.ShadowRole;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.UUID;

@Mod("shadowfixture")
public final class ShadowFixture {
    public ShadowFixture() {
        if (Boolean.getBoolean("shadowrelease.fixture.cinemaEstates")) {
            NeoForge.EVENT_BUS.addListener(new CinemaCatalogFixture()::tick);
            return;
        }
        NeoForge.EVENT_BUS.addListener(this::seed);
        if (Boolean.getBoolean("shadowrelease.fixture.inventorySort")) {
            NeoForge.EVENT_BUS.addListener(new InventorySortFixture()::tick);
        }
        if (Boolean.getBoolean("shadowrelease.fixture.butler")) {
            NeoForge.EVENT_BUS.addListener(new ButlerFixture()::tick);
        }
        if (Boolean.getBoolean("shadowrelease.fixture.housing")) {
            NeoForge.EVENT_BUS.addListener(new HousingFixture()::tick);
        }
        if (Boolean.getBoolean("shadowrelease.fixture.systemui")) {
            NeoForge.EVENT_BUS.addListener(new SystemUiFixture()::tick);
        }
    }

    private void seed(PlayerEvent.PlayerLoggedInEvent event) {
        if (Boolean.getBoolean("shadowrelease.fixture.inventorySort")
            || Boolean.getBoolean("shadowrelease.fixture.butler")
            || Boolean.getBoolean("shadowrelease.fixture.housing") || !Boolean.getBoolean("shadowrelease.fixture") || !(event.getEntity() instanceof ServerPlayer player) ||
            !player.server.isSingleplayerOwner(player.getGameProfile()) || !player.getGameProfile().getName().equals("ShadowTest")) return;
        var army = ShadowArmyService.army(player);
        if (!army.isEmpty()) return;
        army.add(soldier("Игрис", "monarchslegacy:hunter", "monarchslegacy:igris", ShadowRole.KNIGHT, 3740, 45.92, 1)
            .withProgress(26, 6800));
        army.add(soldier("Ким Чхоль", "monarchslegacy:hunter", "monarchslegacy:iron", ShadowRole.KNIGHT, 4200, 40, 1));
        for (int i = 3; i <= 108; i++) {
            army.add(soldier(i % 2 == 0 ? "Рыцарь смерти с очень длинным именем" : "Гарпунщик",
                "monarchslegacy:magic_beast", i % 2 == 0 ? "monarchslegacy:death_knight" : "monarchslegacy:fishfolk_harpooner",
                i % 2 == 0 ? ShadowRole.KNIGHT : ShadowRole.ARCHER, 200 + i, 12 + i * .1, i % 4));
        }
        army.add(soldier("Левиафан бездны", "monarchslegacy:magic_beast", "monarchslegacy:abyssal_leviathan",
            ShadowRole.MARSHAL, 8491, 71.3, 0));
        army.add(soldier("Жрец прилива", "monarchslegacy:magic_beast", "monarchslegacy:fishfolk_priest",
            ShadowRole.ARCHER, 1100, 12, 3));
        ShadowArmyService.flush(player);
        System.out.println("SHADOWRELEASE_FIXTURE_READY " + army.size());
    }

    private static ShadowSoldier soldier(String name, String origin, String identity, ShadowRole role,
                                        double hp, double damage, int squad) {
        var look = new CompoundTag();
        look.putString("Identity", identity);
        return ShadowSoldier.extracted(UUID.randomUUID(), name, ResourceLocation.parse(origin), role, hp, damage, look)
            .withSquad(squad);
    }
}

