package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Classroom blackboard (2026-11-15): a thin board hung on the wall behind it. Boards join into one big board: the
 * wooden frame (top) and the chalk tray (bottom) only show where there is no board above / below, and the side
 * frame only where there is none to the left / right. FACING = the way the board looks. Using one inside a school
 * lot opens that school's exam (theory courses, 2026-12-01).
 */
public class BlackboardBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<BlackboardBlock> CODEC = simpleCodec(BlackboardBlock::new);
    public static final BooleanProperty UP = BlockStateProperties.UP, DOWN = BlockStateProperties.DOWN;
    /** Board continues to the viewer's left / right. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");

    public BlackboardBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(UP, false).setValue(DOWN, false).setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, UP, DOWN, LEFT, RIGHT);
    }

    /** Recomputes the joins from the neighbours (same block, same facing). */
    public static BlockState connect(BlockState st, BlockGetter level, BlockPos pos) {
        Direction f = st.getValue(FACING);
        Direction left = f.getClockWise(); // the viewer faces -f; their left is f rotated clockwise
        return st.setValue(UP, same(level, pos.above(), f)).setValue(DOWN, same(level, pos.below(), f))
                .setValue(LEFT, same(level, pos.relative(left), f)).setValue(RIGHT, same(level, pos.relative(left.getOpposite()), f));
    }

    private static boolean same(BlockGetter level, BlockPos p, Direction f) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof BlackboardBlock && s.getValue(FACING) == f;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        BlockState st = defaultBlockState().setValue(FACING, facing);
        return st.canSurvive(context.getLevel(), context.getClickedPos()) ? connect(st, context.getLevel(), context.getClickedPos()) : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction back = state.getValue(FACING).getOpposite();
        return level.getBlockState(pos.relative(back)).isFaceSturdy(level, pos.relative(back), state.getValue(FACING));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return connect(state, level, pos);
    }

    /** Using a classroom board offers its school's exam (SchoolService), to that school's students. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            org.academycraft.academycraft.contract.SchoolService.offerAtBlackboard(sp, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> Block.box(0, 0, 0, 16, 16, 1.5);
            case WEST -> Block.box(14.5, 0, 0, 16, 16, 16);
            case EAST -> Block.box(0, 0, 0, 1.5, 16, 16);
            default -> Block.box(0, 0, 14.5, 16, 16, 16);
        };
    }
}
