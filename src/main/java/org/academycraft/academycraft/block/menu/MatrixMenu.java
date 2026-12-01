package org.academycraft.academycraft.block.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.entity.MatrixBlockEntity;

/**
 * The Matrix's plate/core upgrade slots (indices 0-2 Constraint Metal Plate, 3 Matrix Core) — see
 * {@link MatrixBlockEntity} for the capacity/bandwidth/range formulas they unlock. The SSID/
 * password network-join flow stays a separate custom-payload exchange layered on top by
 * {@code client.screen.MatrixScreen}, same as before this menu existed.
 */
public class MatrixMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 4;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final MatrixBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public MatrixMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (MatrixBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public MatrixMenu(int containerId, Inventory playerInventory, MatrixBlockEntity blockEntity) {
        super(ModMenus.MATRIX_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        // Must match MatrixScreen's slot positions exactly -- measured from ui_matrix.png's own
        // opaque pixels (its box spans x=40-136,y=6-81 in the 176-wide GUI space), not guessed.
        addSlot(new SlotItemHandler(blockEntity.getInventory(), 0, 80, 11));  // top plate
        addSlot(new SlotItemHandler(blockEntity.getInventory(), 1, 55, 60)); // bottom-left plate
        addSlot(new SlotItemHandler(blockEntity.getInventory(), 2, 106, 60)); // bottom-right plate
        addSlot(new SlotItemHandler(blockEntity.getInventory(), 3, 80, 37)); // center core

        // Matches vanilla's own furnace inventory-area spacing, shifted down by this screen's
        // extra-tall custom header -- same derivation as MetalFormerMenu, since both share the
        // identical 176x187 ui_inventory.png base texture.
        int invTop = 105;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + col + row * 9, 8 + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, invTop + 58));
        }
    }

    public MatrixBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.MATRIX.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index < SLOT_COUNT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, 0, SLOT_COUNT, false)) {
                return ItemStack.EMPTY;
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stackInSlot.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stackInSlot);
        }
        return result;
    }
}
