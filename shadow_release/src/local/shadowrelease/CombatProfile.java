package local.shadowrelease;

import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.hunter.HunterDefinition;
import com.monarchslegacy.core.shadow.*;
import com.monarchslegacy.core.spell.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ProjectileWeaponItem;

final class CombatProfile {
    record Profile(ShadowSpecial special, boolean guard, boolean ranged, boolean support, boolean mobile,
                   boolean area, boolean control, String style, String position, String reason, int squad) {}

    private CombatProfile() {}

    static Profile inspect(ShadowSoldier soldier, RegistryAccess registries) {
        ShadowSpecial special = ShadowSpecialService.specialOf(soldier);
        ResourceLocation origin = soldier.originType();
        String key = soldier.look().getString("Identity");
        ResourceLocation identity = key.isEmpty() ? null : ResourceLocation.tryParse(key);
        HunterDefinition definition = definition(registries, origin, identity);
        boolean guard = special.shield() > 0 || soldier.role().protectsMonarch() ||
            special == ShadowSpecial.RAMPART_CHARGE || special == ShadowSpecial.PROVOKING_ROAR;
        boolean support = special == ShadowSpecial.WAR_CRY || special == ShadowSpecial.AEGIS;
        boolean mobile = switch (special) {
            case AMBUSH, CHARGE, RAMPART_CHARGE, SKY_DIVE, KINGS_FRENZY -> true;
            default -> false;
        };
        boolean area = switch (special) {
            case CLEAVE, CRIMSON_CRESCENT, FIRESTORM, VOLLEY, SKY_DIVE, PROVOKING_ROAR -> true;
            default -> false;
        };
        boolean control = special == ShadowSpecial.PROVOKING_ROAR || special == ShadowSpecial.RAMPART_CHARGE;
        boolean ranged = soldier.role() == ShadowRole.ARCHER;
        if (definition != null) {
            ranged |= definition.combat().stance() == HunterDefinition.Stance.CASTER &&
                definition.combat().preferredRange() > 3 && !definition.combat().spells().isEmpty();
            ranged |= definition.weapon().flatMap(BuiltInRegistries.ITEM::getOptional)
                .filter(ProjectileWeaponItem.class::isInstance).isPresent();
            guard |= definition.combat().offhand().filter(id -> id.equals(ResourceLocation.withDefaultNamespace("shield"))).isPresent();
            for (var entry : definition.combat().spells()) {
                var spell = registries.registry(SGRegistries.SPELL).flatMap(registry -> registry.getOptional(entry.spell().location()));
                if (spell.isEmpty()) continue;
                SpellEffect effect = spell.get().effect();
                ranged |= effect instanceof ProjectileEffect || effect instanceof BeamEffect;
                area |= effect instanceof ZoneEffect || effect instanceof EruptionEffect;
                control |= effect instanceof GravityEffect || effect instanceof OvergrowthEffect || effect instanceof TauntEffect;
                support |= effect instanceof BarrierEffect;
            }
        }
        if (guard) return new Profile(special, true, ranged, support, mobile, area, control,
            ranged ? "Смешанный бой, защита" : "Ближний бой, защита", "Передняя линия",
            special.shield() > 0 ? "Особый навык даёт щит." : "Роль или навык подходит для прикрытия.", 1);
        if (ranged || support) return new Profile(special, false, ranged, support, mobile, area, control,
            ranged ? "Дальний бой" : "Поддержка", "Задняя линия",
            special == ShadowSpecial.WAR_CRY ? "Боевой клич усиливает ближайшие тени." :
            ranged ? "Роль или форма тени позволяет атаковать с расстояния." : "Особый навык рассчитан на поддержку.", 3);
        String style = definition != null ? "Ближний бой" :
            origin.getNamespace().equals("minecraft") ? "Предположительно ближний бой" : "Нет данных об обычных атаках";
        return new Profile(special, false, false, false, mobile, area, control, style, "Ударная группа",
            mobile || area || control ? "Особый навык подходит для рывка, контроля или атаки по группе." :
            "Рекомендация основана на боевой роли и особом навыке.", 2);
    }

    private static HunterDefinition definition(RegistryAccess registries, ResourceLocation origin, ResourceLocation identity) {
        if (registries == null || identity == null) return null;
        if (!origin.getNamespace().equals("monarchslegacy")) return null;
        if (origin.getPath().equals("magic_beast")) {
            return registries.registry(SGRegistries.MAGIC_BEAST).map(registry -> {
                if (!identity.getPath().endsWith("_shadow")) {
                    var shadow = registry.get(identity.withSuffix("_shadow"));
                    if (shadow != null) return shadow;
                }
                return registry.get(identity);
            }).orElse(null);
        }
        if (origin.getPath().equals("hunter")) {
            ResourceLocation form = identity.withPath(ShadowBodies.HUNTER_SHADOWS.getOrDefault(identity.getPath(), identity.getPath()));
            return registries.registry(SGRegistries.HUNTER).map(registry -> registry.get(form)).orElse(null);
        }
        return null;
    }
}

