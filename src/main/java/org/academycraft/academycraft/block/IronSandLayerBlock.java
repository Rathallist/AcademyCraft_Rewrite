package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * A thin, stackable carpet of magnetic iron sand -- the "portable sand" for
 * {@code IronSandManipulationSkill}/{@code IronSandSwordArmySkill} (real user design, 2026-11-11:
 * "a new custom block akin to snow carpet that would be made from iron"). Laid down by throwing an
 * {@code iron_sand_jar}; each skill draw strips one {@link #LAYERS} level (see
 * {@code IronSandSources}).
 * <p>
 * Deliberately its own {@link Block}, NOT a {@code SnowLayerBlock} subclass: vanilla snow's
 * {@code randomTick} melts it under block light, which would make a torch erase iron sand. Shape,
 * support and stacking logic are otherwise copied from vanilla snow (same 2px-per-layer collision,
 * needs a sturdy top face below, stacks when placed onto itself).
 * <p>
 * Loot table drops NOTHING, deliberately: a jar costs 4 iron powder and lays up to 9 layers, so any
 * per-layer drop would be an iron dupe. Shovel-mineable via {@code data/minecraft/tags/block/
 * mineable/shovel.json} (this project's earlier lesson: no tag, no proper tool speed).
 */
public final class IronSandLayerBlock extends Block {

    public static final MapCodec<IronSandLayerBlock> CODEC = simpleCodec(IronSandLayerBlock::new);
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final int MAX_LAYERS = 8;

    private static final VoxelShape[] SHAPES = new VoxelShape[]{
            Block.box(0, 0, 0, 16, 0, 16),
            Block.box(0, 0, 0, 16, 2, 16),
            Block.box(0, 0, 0, 16, 4, 16),
            Block.box(0, 0, 0, 16, 6, 16),
            Block.box(0, 0, 0, 16, 8, 16),
            Block.box(0, 0, 0, 16, 10, 16),
            Block.box(0, 0, 0, 16, 12, 16),
            Block.box(0, 0, 0, 16, 14, 16),
            Block.box(0, 0, 0, 16, 16, 16)
    };

    public IronSandLayerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return type == PathComputationType.LAND && state.getValue(LAYERS) < 5;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        if (below.is(this)) {
            return below.getValue(LAYERS) == MAX_LAYERS;
        }
        return !below.is(Blocks.BARRIER) && Block.isFaceFull(below.getCollisionShape(level, pos.below()), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        int layers = state.getValue(LAYERS);
        if (context.getItemInHand().is(asItem()) && layers < MAX_LAYERS) {
            return !context.replacingClickedOnBlock() || context.getClickedFace() == Direction.UP;
        }
        return layers == 1;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        if (existing.is(this)) {
            return existing.setValue(LAYERS, Math.min(MAX_LAYERS, existing.getValue(LAYERS) + 1));
        }
        return super.getStateForPlacement(context);
    }

    /** Adds one layer at {@code pos} (placing a fresh 1-layer block if the cell is replaceable and
     *  supported) -- used by {@code IronSandJarEntity}'s splash. Returns whether anything was added. */
    public boolean addLayer(LevelAccessor level, BlockPos pos) {
        BlockState existing = level.getBlockState(pos);
        if (existing.is(this)) {
            int layers = existing.getValue(LAYERS);
            if (layers >= MAX_LAYERS) {
                return false;
            }
            return level.setBlock(pos, existing.setValue(LAYERS, layers + 1), Block.UPDATE_ALL);
        }
        BlockState fresh = defaultBlockState();
        if (existing.canBeReplaced() && existing.getFluidState().isEmpty() && fresh.canSurvive(level, pos)) {
            return level.setBlock(pos, fresh, Block.UPDATE_ALL);
        }
        return false;
    }
}
