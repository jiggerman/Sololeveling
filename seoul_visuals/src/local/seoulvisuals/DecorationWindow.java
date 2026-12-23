package local.seoulvisuals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

record DecorationWindow(WorldGenLevel level, BoundingBox bounds, ChunkPos chunk, BoundingBox piece) {
    boolean contains(BlockPos pos) {
        return bounds.isInside(pos) && piece.isInside(pos) && !level.isOutsideBuildHeight(pos)
            && (pos.getX() >> 4) == chunk.x && (pos.getZ() >> 4) == chunk.z;
    }

    BlockState at(BlockPos pos) {
        return contains(pos) ? level.getBlockState(pos) : Blocks.BARRIER.defaultBlockState();
    }

    boolean empty(BlockPos pos) {
        return at(pos).is(Blocks.AIR);
    }

    boolean mount(DetailBlock detail, BlockPos pos, Direction facing) {
        BlockState state = detail.facing(facing);
        BlockPos support = pos.relative(detail.supportSide(state));
        if (!empty(pos) || !contains(support) || at(support).hasBlockEntity()
            || !state.canSurvive(level, pos)) return false;
        if (!level.setBlock(pos, state, Block.UPDATE_CLIENTS)) return false;
        detail.start(level, pos, level.getSeed());
        return true;
    }

    void sign(BlockState state, BlockPos pos, BlockPos support, Component... lines) {
        if (!empty(pos) || !contains(support) || !state.canSurvive(level, pos)
            || !level.setBlock(pos, state, Block.UPDATE_CLIENTS)) return;
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = new SignText();
            for (int i = 0; i < lines.length; i++) text = text.setMessage(i, lines[i]);
            if (state.getBlock() instanceof CeilingHangingSignBlock) text = text.setHasGlowingText(true);
            // A sign in a protochunk has no Level for the normal text update packet.
            var registries = level.registryAccess();
            var encoded = SignText.DIRECT_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), text)
                .getOrThrow();
            var tag = new CompoundTag();
            tag.put("front_text", encoded);
            tag.put("back_text", encoded.copy());
            tag.putBoolean("is_waxed", true);
            sign.loadWithComponents(tag, registries);
            sign.setChanged();
        }
    }
}
