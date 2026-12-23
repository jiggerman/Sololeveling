package local.seoulvisuals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class DetailBlock extends Block {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty LIT = BlockStateProperties.LIT;

    enum Kind {
        WALL(0, false), FLOOR(0, true), ENTRY_LIGHT(12, false), WINDOW_LIGHT(8, true);

        final int light;
        final boolean floor;

        Kind(int light, boolean floor) {
            this.light = light;
            this.floor = floor;
        }
    }

    private final Kind kind;
    private final VoxelShape[] outline = new VoxelShape[4];

    DetailBlock(Kind kind, int x0, int y0, int z0, int x1, int y1, int z1, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
        outline[Direction.NORTH.get2DDataValue()] = box(x0, y0, z0, x1, y1, z1);
        outline[Direction.EAST.get2DDataValue()] = box(16-z1, y0, x0, 16-z0, y1, x1);
        outline[Direction.SOUTH.get2DDataValue()] = box(16-x1, y0, 16-z1, 16-x0, y1, 16-z0);
        outline[Direction.WEST.get2DDataValue()] = box(z0, y0, 16-x1, z1, y1, 16-x0);
    }

    BlockState facing(Direction direction) {
        return defaultBlockState().setValue(FACING, direction);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (kind.floor) {
            return facing(context.getHorizontalDirection().getOpposite());
        }
        for (Direction towardSupport : context.getNearestLookingDirections()) {
            if (towardSupport.getAxis().isHorizontal()) {
                BlockState state = facing(towardSupport.getOpposite());
                if (state.canSurvive(context.getLevel(), context.getClickedPos())) return state;
            }
        }
        return null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction supportSide = supportSide(state);
        BlockPos support = pos.relative(supportSide);
        return level.getBlockState(support).isFaceSturdy(level, support, supportSide.getOpposite());
    }

    Direction supportSide(BlockState state) {
        return kind.floor ? Direction.DOWN : state.getValue(FACING).getOpposite();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return side == supportSide(state) && !state.canSurvive(level, pos)
            ? Blocks.AIR.defaultBlockState() : super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return outline[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    void start(LevelAccessor level, BlockPos pos, long seed) {
        if (kind.light > 0) level.scheduleTick(pos, this, LightSchedule.delay(seed, pos));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (level instanceof ServerLevel server && !old.is(this)) start(server, pos, server.getSeed());
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (kind.light == 0) return;
        boolean on = LightSchedule.lit(level.getDayTime(), level.getSeed(), pos, kind == Kind.WINDOW_LIGHT);
        if (on != state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, on), Block.UPDATE_CLIENTS);
        start(level, pos, level.getSeed());
    }
}
