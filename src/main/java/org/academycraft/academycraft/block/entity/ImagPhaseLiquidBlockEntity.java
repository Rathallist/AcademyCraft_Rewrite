package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileImagPhase} -- carries no state at all, exists
 * purely as a client-render anchor for {@code client.renderer.ImagPhaseLiquidRenderer} (the
 * "visible through walls" star effect). The original's tile entity was equally empty for the same
 * reason (its only override was {@code shouldRenderInPass}).
 */
public class ImagPhaseLiquidBlockEntity extends BlockEntity {

    public ImagPhaseLiquidBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IMAG_PHASE_LIQUID.get(), pos, state);
    }
}
