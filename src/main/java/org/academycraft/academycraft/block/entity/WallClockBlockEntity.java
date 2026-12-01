package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Wall clock: no data, it only exists so the renderer can draw the face and the hands. */
public class WallClockBlockEntity extends BlockEntity {

    public WallClockBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WALL_CLOCK.get(), pos, state);
    }
}
