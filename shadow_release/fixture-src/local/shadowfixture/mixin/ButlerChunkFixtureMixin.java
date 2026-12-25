package local.shadowfixture.mixin;

import com.monarchslegacy.core.gate.SGDimensions;
import local.shadowfixture.ButlerFaults;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class ButlerChunkFixtureMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
    private void shadowfixture$hideChunk(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
        if (Boolean.getBoolean("shadowrelease.fixture.butler") && ButlerFaults.hidden(x, z)
            && SGDimensions.isResidence(level)) cir.setReturnValue(null);
    }
}
