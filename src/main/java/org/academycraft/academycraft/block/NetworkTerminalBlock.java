package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.contract.ContractService;
import org.academycraft.academycraft.item.ModDataComponents;

/**
 * Academy City Network Terminal (Phase 4): the public access point in each working city (Endymion tower lobby).
 * Use it (with a Data Terminal installed) to link that city's network and install the Contract app; use it while
 * holding a Sealed Package to deliver it. Works wherever it stands inside a working city, so a hand-placed one in
 * an older city works too.
 */
public class NetworkTerminalBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<NetworkTerminalBlock> CODEC = simpleCodec(NetworkTerminalBlock::new);

    public NetworkTerminalBlock(Properties properties) {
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

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.has(ModDataComponents.DELIVERY.get())) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ContractService.deliver(sp, pos, stack);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            ContractService.useTerminal(sp, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
