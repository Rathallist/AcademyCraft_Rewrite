package org.academycraft.academycraft.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.block.entity.AbilityDeveloperPartBlockEntity;
import org.academycraft.academycraft.network.ClientboundOpenAbilityDeveloperPayload;

/**
 * One of the 7 non-master positions of the {@link AbilityDeveloperBlock} multiblock. Invisible —
 * the master's oversized OBJ model visually covers this position — but solid, so the machine's
 * footprint can't be built into. Right-clicking a part forwards to the master exactly like the
 * original (any of the 8 positions opens/drives the same session).
 */
public class AbilityDeveloperPartBlock extends BaseEntityBlock {

    public static final MapCodec<AbilityDeveloperPartBlock> CODEC = simpleCodec(AbilityDeveloperPartBlock::new);

    public AbilityDeveloperPartBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AbilityDeveloperPartBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        // masterPos is never synced to the client (nothing else needs it there) -- both branches
        // below are server-only, so bail out here rather than reading a field that's always null
        // on the client copy of this block entity.
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AbilityDeveloperPartBlockEntity part) || part.getMasterPos() == null) {
            return InteractionResult.CONSUME;
        }
        BlockPos masterPos = part.getMasterPos();
        if (AbilityDeveloperBlock.deniedToUse((ServerPlayer) player, level, masterPos)) {
            return InteractionResult.CONSUME;
        }
        PacketDistributor.sendToPlayer((ServerPlayer) player, new ClientboundOpenAbilityDeveloperPayload(masterPos));
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof AbilityDeveloperPartBlockEntity part
                && part.getMasterPos() != null) {
            AbilityDeveloperBlock.breakStructure(level, part.getMasterPos());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
