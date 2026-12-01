package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * One of the 7 non-master positions of the Ability Developer multiblock (mirrors the original's
 * {@code cn.academy.block.block.BlockDeveloper} sub-block positions). Purely a pointer back to the
 * master — all real state and behavior lives on {@link AbilityDeveloperBlockEntity}.
 */
public class AbilityDeveloperPartBlockEntity extends BlockEntity {

    @Nullable
    private BlockPos masterPos;

    public AbilityDeveloperPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ABILITY_DEVELOPER_PART.get(), pos, state);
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
