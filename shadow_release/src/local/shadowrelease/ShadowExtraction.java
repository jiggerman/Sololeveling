package local.shadowrelease;

import com.monarchslegacy.SGConfig;
import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.core.extraction.ExtractableState;
import com.monarchslegacy.core.extraction.ExtractionHandler;
import com.monarchslegacy.core.extraction.ExtractionRules;
import com.monarchslegacy.core.extraction.ExtractionService;
import com.monarchslegacy.core.progression.JobChangeService;
import com.monarchslegacy.core.shadow.SGTags;
import com.monarchslegacy.core.shadow.Shadows;
import com.monarchslegacy.core.stat.StatService;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ShadowExtraction {
    public record Candidate(int entityId, UUID uuid, long expiresAt, int attempts, float maxHealth,
                            double mana, double chance) {}

    private record Selection(ServerPlayer player, LivingEntity body) {}

    private static final ThreadLocal<Selection> SELECTION = new ThreadLocal<>();

    public static List<Candidate> candidates(ServerPlayer player) {
        var progression = SGAttachments.progression(player);
        if (!player.isAlive() || player.isSpectator() || !progression.isAwakened() || !progression.isPlayer()
            || !JobChangeService.raisesShadows(progression)) return List.of();
        var profile = ExtractionHandler.profile(player).orElse(null);
        if (profile == null) return List.of();

        double range = SGConfig.EXTRACTION_RANGE.get();
        double will = StatService.raw(progression, player.registryAccess(), profile.willStat());
        var killer = ExtractionHandler.killer(player);
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
            body -> eligible(player, body, range)).stream().map(body -> {
                ExtractableState state = SGAttachments.extractable(body);
                float health = body.getMaxHealth();
                boolean fated = body.getTags().contains(ExtractionService.FATED_TAG);
                double chance = ExtractionRules.chance(profile, killer, fated, will, progression.level(), health);
                return new Candidate(body.getId(), body.getUUID(), state.expiresAtGameTime(), state.remainingAttempts(),
                    health, profile.manaFor(health), chance);
            }).toList();
    }

    public static void attempt(ServerPlayer player, int entityId, UUID uuid) {
        if (!player.isAlive() || player.isSpectator()
            || !(player.serverLevel().getEntity(uuid) instanceof LivingEntity body)
            || body.getId() != entityId || !eligible(player, body, SGConfig.EXTRACTION_RANGE.get())) return;

        Vec3 eye = player.getEyePosition();
        if (!clearLine(player.level(), player, eye, center(body, body.position()))
            || !clearLine(player.level(), player, eye, anchor(body, body.position()))) return;

        // Only the synchronous stock extraction for this player sees the selected body.
        Selection previous = SELECTION.get();
        SELECTION.set(new Selection(player, body));
        try {
            ExtractionService.arise(player);
        } finally {
            if (previous == null) SELECTION.remove();
            else SELECTION.set(previous);
        }
    }

    public static LivingEntity selected(ServerPlayer player) {
        Selection scope = SELECTION.get();
        return scope != null && scope.player() == player ? scope.body() : null;
    }

    private static boolean eligible(ServerPlayer player, LivingEntity body, double range) {
        if (body == player || body.isRemoved() || !body.hasData(SGAttachments.EXTRACTABLE) || !dead(body)
            || body.getType().is(SGTags.EXTRACTION_BLACKLIST) || Shadows.isShadow(body)) return false;
        ExtractableState state = SGAttachments.extractable(body);
        return state.isActive(body.level().getGameTime()) && state.isOwnedBy(player.getUUID())
            && inRange(player.getEyePosition(), center(body, body.position()), range);
    }

    private static boolean dead(LivingEntity body) {
        // Monarchs Legacy also accepts the dragon during its dying flight.
        return !body.isAlive() || body instanceof EnderDragon dragon
            && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING;
    }

    public static Vec3 center(LivingEntity body, Vec3 position) {
        return position.add(0, body.getBbHeight() * 0.5, 0);
    }

    public static Vec3 anchor(LivingEntity body, Vec3 position) {
        return position.add(0, body.getBbHeight() * 0.6 + 0.2, 0);
    }

    public static boolean inRange(Vec3 eye, Vec3 center, double range) {
        double distance = center.distanceTo(eye);
        return distance >= 1.0E-4 && distance <= range;
    }

    public static boolean clearLine(Level level, LivingEntity viewer, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer))
            .getType() == HitResult.Type.MISS;
    }

    private ShadowExtraction() {}
}
