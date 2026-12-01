package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Academy City street lamp head: top of the pole with an arm reaching ~1.75 blocks toward {@link #FACING}
 * (over the road) and a glowing diffuser underneath. Light 15 at the pole. The arm is visual only (the hitbox
 * is the pole segment), like vanilla's overhanging models.
 */
public class StreetLampBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<StreetLampBlock> CODEC = simpleCodec(StreetLampBlock::new);
    private static final VoxelShape SHAPE = Block.box(5.5, 0, 5.5, 10.5, 12, 10.5);

    public StreetLampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** The arm points the way the player is looking (toward the road when placed from the sidewalk). */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    /** Thin pole: vanilla would call it walkable (not a full cube) and mobs would path into it and get stuck. */
    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
