package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.menu.MatrixMenu;
import org.academycraft.academycraft.item.ModItems;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The master position of the Matrix multiblock. Mirrors {@code cn.academy.block.tileentity.TileMatrix}
 * — creates a named+password-protected network, editable only by the player who placed it, plus
 * the plate/core upgrade slots (indices 0-2 = Constraint Metal Plate, index 3 = Matrix Core) that
 * turn on real capacity/bandwidth/range. {@code getCoreLevel()} maps the 3 distinct Matrix Core
 * items (this port's replacement for the original's 3 damage-value subtypes, see
 * {@code ItemMatrixCore}/{@code ModItems.MATRIX_CORE*}) to levels 1/2/3, matching
 * {@code TileMatrix.getCoreLevel()}'s {@code stack.getItemDamage() + 1} exactly. The original's
 * formulas ({@code 8*L} / {@code L*L*60} / {@code 24*sqrt(L)}) are kept as-is.
 */
public class MatrixBlockEntity extends BlockEntity implements MenuProvider {

    private static final int SLOT_CORE = 3;

    @Nullable
    private UUID placer;
    @Nullable
    private String ssid;
    @Nullable
    private String password;

    private final ItemStackHandler inventory = new ItemStackHandler(4) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            // setChanged() alone only marks the chunk dirty for saving -- it does not push a block
            // update to nearby clients. Without this, a client that never opens the Matrix's GUI
            // (or reloads the chunk) keeps a stale/empty inventory and MatrixBlockEntityRenderer's
            // isWorking() check -- driven purely by client-side inventory state -- never sees the
            // plates/core that were placed, so the animated shields never appear.
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == SLOT_CORE
                    ? stack.is(ModItems.MATRIX_CORE.get()) || stack.is(ModItems.MATRIX_CORE_2.get()) || stack.is(ModItems.MATRIX_CORE_3.get())
                    : stack.is(ModItems.CONSTRAINT_PLATE.get());
        }
    };

    public MatrixBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATRIX.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    /** Server only, mirrors {@code TileMatrix.getPlateCount}. */
    public int getPlateCount() {
        int count = 0;
        for (int i = 0; i < SLOT_CORE; i++) {
            if (!inventory.getStackInSlot(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /** 0 (no core), else 1/2/3 by which Matrix Core tier is in {@link #SLOT_CORE}. */
    public int getCoreLevel() {
        ItemStack core = inventory.getStackInSlot(SLOT_CORE);
        if (core.is(ModItems.MATRIX_CORE_3.get())) {
            return 3;
        } else if (core.is(ModItems.MATRIX_CORE_2.get())) {
            return 2;
        } else if (core.is(ModItems.MATRIX_CORE.get())) {
            return 1;
        }
        return 0;
    }

    /** Matches {@code RenderMatrix.drawShields}'s own gate ({@code plateCount == 3 && getCoreLevel() > 0}) -- also drives MatrixBlockEntityRenderer's shield animation. */
    public boolean isWorking() {
        return getCoreLevel() > 0 && getPlateCount() == 3;
    }

    public int getCapacity() {
        return isWorking() ? 8 * getCoreLevel() : 0;
    }

    public double getBandwidth() {
        int level = getCoreLevel();
        return isWorking() ? level * level * 60 : 0;
    }

    public double getRange() {
        return isWorking() ? 24 * Math.sqrt(getCoreLevel()) : 0;
    }

    public void setPlacer(UUID placer) {
        this.placer = placer;
        setChanged();
    }

    @Nullable
    public UUID getPlacer() {
        return placer;
    }

    public boolean canEdit(UUID viewer) {
        return placer == null || placer.equals(viewer);
    }

    public boolean hasNetwork() {
        return ssid != null;
    }

    @Nullable
    public String getSsid() {
        return ssid;
    }

    @Nullable
    public String getPassword() {
        return password;
    }

    public boolean isEncrypted() {
        return password != null && !password.isEmpty();
    }

    /** Mirrors {@code WiWorldData.createNetwork} — always succeeds, replacing any prior network. */
    public void initNetwork(String ssid, String password) {
        this.ssid = ssid;
        this.password = password;
        setChanged();
    }

    public boolean checkPassword(String attempt) {
        String actual = password == null ? "" : password;
        return actual.equals(attempt == null ? "" : attempt);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.matrix");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MatrixMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (placer != null) {
            tag.putUUID("Placer", placer);
        }
        if (ssid != null) {
            tag.putString("Ssid", ssid);
            tag.putString("Password", password == null ? "" : password);
        }
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        placer = tag.hasUUID("Placer") ? tag.getUUID("Placer") : null;
        ssid = tag.contains("Ssid") ? tag.getString("Ssid") : null;
        password = tag.contains("Password") ? tag.getString("Password") : null;
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }

    // getUpdateTag() defaults to an empty tag and BlockEntity's default getUpdatePacket() is null --
    // without overriding both, the client-side inventory (and therefore isWorking()) never syncs
    // for a player who hasn't opened this Matrix's GUI. Only the inventory needs to travel here;
    // ssid/password/placer stay request/reply-only (ClientboundMatrixInfoPayload), same as before.
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
