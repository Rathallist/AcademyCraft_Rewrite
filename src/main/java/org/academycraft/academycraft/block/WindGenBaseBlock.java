package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.WindGenBaseBlockEntity;
import org.academycraft.academycraft.block.entity.WindGenPartBlockEntity;
import org.academycraft.academycraft.item.ModItems;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.block.BlockWindGenBase}: the master position of the wind
 * generator's base, 1 part directly above it ({@code addSubBlock(0,1,0)}). {@code WORKING} drives
 * the real {@code windgen_base}/{@code windgen_base_disabled} texture swap ({@code
 * RenderWindGenBase.drawAtOrigin}'s {@code te.isComplete() ? TEX_NORMAL : TEX_DISABLED}), same LIT-
 * style boolean-property pattern as {@link ImagFusorBlock}. {@code FACING} is purely visual here
 * (same {@code SOUTH}-reference convention as {@link WindGenMainBlock}) -- the single part is a pure
 * Y offset, unaffected by horizontal rotation, so unlike main there's no offset/obstacle-check math
 * to rotate, just the model itself.
 */
public class WindGenBaseBlock extends BaseEntityBlock {

    public static final BlockPos PART_OFFSET = new BlockPos(0, 1, 0);
    public static final BooleanProperty WORKING = BooleanProperty.create("working");
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public static final MapCodec<WindGenBaseBlock> CODEC = simpleCodec(WindGenBaseBlock::new);

    public WindGenBaseBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WORKING, false).setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(WORKING, FACING);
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
        return new WindGenBaseBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.WINDGEN_BASE.get(), WindGenBaseBlockEntity::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        BlockPos target = pos.offset(PART_OFFSET);
        if (!level.getBlockState(target).canBeReplaced()) {
            level.destroyBlock(pos, true);
            return;
        }
        level.setBlockAndUpdate(target, ModBlocks.WINDGEN_PART.get().defaultBlockState());
        if (level.getBlockEntity(target) instanceof WindGenPartBlockEntity part) {
            part.setMasterPos(pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockPos target = pos.offset(PART_OFFSET);
            if (level.getBlockState(target).is(ModBlocks.WINDGEN_PART.get())) {
                level.removeBlock(target, false);
            }
            if (level.getBlockEntity(pos) instanceof WindGenBaseBlockEntity blockEntity) {
                BlockEntityDrops.dropContents(level, pos, blockEntity.getInventory());
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Called by {@link WindGenPartBlock} when its part is broken directly. */
    public static void breakStructure(Level level, BlockPos masterPos) {
        if (!level.isClientSide && level.getBlockState(masterPos).getBlock() instanceof WindGenBaseBlock) {
            level.removeBlock(masterPos, false);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (player.getMainHandItem().is(ModItems.WINDGEN_PILLAR.get()) || player.isCrouching()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof WindGenBaseBlockEntity blockEntity) {
            player.openMenu((MenuProvider) blockEntity, pos);
        }
        return InteractionResult.CONSUME;
    }
}
