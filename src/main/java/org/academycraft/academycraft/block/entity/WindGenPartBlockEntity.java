package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * One of the non-master positions of either Wind Generator master ({@code WindGenBaseBlockEntity}'s
 * single part at +Y, or {@code WindGenMainBlockEntity}'s two parts flanking on Z) -- mirrors the
 * original's shared {@code addSubBlock} sub-positions of {@code BlockWindGenBase}/{@code BlockWindGenMain}.
 * Purely a pointer back to whichever master placed it, same role as {@code AbilityDeveloperPartBlockEntity}.
 */
public class WindGenPartBlockEntity extends BlockEntity {

    @Nullable
    private BlockPos masterPos;

    public WindGenPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WINDGEN_PART.get(), pos, state);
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
