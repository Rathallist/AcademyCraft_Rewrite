package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * One of the 7 non-master positions of the Matrix multiblock. Same role as
 * {@link AbilityDeveloperPartBlockEntity} — purely a pointer back to the master.
 */
public class MatrixPartBlockEntity extends BlockEntity {

    @Nullable
    private BlockPos masterPos;

    public MatrixPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATRIX_PART.get(), pos, state);
    }

    public void setMasterPos(BlockPos masterPos) {
        this.masterPos = masterPos;
        setChanged();
    }

    @Nullable
    public BlockPos getMasterPos() {
        return masterPos;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (masterPos != null) {
            tag.put("MasterPos", NbtUtils.writeBlockPos(masterPos));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("MasterPos")) {
            NbtUtils.readBlockPos(tag, "MasterPos").ifPresent(pos -> masterPos = pos);
        }
    }
}
