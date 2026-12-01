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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.WindGenPartBlockEntity;
import org.academycraft.academycraft.item.ModItems;

/**
 * Shared non-master position for both {@link WindGenBaseBlock} (1 part at {@code (0,1,0)}) and
 * {@link WindGenMainBlock} (2 parts at {@code (0,0,-1)}/{@code (0,0,1)}) -- mirrors the original's
 * {@code BlockWindGenBase}/{@code BlockWindGenMain} shared {@code addSubBlock} sub-positions. One
 * block class covers both since parts carry no tier/type-specific behavior, only a pointer back to
 * whichever master placed them (same reasoning as {@code AbilityDeveloperPartBlock}, generalized one
 * step further since here even the MASTER type varies, not just a tier enum).
 * <p>
 * Right-click forwarding replicates {@code BlockWindGenBase.onBlockActivated}'s real bypass checks
 * (holding the pillar item, or sneaking, skips the GUI so the item's own placement/use can proceed)
 * -- {@code BlockWindGenMain} only has the sneaking bypass, but checking for the pillar item there
 * too is harmless (that item has no special behavior against the main block).
 */
public class WindGenPartBlock extends BaseEntityBlock {

    public static final MapCodec<WindGenPartBlock> CODEC = simpleCodec(WindGenPartBlock::new);

    public WindGenPartBlock(Properties properties) {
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
        return new WindGenPartBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (player.getMainHandItem().is(ModItems.WINDGEN_PILLAR.get()) || player.isCrouching()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof WindGenPartBlockEntity part) || part.getMasterPos() == null) {
            return InteractionResult.CONSUME;
        }
        if (level.getBlockEntity(part.getMasterPos()) instanceof MenuProvider master) {
            player.openMenu(master, part.getMasterPos());
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof WindGenPartBlockEntity part
                && part.getMasterPos() != null) {
            BlockPos masterPos = part.getMasterPos();
            if (level.getBlockState(masterPos).getBlock() instanceof WindGenBaseBlock) {
                WindGenBaseBlock.breakStructure(level, masterPos);
            } else if (level.getBlockState(masterPos).getBlock() instanceof WindGenMainBlock) {
                WindGenMainBlock.breakStructure(level, masterPos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
