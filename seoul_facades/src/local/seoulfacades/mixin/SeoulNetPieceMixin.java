package local.seoulfacades.mixin;

import com.monarchslegacy.worldgen.city.DistrictPainter;
import com.monarchslegacy.worldgen.city.seoul.SeoulNetPiece;
import com.monarchslegacy.worldgen.region.RegionPlan;
import local.seoulfacades.FacadePaint;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SeoulNetPiece.class, remap = false)
abstract class SeoulNetPieceMixin {
    @Redirect(method = "postProcess(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/core/BlockPos;)V",
        at = @At(value = "INVOKE", target = "Lcom/monarchslegacy/worldgen/city/seoul/SeoulNetPiece;paint(Lcom/monarchslegacy/worldgen/city/DistrictPainter$Sink;Lcom/monarchslegacy/worldgen/region/RegionPlan;JIIII)V"),
        require = 1, allow = 1)
    private void seoulfacades$inNet(DistrictPainter.Sink sink, RegionPlan plan, long seed,
                                   int minX, int minZ, int maxX, int maxZ, WorldGenLevel level,
                                   StructureManager structures, ChunkGenerator generator, RandomSource random,
                                   BoundingBox bounds, ChunkPos chunk, BlockPos pivot) {
        var piece = (SeoulNetPiece) (Object) this;
        FacadePaint.paint(level, bounds, piece.getBoundingBox(), chunk, piece.design(),
            () -> SeoulNetPiece.paint(sink, plan, seed, minX, minZ, maxX, maxZ));
    }
}
