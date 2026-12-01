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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity;
import org.academycraft.academycraft.block.entity.AbilityDeveloperPartBlockEntity;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.network.ClientboundOpenAbilityDeveloperPayload;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.block.BlockDeveloper} — a real 8-position multiblock (this block
 * is the master/origin at the placed position; 7 more positions are filled with
 * {@link AbilityDeveloperPartBlock}). Offsets from the original's {@code BlockDeveloper.java:35-41}
 * (`addSubBlock(dx,dy,dz)` calls) — identical for both {@link DeveloperTier}s, matching the
 * original's single {@code BlockDeveloper} class shared by NORMAL/ADVANCED (only the
 * {@code DeveloperType} stat parameter differs, not the shape). ROTATABLE (user report 2026-11-15: "can only be placed
 * in one direction"): {@link #FACING} = the direction the structure extends from the master, i.e. away from the player
 * placing it. {@link #PART_OFFSETS} are written for SOUTH (the default, so existing developers and the city labs keep
 * their orientation); {@link #offset} rotates them.
 */
public class AbilityDeveloperBlock extends BaseEntityBlock {

    public static final BlockPos[] PART_OFFSETS = {
            new BlockPos(0, 1, 0),
            new BlockPos(0, 0, 1),
            new BlockPos(0, 1, 1),
            new BlockPos(0, 2, 1),
            new BlockPos(0, 0, 2),
            new BlockPos(0, 1, 2),
            new BlockPos(0, 2, 2),
    };

    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

    public final DeveloperTier tier;

    public AbilityDeveloperBlock(Properties properties, DeveloperTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.SOUTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); // extends away from the player
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** A {@link #PART_OFFSETS} entry (written for SOUTH) turned toward {@code facing}. */
    public static BlockPos offset(BlockPos southOffset, net.minecraft.core.Direction facing) {
        int depth = southOffset.getZ();
        return new BlockPos(facing.getStepX() * depth, southOffset.getY(), facing.getStepZ() * depth);
    }

    private static net.minecraft.core.Direction facingOf(BlockState state) {
        return state.hasProperty(FACING) ? state.getValue(FACING) : net.minecraft.core.Direction.SOUTH;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        // Per-instance rather than a single static CODEC -- tier is constructor state (like
        // NodeBlock's own tier), not a BlockState property, so the codec has to close over it.
        return simpleCodec(properties -> new AbilityDeveloperBlock(properties, tier));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AbilityDeveloperBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }

        net.minecraft.core.Direction facing = facingOf(state);
        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = pos.offset(offset(offset, facing));
            if (!level.getBlockState(target).canBeReplaced()) {
                // Structure can't form here — cancel and give the item back, matching the original's
                // "must have clear space to form" multiblock requirement.
                level.destroyBlock(pos, true);
                return;
            }
        }

        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = pos.offset(offset(offset, facing));
            level.setBlockAndUpdate(target, ModBlocks.ABILITY_DEVELOPER_PART.get().defaultBlockState());
            if (level.getBlockEntity(target) instanceof AbilityDeveloperPartBlockEntity part) {
                part.setMasterPos(pos);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            removeParts(level, pos, facingOf(state));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static void removeParts(Level level, BlockPos masterPos, net.minecraft.core.Direction facing) {
        for (BlockPos offset : PART_OFFSETS) {
            BlockPos target = masterPos.offset(offset(offset, facing));
            if (level.getBlockState(target).is(ModBlocks.ABILITY_DEVELOPER_PART.get())) {
                level.removeBlock(target, false);
            }
        }
    }

    /** Called by {@link AbilityDeveloperPartBlock} when a sub-position is broken directly. Checks
     *  {@code instanceof} rather than a specific registry entry so it works for either
     *  {@link DeveloperTier}'s master block. */
    /**
     * Power Curriculum lab developers (city-powered) are for school/institute members only -- no creative bypass.
     * Checked on every entry point: the master block, its part blocks, and each develop/learn/reset packet.
     * Sends the refusal message itself.
     */
    public static boolean deniedToUse(ServerPlayer player, Level level, BlockPos masterPos) {
        if (!(level.getBlockEntity(masterPos) instanceof org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity be)
                || !be.isCityPowered()) {
            return false;
        }
        var no = org.academycraft.academycraft.contract.ProgramService.refusal(player, masterPos);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(net.minecraft.ChatFormatting.RED), true);
            return true;
        }
        return false;
    }

    public static void breakStructure(Level level, BlockPos masterPos) {
        if (!level.isClientSide && level.getBlockState(masterPos).getBlock() instanceof AbilityDeveloperBlock) {
            level.removeBlock(masterPos, false);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // No menu -- the Ability Developer's GUI is a plain client Screen (no inventory slots), so
        // there's nothing for player.openMenu()/a MenuProvider to do here. Instead the server just
        // tells this specific client which screen to open (ClientPayloadHandler, Dist.CLIENT-gated,
        // is the only place allowed to reference the Screen class -- see its class doc). The screen's
        // own machine panel now has a real wireless-link page (AbilityDeveloperScreen's "Current
        // Node" button), superseding the old sneak-click auto-link stopgap -- same progression
        // MetalFormerBlock went through once its own Wireless tab existed.
        if (deniedToUse((ServerPlayer) player, level, pos)) {
            return InteractionResult.CONSUME;
        }
        PacketDistributor.sendToPlayer((ServerPlayer) player, new ClientboundOpenAbilityDeveloperPayload(pos));
        return InteractionResult.CONSUME;
    }
}
