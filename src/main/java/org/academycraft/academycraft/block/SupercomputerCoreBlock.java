package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.SupercomputerBlockEntity;
import org.academycraft.academycraft.energy.WirelessHelper;

/**
 * The core of the Vector Manipulation supercomputer multiblock (SupercomputerBlockEntity). Right-click empty-handed =
 * status (racks / cooling / energy / range) + auto link/unlink to the nearest Node, like the Cat Engine. Right-click
 * with a Vector Choker = bind the choker to this core (ChokerItem). Front face lights up while online.
 */
public class SupercomputerCoreBlock extends BaseEntityBlock {

    public static final MapCodec<SupercomputerCoreBlock> CODEC = simpleCodec(SupercomputerCoreBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty ONLINE = BooleanProperty.create("online");

    public SupercomputerCoreBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ONLINE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ONLINE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SupercomputerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.SUPERCOMPUTER.get(), SupercomputerBlockEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        SupercomputerBlockEntity be = SupercomputerBlockEntity.at(level, pos);
        if (be == null) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            player.sendSystemMessage(Component.literal(WirelessHelper.toggleLink(level, pos, WirelessHelper.DEFAULT_LINK_RANGE)));
            return InteractionResult.CONSUME;
        }
        int working = be.getWorking();
        player.sendSystemMessage(Component.translatable("block.academycraft.supercomputer_core.status",
                Component.translatable(be.isOnline() ? "block.academycraft.supercomputer_core.online" : "block.academycraft.supercomputer_core.offline")
                        .withStyle(be.isOnline() ? ChatFormatting.AQUA : ChatFormatting.RED),
                be.getRacks(), be.getCoolers(), working,
                String.format(Locale.ROOT, "%.0f", be.getEnergy()), String.format(Locale.ROOT, "%.0f", be.drainPerTick()),
                org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.range(working),
                Math.round(org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink.cpBonusFor(working) * 100)));
        if (be.getRacks() > working) {
            player.sendSystemMessage(Component.translatable("block.academycraft.supercomputer_core.overheat", be.getRacks() - working)
                    .withStyle(ChatFormatting.GOLD));
        }
        return InteractionResult.CONSUME;
    }
}
