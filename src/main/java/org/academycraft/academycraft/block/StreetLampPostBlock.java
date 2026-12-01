package org.academycraft.academycraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Academy City street lamp pole (wind-generator styling: white octagonal pole, dark bands). Stack posts and
 * cap them with a {@link StreetLampBlock}. {@link #BASE} (plinth) is automatic: on when the block below
 * isn't another post.
 */
public class StreetLampPostBlock extends Block {

    public static final BooleanProperty BASE = BooleanProperty.create("base");

    private static final VoxelShape POLE = Block.box(6, 0, 6, 10, 16, 10);
    private static final VoxelShape WITH_BASE = Shapes.or(POLE, Block.box(4, 0, 4, 12, 4, 12));

    public StreetLampPostBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BASE, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BASE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BASE, !isPost(context.getLevel().getBlockState(context.getClickedPos().below())));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN) {
            return state.setValue(BASE, !isPost(neighbor));
        }
        return state;
    }

    private static boolean isPost(BlockState state) {
        return state.getBlock() instanceof StreetLampPostBlock;
    }

    /** Thin pole: vanilla would call it walkable (not a full cube) and mobs would path into it and get stuck. */
    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BASE) ? WITH_BASE : POLE;
    }
}
