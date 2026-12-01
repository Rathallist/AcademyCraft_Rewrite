package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.MetalFormerBlockEntity;
import org.academycraft.academycraft.block.entity.ModBlockEntities;

/**
 * Mirrors {@code cn.academy.block.block.BlockMetalFormer}, including its horizontal facing (the
 * original's blockstate JSON maps north=0, east=90, south=180, west=270, matching vanilla's own
 * {@link HorizontalDirectionalBlock#FACING} convention exactly).
 */
public class MetalFormerBlock extends BaseEntityBlock {

    public static final MapCodec<MetalFormerBlock> CODEC = simpleCodec(MetalFormerBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public MetalFormerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MetalFormerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.METAL_FORMER.get(), MetalFormerBlockEntity::tick);
    }

    // Vanilla containers (chests, furnaces) all spill their inventory on removal via
    // Containers.dropContents -- this block never did, since its inventory is a NeoForge
    // ItemStackHandler, not a vanilla Container, so items just vanished with the block entity.
    // The state.is(newState.getBlock()) guard matches AbilityDeveloperBlock/MatrixBlock's own
    // onRemove: only fires on a genuine removal, not e.g. a rotate/mirror state change.
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MetalFormerBlockEntity blockEntity) {
            BlockEntityDrops.dropContents(level, pos, blockEntity.getInventory());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof MetalFormerBlockEntity blockEntity) {
            player.openMenu((MenuProvider) blockEntity, pos);
        }
        return InteractionResult.CONSUME;
    }
}
