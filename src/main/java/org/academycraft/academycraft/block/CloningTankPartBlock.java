package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The two upper positions of the vertical 1x1x3 Cloning Tank multiblock (same idea as
 * {@link AbilityDeveloperPartBlock}, but stacked straight up). Invisible -- the master's 3-block-tall
 * OBJ model covers it -- but solid. {@link #HEIGHT} (1 or 2) says how far above the master it sits, so
 * no block entity is needed to find it. Using it opens the master; breaking it breaks the whole tank.
 */
public class CloningTankPartBlock extends Block {

    public static final MapCodec<CloningTankPartBlock> CODEC = simpleCodec(CloningTankPartBlock::new);
    public static final IntegerProperty HEIGHT = IntegerProperty.create("height", 1, 2);

    public CloningTankPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HEIGHT, 1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEIGHT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    public static BlockPos masterOf(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(HEIGHT));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        BlockPos master = masterOf(pos, state);
        BlockState masterState = level.getBlockState(master);
        if (masterState.getBlock() instanceof CloningTankBlock) {
            return masterState.useWithoutItem(level, player, hitResult.withPosition(master));
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            BlockPos master = masterOf(pos, state);
            if (level.getBlockState(master).getBlock() instanceof CloningTankBlock) {
                level.destroyBlock(master, true); // Drops the tank item (and its contents) from the master.
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        BlockState master = level.getBlockState(masterOf(pos, state));
        return master.getBlock() instanceof CloningTankBlock tank ? new ItemStack(tank) : ItemStack.EMPTY;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
