package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.MatrixBlockEntity;
import org.academycraft.academycraft.block.entity.MatrixPartBlockEntity;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.block.BlockMatrix} — a 2×2×2, 8-position multiblock (1 master +
 * 7 subs). Same placement/breaking pattern as {@link AbilityDeveloperBlock}; offsets from
 * {@code BlockMatrix.java:31-38}.
 */
public class MatrixBlock extends BaseEntityBlock {

    public static final MapCodec<MatrixBlock> CODEC = simpleCodec(MatrixBlock::new);

    public static final BlockPos[] PART_OFFSETS = {
            new BlockPos(0, 0, 1),
            new BlockPos(1, 0, 1),
            new BlockPos(1, 0, 0),
            new BlockPos(0, 1, 0),
            new BlockPos(0, 1, 1),
            new BlockPos(1, 1, 1),
            new BlockPos(1, 1, 0),
    };

    public MatrixBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MatrixBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }

        for (BlockPos offset : PART_OFFSETS) {
            if (!level.getBlockState(pos.offset(offset)).canBeReplaced()) {
                level.destroyBlock(pos, true);
                return;
            }
        }

        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = pos.offset(offset);
            level.setBlockAndUpdate(target, ModBlocks.MATRIX_PART.get().defaultBlockState());
            if (level.getBlockEntity(target) instanceof MatrixPartBlockEntity part) {
                part.setMasterPos(pos);
            }
        }

        if (placer != null && level.getBlockEntity(pos) instanceof MatrixBlockEntity matrix) {
            matrix.setPlacer(placer.getUUID());
        }
    }

    // Also spills the plate/core inventory (a NeoForge ItemStackHandler, not a vanilla Container --
    // vanilla's own Containers.dropContents doesn't apply, so nothing did this before) on genuine
    // removal, same guard/reasoning as the multiblock-part cleanup already here.
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            removeParts(level, pos);
            if (level.getBlockEntity(pos) instanceof MatrixBlockEntity matrix) {
                BlockEntityDrops.dropContents(level, pos, matrix.getInventory());
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static void removeParts(Level level, BlockPos masterPos) {
        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = masterPos.offset(offset);
            if (level.getBlockState(target).is(ModBlocks.MATRIX_PART.get())) {
                level.removeBlock(target, false);
            }
        }
    }

    public static void breakStructure(Level level, BlockPos masterPos) {
        if (!level.isClientSide && level.getBlockState(masterPos).is(ModBlocks.MATRIX.get())) {
            level.removeBlock(masterPos, false);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        openMenu(level, pos, player);
        return InteractionResult.CONSUME;
    }

    /** Resolves a clicked position (master or part) to the master's {@link MatrixBlockEntity}. */
    @Nullable
    public static MatrixBlockEntity resolve(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MatrixBlockEntity matrix) {
            return matrix;
        }
        if (level.getBlockEntity(pos) instanceof MatrixPartBlockEntity part && part.getMasterPos() != null
                && level.getBlockEntity(part.getMasterPos()) instanceof MatrixBlockEntity matrix) {
            return matrix;
        }
        return null;
    }

    /** Resolves {@code pos} (master or part) to the master and opens its {@link MatrixMenu}. */
    public static void openMenu(Level level, BlockPos pos, Player player) {
        MatrixBlockEntity matrix = resolve(level, pos);
        if (matrix != null) {
            player.openMenu((net.minecraft.world.MenuProvider) matrix, matrix.getBlockPos());
        }
    }
}
