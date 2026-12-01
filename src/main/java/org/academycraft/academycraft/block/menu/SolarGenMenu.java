package org.academycraft.academycraft.block.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.entity.SolarGenBlockEntity;

/**
 * Mirrors {@code cn.academy.block.container.ContainerSolarGen} -- real slot position
 * {@code SlotIFItem(0, 42, 81)}, +2px x adjustment applied like every other machine screen here.
 */
public class SolarGenMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 1;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final SolarGenBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public SolarGenMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (SolarGenBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public SolarGenMenu(int containerId, Inventory playerInventory, SolarGenBlockEntity blockEntity) {
        super(ModMenus.SOLAR_GEN_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), SolarGenBlockEntity.SLOT_BATTERY, 44, 81));

        int invTop = 105;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + col + row * 9, 8 + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, invTop + 58));
        }

        addDataSlots(blockEntity.getContainerData());
    }

    public BlockPos getBlockEntityPos() {
        return blockEntity.getBlockPos();
    }

    public double getEnergy() {
        return blockEntity.getContainerData().get(0);
    }

    public double getBufferSize() {
        return blockEntity.getContainerData().get(1);
    }

    public int getStatusOrdinal() {
        return blockEntity.getContainerData().get(2);
    }

    public double getRate() {
        return blockEntity.getContainerData().get(3) / 100.0;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.SOLAR_GEN.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == SolarGenBlockEntity.SLOT_BATTERY) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_START && index < INV_SLOT_END) {
                if (!moveItemStackTo(stackInSlot, SolarGenBlockEntity.SLOT_BATTERY, SolarGenBlockEntity.SLOT_BATTERY + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_END && index < HOTBAR_END
                    && !moveItemStackTo(stackInSlot, INV_SLOT_START, INV_SLOT_END, false)) {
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
