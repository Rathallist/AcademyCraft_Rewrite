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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.WindGenMainBlockEntity;
import org.academycraft.academycraft.block.entity.WindGenPartBlockEntity;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.block.BlockWindGenMain}: the rotor/master position, 2 parts
 * flanking it on Z at rest ({@code addSubBlock(0,0,-1)}/{@code (0,0,1)}), rotated per {@link #FACING}
 * -- the original stores a direction (its own {@code InfoBlockMulti.getDir()}, read by both
 * {@code BlockMulti.rotate} for the sub-positions and {@code TileWindGenMain.checkAreas} for the
 * obstacle scan) and rotates the model/sub-positions/obstacle-check together, which this port now
 * matches instead of the earlier "always faces one way" scope cut. {@code SOUTH} is this port's
 * reference/identity orientation (turns=0) since {@code windgen_main.obj} was authored with its
 * front/fan mount already toward {@code +Z} -- {@link #rotateXZ} turns SOUTH-&gt;WEST-&gt;NORTH-&gt;EAST
 * (clockwise viewed from above, matching blockstate {@code "y"} semantics exactly), reused identically
 * by {@link WindGenMainBlockEntity#isNoObstacle} and {@code WindGenMainBlockEntityRenderer}'s fan
 * mount/spin-axis so all 3 rotate in lockstep.
 */
public class WindGenMainBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public static final BlockPos[] PART_OFFSETS = {
            new BlockPos(0, 0, -1),
            new BlockPos(0, 0, 1),
    };

    public static final MapCodec<WindGenMainBlock> CODEC = simpleCodec(WindGenMainBlock::new);

    public WindGenMainBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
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

    /** How many 90-degree clockwise (viewed from above) turns {@code facing} is from this port's
     *  {@code SOUTH} reference orientation -- SOUTH=0, WEST=1, NORTH=2, EAST=3. */
    public static int turnsFor(Direction facing) {
        return switch (facing) {
            case SOUTH -> 0;
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    /** Rotates a local {@code (x,z)} pair {@code turns} steps clockwise (viewed from above) --
     *  verified against real {@link Direction} unit vectors: applying this to the SOUTH-reference
     *  forward vector {@code (0,1)} for {@code turnsFor(WEST)}/{@code (NORTH)}/{@code (EAST)} turns
     *  reproduces WEST's {@code (-1,0)}/NORTH's {@code (0,-1)}/EAST's {@code (1,0)} exactly. */
    public static int[] rotateXZ(int x, int z, int turns) {
        int t = ((turns % 4) + 4) % 4;
        for (int i = 0; i < t; i++) {
            int nx = -z;
            int nz = x;
            x = nx;
            z = nz;
        }
        return new int[]{x, z};
    }

    private static BlockPos rotateOffset(BlockPos offset, int turns) {
        int[] xz = rotateXZ(offset.getX(), offset.getZ(), turns);
        return new BlockPos(xz[0], offset.getY(), xz[1]);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WindGenMainBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.WINDGEN_MAIN.get(), WindGenMainBlockEntity::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        int turns = turnsFor(state.getValue(FACING));
        for (BlockPos offset : PART_OFFSETS) {
            if (!level.getBlockState(pos.offset(rotateOffset(offset, turns))).canBeReplaced()) {
                level.destroyBlock(pos, true);
                return;
            }
        }
        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = pos.offset(rotateOffset(offset, turns));
            level.setBlockAndUpdate(target, ModBlocks.WINDGEN_PART.get().defaultBlockState());
            if (level.getBlockEntity(target) instanceof WindGenPartBlockEntity part) {
                part.setMasterPos(pos);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            int turns = turnsFor(state.getValue(FACING));
            for (BlockPos offset : PART_OFFSETS) {
                BlockPos target = pos.offset(rotateOffset(offset, turns));
                if (level.getBlockState(target).is(ModBlocks.WINDGEN_PART.get())) {
                    level.removeBlock(target, false);
                }
            }
            if (level.getBlockEntity(pos) instanceof WindGenMainBlockEntity blockEntity) {
                BlockEntityDrops.dropContents(level, pos, blockEntity.getInventory());
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Called by {@link WindGenPartBlock} when one of its 2 parts is broken directly. */
    public static void breakStructure(Level level, BlockPos masterPos) {
        if (!level.isClientSide && level.getBlockState(masterPos).getBlock() instanceof WindGenMainBlock) {
            level.removeBlock(masterPos, false);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (player.isCrouching()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof WindGenMainBlockEntity blockEntity) {
            player.openMenu((MenuProvider) blockEntity, pos);
        }
        return InteractionResult.CONSUME;
    }
}
