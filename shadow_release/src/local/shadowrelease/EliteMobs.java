package local.shadowrelease;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.minecraft.world.damagesource.DamageTypes;

public final class EliteMobs {
    private static final String TAG = "shadowrelease.elite.";
    private static final String NAMED = "shadowrelease.elite_named";
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("shadowrelease", "elite");

    public enum Kind {
        KNIGHT("knight", 1.8, 1.25, 1.08, 1.2, .15),
        MAGE("mage", 1.5, 1, 1.05, 1, 0),
        CENTIPEDE("centipede", 1.7, 1.2, 1.12, 1, .15),
        BERSERKER("berserker", 1.35, 1.35, 1.15, 1, 0),
        GUARD("guard", 2, 1.1, .9, 1.3, 0),
        HUNTER("hunter", 1.25, 1.15, 1.2, 1, 0),
        COMMANDER("commander", 2.2, 1.25, 1.05, 1.2, 0);

        final String tag;
        final double health, attack, speed, armor, knockback;
        Kind(String id, double health, double attack, double speed, double armor, double knockback) {
            this.tag = TAG + id;
            this.health = health;
            this.attack = attack;
            this.speed = speed;
            this.armor = armor;
            this.knockback = knockback;
        }
    }

    public static boolean elite(LivingEntity mob) {
        for (String tag : mob.getTags()) if (tag.startsWith(TAG)) return true;
        return false;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            var source = event.getSource();
            if (source.is(DamageTypes.INDIRECT_MAGIC) && source.getEntity() instanceof LivingEntity mage
                    && mage.level() instanceof ServerLevel && mage.getTags().contains(Kind.MAGE.tag))
                event.setAmount(event.getAmount() * 1.2f);
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity mob && elite(mob)) {
                for (Kind kind : Kind.values()) {
                    if (mob.getTags().contains(kind.tag)) {
                        modify(mob, kind);
                        break;
                    }
                }
            }
        });
        // ExtractionService reads the corpse's live attributes and name.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (LivingDeathEvent event) -> {
            LivingEntity mob = event.getEntity();
            if (!(mob.level() instanceof ServerLevel) || !elite(mob)) return;
            for (var type : java.util.List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE,
                    Attributes.MOVEMENT_SPEED, Attributes.ARMOR, Attributes.KNOCKBACK_RESISTANCE)) {
                var attribute = mob.getAttribute(type);
                if (attribute != null) attribute.removeModifier(ID);
            }
            for (Kind kind : Kind.values()) mob.removeTag(kind.tag);
            if (mob.removeTag(NAMED)) mob.setCustomName(null);
        });
    }

    public static void promote(LivingEntity mob, Kind kind) {
        if (elite(mob) || !mob.addTag(kind.tag)) return;
        modify(mob, kind);
        mob.setHealth(mob.getMaxHealth());
        if (!mob.hasCustomName()) {
            mob.setCustomName(Component.translatable(kind.tag, mob.getName().copy()).withStyle(ChatFormatting.GOLD));
            mob.addTag(NAMED);
        }
        if (mob.level() instanceof ServerLevel level)
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, mob.getX(), mob.getY()+1, mob.getZ(), 9, .5, .6, .5, .1);
    }

    private static void modify(LivingEntity mob, Kind kind) {
        bonus(mob, Attributes.MAX_HEALTH, kind.health - 1, false);
        bonus(mob, Attributes.ATTACK_DAMAGE, kind.attack - 1, false);
        bonus(mob, Attributes.MOVEMENT_SPEED, kind.speed - 1, false);
        bonus(mob, Attributes.ARMOR, kind.armor - 1, false);
        bonus(mob, Attributes.KNOCKBACK_RESISTANCE, kind.knockback, true);
    }

    private static void bonus(LivingEntity mob, Holder<Attribute> type, double amount, boolean flat) {
        var attr = mob.getAttribute(type);
        if (attr == null || amount == 0 || attr.getModifier(ID) != null) return;
        attr.addTransientModifier(new AttributeModifier(ID, amount, flat
            ? AttributeModifier.Operation.ADD_VALUE : AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
