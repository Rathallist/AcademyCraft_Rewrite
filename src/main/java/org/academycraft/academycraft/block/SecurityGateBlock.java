package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.academycraft.academycraft.city.AlertCode;

/**
 * Steel Security Gate (Reformatory): rolls up like a shutter. Opened by hand or redstone -- but a player with any
 * criminal record (Code Yellow or worse, debt included) is refused; they can only force it with an ability (Data
 * Wipe hacks it, Magnetic Manipulation pries it open -- see those skills).
 */
public class SecurityGateBlock extends SlidingGateBlock {

    public static final MapCodec<SecurityGateBlock> CODEC = simpleCodec(SecurityGateBlock::new);

    public SecurityGateBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected SoundEvent openSound() {
        return SoundEvents.PISTON_EXTEND;
    }

    @Override
    protected SoundEvent closeSound() {
        return SoundEvents.PISTON_CONTRACT;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            if (level.getBlockEntity(pos) instanceof org.academycraft.academycraft.block.entity.SlidingGateBlockEntity g && g.isMembersOnly()
                    && !org.academycraft.academycraft.armor.ArmorPerks.gateAccess(sp)) {
                // Development room: Program members only, creative included (it opens by itself for them).
                sp.displayClientMessage(Component.translatable("block.academycraft.security_gate.members_only").withStyle(ChatFormatting.RED), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1f, 0.5f);
                return InteractionResult.SUCCESS;
            }
            if (!sp.isCreative() && AlertCode.effective(sp).atLeast(AlertCode.YELLOW)) {
                sp.displayClientMessage(Component.translatable("block.academycraft.security_gate.denied").withStyle(ChatFormatting.RED), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1f, 0.5f);
                return InteractionResult.SUCCESS;
            }
            setGate(level, pos, !state.getValue(OPEN));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean moving) {
        if (level.isClientSide || neighbor instanceof SlidingGateBlock) {
            return;
        }
        boolean powered = level.hasNeighborSignal(pos);
        if (powered && !state.getValue(OPEN)) {
            setGate(level, pos, true);
        } else if (!powered && state.getValue(OPEN) && connected(level, pos).stream().noneMatch(level::hasNeighborSignal)) {
            setGate(level, pos, false);
        }
    }
}
