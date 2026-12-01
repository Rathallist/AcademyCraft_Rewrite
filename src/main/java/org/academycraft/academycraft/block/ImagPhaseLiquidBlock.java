package org.academycraft.academycraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.academycraft.academycraft.block.entity.ImagPhaseLiquidBlockEntity;

/**
 * A plain {@link LiquidBlock} plus a block entity purely to host
 * {@code client.renderer.ImagPhaseLiquidRenderer} -- mirrors the original's
 * {@code BlockImagPhase}/{@code TileImagPhase} pairing (a {@code BlockFluidClassic} whose only
 * reason for having a tile entity at all was to bind
 * {@code cn.academy.client.render.block.RenderImagPhaseLiquid} to it). Every placed instance (source
 * and flowing alike) gets one, same as the original -- no filtering by fluid level, since the
 * "see the liquid through walls" effect is meant to outline the whole body, flowing edges included.
 */
public class ImagPhaseLiquidBlock extends LiquidBlock implements EntityBlock {

    public ImagPhaseLiquidBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ImagPhaseLiquidBlockEntity(pos, state);
    }
}
