package local.seoulvisuals.mixin;

import com.monarchslegacy.worldgen.city.seoul.SeoulNetPiece;
import local.seoulvisuals.SeoulDressing;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SeoulNetPiece.class, remap = false)
abstract class SeoulNetPieceMixin {
    @Inject(method = "postProcess", at = @At(value = "RETURN", ordinal = 1))
    private void seoulvisuals$afterPaint(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                        RandomSource random, BoundingBox bounds, ChunkPos chunk, BlockPos pivot,
                                        CallbackInfo callback) {
        SeoulNetPiece piece = (SeoulNetPiece) (Object) this;
        if (piece.design() == 3 && SeoulDressing.enabled(level)) {
            SeoulDressing.decorate(level, piece.plan().net(), bounds, chunk, piece.getBoundingBox());
        }
    }
}
