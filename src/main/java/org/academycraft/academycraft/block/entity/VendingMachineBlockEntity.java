package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Vending machine state (lower half): jammed until a game tick (kicked too hard: no sales, no free drinks), and when
 * it last dropped a free drink (per-machine cooldown so kicking can't farm drinks).
 */
public class VendingMachineBlockEntity extends BlockEntity {

    private long jammedUntil;
    private long lastFreeDrink = Long.MIN_VALUE / 2;

    public VendingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VENDING_MACHINE.get(), pos, state);
    }

    public boolean isJammed(long now) {
        return now < jammedUntil;
    }

    public void jam(long until) {
        jammedUntil = until;
        setChanged();
    }

    public long lastFreeDrink() {
        return lastFreeDrink;
    }

    public void setLastFreeDrink(long t) {
        lastFreeDrink = t;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("JammedUntil", jammedUntil);
        tag.putLong("LastFreeDrink", lastFreeDrink);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        jammedUntil = tag.getLong("JammedUntil");
        lastFreeDrink = tag.contains("LastFreeDrink") ? tag.getLong("LastFreeDrink") : Long.MIN_VALUE / 2;
    }
}
