package org.academycraft.academycraft.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.CloningTankBlockEntity;
import org.academycraft.academycraft.block.entity.ModBlockEntities;

/**
 * Radio Noise's Cloning Tank (user design 2026-11-11): raw meat + a Blood Sample + a long, powered
 * incubation grow a clone of the blood's owner. Two tiers share this class and one block entity
 * type: the basic tank grows level-1 clones, the {@link #isAdvanced() advanced} one level-2 clones.
 * Same facing + {@code LIT} (incubating) shape as {@link ImagFusorBlock}.
 */
public class CloningTankBlock extends BaseEntityBlock {

    public static final MapCodec<CloningTankBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.fieldOf("advanced").forGetter(CloningTankBlock::isAdvanced),
            propertiesCodec()
    ).apply(i, (advanced, props) -> new CloningTankBlock(props, advanced)));

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final boolean advanced;

    public CloningTankBlock(Properties properties, boolean advanced) {
        super(properties);
        this.advanced = advanced;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    public boolean isAdvanced() {
        return advanced;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    /** Vertical 1x1x3 multiblock: this master at the bottom, {@link CloningTankPartBlock}s above. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos above = pos.above(dy);
            if (above.getY() >= level.getMaxBuildHeight() || !level.getBlockState(above).canBeReplaced(context)) {
                return null; // Not enough room for the full tank.
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            for (int dy = 1; dy <= 2; dy++) {
                level.setBlockAndUpdate(pos.above(dy), org.academycraft.academycraft.block.ModBlocks.CLONING_TANK_PART.get()
                        .defaultBlockState().setValue(CloningTankPartBlock.HEIGHT, dy));
            }
        }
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
        return new CloningTankBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.CLONING_TANK.get(), CloningTankBlockEntity::tick);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof CloningTankBlockEntity tank) {
                BlockEntityDrops.dropContents(level, pos, tank.getInventory());
            }
            for (int dy = 1; dy <= 2; dy++) {
                BlockState above = level.getBlockState(pos.above(dy));
                if (above.getBlock() instanceof CloningTankPartBlock && above.getValue(CloningTankPartBlock.HEIGHT) == dy) {
                    level.removeBlock(pos.above(dy), false);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof CloningTankBlockEntity tank) {
            player.openMenu((MenuProvider) tank, pos);
        }
        return InteractionResult.CONSUME;
    }
}
