package org.academycraft.academycraft.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.SlidingGateBlockEntity;

/**
 * Big multi-panel gates (user request): touching panels of the same type form ONE gate that opens/closes together.
 * Drawn by {@code client.renderer.SlidingGateRenderer} with an animation: {@link #vertical} gates roll up like a
 * shutter into their top edge (steel Security Gate); horizontal ones split in the middle and slide to the sides
 * (Glass Door). Open = no collision (a thin top sliver stays targetable to close it again).
 */
public abstract class SlidingGateBlock extends BaseEntityBlock {

    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final int MAX_PANELS = 96;
    private static final VoxelShape OPEN_TARGET = Block.box(0, 15, 0, 16, 16, 16);

    private final boolean vertical;

    protected SlidingGateBlock(Properties properties, boolean vertical) {
        super(properties);
        this.vertical = vertical;
        registerDefaultState(stateDefinition.any().setValue(OPEN, false));
    }

    public boolean isVertical() {
        return vertical;
    }

    protected abstract SoundEvent openSound();

    protected abstract SoundEvent closeSound();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED; // the renderer animates the panel
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? OPEN_TARGET : Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SlidingGateBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.SLIDING_GATE.get(),
                level.isClientSide ? SlidingGateBlockEntity::clientTick : SlidingGateBlockEntity::serverTick);
    }

    /** Opens/closes every panel of this gate (same block type, touching). */
    public static void setGate(Level level, BlockPos start, boolean open) {
        BlockState first = level.getBlockState(start);
        if (!(first.getBlock() instanceof SlidingGateBlock gate)) {
            return;
        }
        boolean changed = false;
        for (BlockPos p : connected(level, start)) {
            BlockState s = level.getBlockState(p);
            if (s.getValue(OPEN) != open) {
                level.setBlock(p, s.setValue(OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_NEIGHBORS);
                changed = true;
            }
        }
        if (changed) {
            level.playSound(null, start, open ? gate.openSound() : gate.closeSound(), SoundSource.BLOCKS, 1.0f, 0.8f);
        }
    }

    public static List<BlockPos> connected(BlockGetter level, BlockPos start) {
        Block type = level.getBlockState(start).getBlock();
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && out.size() < MAX_PANELS) {
            BlockPos p = queue.poll();
            if (level.getBlockState(p).getBlock() != type) {
                continue;
            }
            out.add(p);
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return out;
    }
}
