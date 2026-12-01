package org.academycraft.academycraft.block.entity;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Display shelf contents (synced to clients for rendering) + the city "locked" flag (display only). */
public class DisplayShelfBlockEntity extends BlockEntity {

    public static final int SLOTS = 3;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private boolean locked;

    public DisplayShelfBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY_SHELF.get(), pos, state);
    }

    public List<ItemStack> items() {
        return items;
    }

    public boolean isLocked() {
        return locked;
    }

    /** Worldgen: fill and lock (city store displays). */
    public void setDisplay(List<ItemStack> stacks, boolean lock) {
        for (int k = 0; k < SLOTS; k++) {
            items.set(k, k < stacks.size() ? stacks.get(k).copyWithCount(1) : ItemStack.EMPTY);
        }
        locked = lock;
        changed();
    }

    public boolean add(ItemStack stack) {
        for (int k = 0; k < SLOTS; k++) {
            if (items.get(k).isEmpty()) {
                items.set(k, stack);
                changed();
                return true;
            }
        }
        return false;
    }

    public ItemStack takeLast() {
        for (int k = SLOTS - 1; k >= 0; k--) {
            if (!items.get(k).isEmpty()) {
                ItemStack s = items.get(k);
                items.set(k, ItemStack.EMPTY);
                changed();
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, true, registries);
        tag.putBoolean("Locked", locked);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int k = 0; k < SLOTS; k++) {
            items.set(k, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, items, registries);
        locked = tag.getBoolean("Locked");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this); // client side goes through loadAdditional
    }
}
