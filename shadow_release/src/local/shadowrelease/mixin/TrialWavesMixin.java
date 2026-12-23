package local.shadowrelease.mixin;

import com.monarchslegacy.core.dungeon.*;
import com.monarchslegacy.core.dungeon.trial.*;
import com.monarchslegacy.core.gate.GateSavedData;
import com.monarchslegacy.core.spell.SpellService;
import java.util.*;
import local.shadowrelease.*;
import local.shadowrelease.EncounterRules.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TrialDirector.class, remap = false)
public abstract class TrialWavesMixin {
    @Shadow @Final private static Map<UUID, Object> TRIALS;
    @Shadow private static boolean roomLoaded(ServerLevel level, DungeonBlueprint.Room room) { throw new AssertionError(); }
    @Unique private static final Map<TrialMachine, TrialProgress> shadowrelease$progress = new WeakHashMap<>();

    @Redirect(method = "step", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/dungeon/trial/TrialMachine;step(JDI)Ljava/util/List;"))
    private static List<TrialMachine.Event> shadowrelease$trialEvents(TrialMachine machine, long tick, double hp, int alive) {
        var events = machine.step(tick, hp, alive);
        if (!SpawnSupport.ENABLED || machine.phase() != TrialMachine.Phase.SURVIVAL
                || machine.rules().endureSeconds() != 420 || machine.rules().surviveSeconds() != 180) return events;
        var progress = shadowrelease$progress.computeIfAbsent(machine, key -> new TrialProgress());
        progress.updateBudget(machine.rules(), machine.seconds(tick));
        events.removeIf(event -> event instanceof TrialMachine.Event.Wave);
        return events;
    }

    @Redirect(method = "account", at = @At(value = "INVOKE",
        target = "Lcom/monarchslegacy/core/dungeon/trial/TrialMachine;defeated(Lcom/monarchslegacy/core/dungeon/trial/TrialMachine$Kind;)V"))
    private static void shadowrelease$trialCredit(TrialMachine machine, TrialMachine.Kind kind) {
        var progress = shadowrelease$progress.get(machine);
        if (progress == null || progress.credit(machine, kind)) machine.defeated(kind);
    }

    @Inject(method = "tick", at = @At("RETURN"), cancellable = true)
    private static void shadowrelease$trialWaves(MinecraftServer server, ServerLevel level, GateSavedData data,
            DungeonBlueprint blueprint, DungeonInstance instance, DungeonBlueprint.Room room,
            List<ServerPlayer> present, CallbackInfoReturnable<DungeonInstance> ci) {
        if (!(TRIALS.get(instance.id()) instanceof TrialAccess trial)) return;
        var machine = trial.shadowrelease$machine();
        var progress = shadowrelease$progress.get(machine);
        if (progress == null || machine.phase() != TrialMachine.Phase.SURVIVAL) return;
        ServerPlayer player = server.getPlayerList().getPlayer(trial.shadowrelease$owner());
        if (player == null || player.level() != level || player.isCreative() || player.isSpectator()) return;
        int elapsed = machine.seconds(level.getGameTime());
        var wave = DungeonWaves.trial(elapsed);
        long tick = elapsed * 20L;
        if (!roomLoaded(level, room)) return;
        var current = ci.getReturnValue();
        var state = current.room(room.index());
        var members = new ArrayList<>(state.wave());
        progress.collect(members, trial.shadowrelease$kinds(), wave.maxAlive());
        var rules = machine.rules().waves();
        var random = level.getRandom();
        boolean warn = progress.clock.advance(tick, elapsed, wave, members.size(), 4, false, random::nextInt,
                (mage, elite, ambush, index, space) -> {
            BlockPos pos = TrialProgress.choose(room, level, player, ambush, mage);
            if (pos == null || !progress.roomFor(level, pos)) return 0;
            var type = mage ? rules.leader() : rules.escort();
            float yaw = (float)Math.toDegrees(Math.atan2(pos.getX()+.5-player.getX(), player.getZ()-pos.getZ()-.5));
            LivingEntity mob = DungeonDirector.spawnCreature(level, type.entity(), type.nbt(), pos, yaw, current.level(), true);
            if (mob == null) return 0;
            mob.addTag(TrialDirector.TRIAL_TAG);
            trial.shadowrelease$kinds().put(mob.getUUID(), mage ? TrialMachine.Kind.LEADER : TrialMachine.Kind.ESCORT);
            members.add(mob.getUUID());
            progress.count(null);
            if (index == 0) progress.leader = null;
            if (mage) {
                progress.leader = mob.getUUID();
                progress.registerMage(mob, room.bounds());
            }
            else if (progress.leader != null && level.getEntity(progress.leader) instanceof LivingEntity leader
                    && leader.isAlive()) SpellService.bind(leader, mob);
            if (elite) EliteMobs.promote(mob, mage ? EliteMobs.Kind.MAGE : EliteMobs.Kind.KNIGHT);
            return 1;
        });
        if (warn) SpawnSupport.warn(player, false);
        if (members.size() == state.wave().size()) return;
        var updated = current.withRoom(state.with(state.status(), members));
        data.replaceInstance(updated);
        DungeonDirector.provoke(level, members, List.of(player));
        ci.setReturnValue(updated);
    }
}
