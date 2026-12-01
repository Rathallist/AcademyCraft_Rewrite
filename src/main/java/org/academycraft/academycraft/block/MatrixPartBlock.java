package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.MatrixPartBlockEntity;

/**
 * One of the 7 non-master positions of the {@link MatrixBlock} multiblock. Right-clicking a part
 * opens the same menu as the master — {@link MatrixBlock#openMenu} resolves part->master itself.
 */
public class MatrixPartBlock extends BaseEntityBlock {

    public static final MapCodec<MatrixPartBlock> CODEC = simpleCodec(MatrixPartBlock::new);

    public MatrixPartBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MatrixPartBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        MatrixBlock.openMenu(level, pos, player);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MatrixPartBlockEntity part
                && part.getMasterPos() != null) {
            MatrixBlock.breakStructure(level, part.getMasterPos());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
