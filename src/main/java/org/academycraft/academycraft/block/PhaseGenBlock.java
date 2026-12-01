package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.PhaseGenBlockEntity;

/**
 * Mirrors {@code cn.academy.block.block.BlockPhaseGen} -- a single-variant block with no facing
 * property, matching the original's real shipped blockstate/model (a plain {@code "normal"}
 * variant, {@code block/cube_all} with {@code phase_gen.png} on every face). The original's own
 * TileEntity fields hint at an intended custom renderer ({@code RenderPhaseGen}, commented out,
 * never built) but the actual shipped asset dump never used it -- same "dead aspirational code,
 * ship what actually rendered" call as {@link ImagPhaseLiquidBlock}'s star effect being real (that
 * TODO was genuinely unbuilt) vs this block's OBJ-less cube (that fallback model is what the real
 * game showed).
 */
public class PhaseGenBlock extends BaseEntityBlock {

    public static final MapCodec<PhaseGenBlock> CODEC = simpleCodec(PhaseGenBlock::new);

    public PhaseGenBlock(Properties properties) {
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
        return new PhaseGenBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PHASE_GEN.get(), PhaseGenBlockEntity::tick);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof PhaseGenBlockEntity blockEntity) {
            BlockEntityDrops.dropContents(level, pos, blockEntity.getInventory());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof PhaseGenBlockEntity blockEntity) {
            player.openMenu((MenuProvider) blockEntity, pos);
        }
        return InteractionResult.CONSUME;
    }
}
