package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.block.BlockNode}. A single block (not a multiblock, unlike
 * Matrix/Ability Developer). The original represents its 3 tiers as one block class with a
 * {@code NodeType} metadata subtype ({@code getBlockMetadata()} picks the enum constant); this port
 * instead registers 3 distinct blocks (see {@code ModBlocks.NODE_BASIC/NODE_STANDARD/NODE_ADVANCED}),
 * each carrying its own {@link NodeTier} — modern Minecraft has no block metadata, and separate
 * registrations is the convention this whole port already uses for the original's other subtyped
 * items (e.g. the 4 ore blocks). All 3 share one {@code NodeBlockEntity} class, which reads its
 * tier back off {@code state.getBlock()} at construction.
 */
public class NodeBlock extends BaseEntityBlock {

    // Mirrors BlockNode.CONNECTED/ENERGY -- driven by NodeBlockEntity.syncBlockState(), which
    // recomputes both every tick the same way the original's TileNode.rebuildBlockState() did, and
    // only actually writes a new BlockState when a value changed.
    public static final BooleanProperty CONNECTED = BooleanProperty.create("connected");
    public static final IntegerProperty ENERGY = IntegerProperty.create("energy", 0, 4);

    public final NodeTier tier;

    public NodeBlock(Properties properties, NodeTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(CONNECTED, false).setValue(ENERGY, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        // Per-instance rather than a single static CODEC -- tier is constructor state (like the
        // original's NodeType), not a BlockState property, so the codec has to close over it.
        return simpleCodec(properties -> new NodeBlock(properties, tier));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(CONNECTED, ENERGY);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NodeBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.NODE.get(), NodeBlockEntity::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer != null && level.getBlockEntity(pos) instanceof NodeBlockEntity node) {
            node.setPlacer(placer.getUUID());
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof NodeBlockEntity blockEntity) {
            player.openMenu((net.minecraft.world.MenuProvider) blockEntity, pos);
        }
        return InteractionResult.CONSUME;
    }

    // Vanilla containers all spill their inventory on removal via Containers.dropContents -- this
    // block never did, since its inventory is a NeoForge ItemStackHandler, not a vanilla Container,
    // so the charge-in/charge-out slot items just vanished with the block entity. The
    // state.is(newState.getBlock()) guard is essential here specifically: NodeBlockEntity.
    // syncBlockState() calls level.setBlock(...) every tick the CONNECTED/ENERGY properties change
    // -- without the guard, onRemove would fire (and wrongly spill items) on every one of those
    // routine property updates, not just a genuine removal.
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof NodeBlockEntity blockEntity) {
            BlockEntityDrops.dropContents(level, pos, blockEntity.getInventory());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
