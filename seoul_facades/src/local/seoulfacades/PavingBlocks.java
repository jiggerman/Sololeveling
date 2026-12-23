package local.seoulfacades;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.neoforged.neoforge.registries.DeferredRegister;

final class PavingBlocks {
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SeoulFacades.ID);

    static {
        BLOCKS.register("granite_curb", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_ANDESITE)));
        BLOCKS.register("tactile_warning", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE)));
        BLOCKS.register("tactile_guide", () -> new DirectionalPaving(BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE)));
        BLOCKS.register("granite_border", () -> new DirectionalPaving(BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE)));
        BLOCKS.register("road_arrow", () -> new DirectionalPaving(BlockBehaviour.Properties.ofFullCopy(Blocks.GRAY_CONCRETE)));
    }

    private PavingBlocks() {}

    private static final class DirectionalPaving extends HorizontalDirectionalBlock {
        private static final MapCodec<DirectionalPaving> CODEC = simpleCodec(DirectionalPaving::new);

        DirectionalPaving(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected MapCodec<DirectionalPaving> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }
}
