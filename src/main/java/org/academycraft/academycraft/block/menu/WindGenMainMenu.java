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
import org.academycraft.academycraft.block.entity.WindGenMainBlockEntity;

/**
 * Mirrors {@code cn.academy.block.container.ContainerWindGenMain} -- real slot position
 * {@code SlotFan(0, 78, 9)}, +2px x adjustment applied like every other machine screen here. No
 * wireless tab, no energy histogram -- the original's own GUI has neither (the rotor produces
 * nothing itself; only {@link org.academycraft.academycraft.block.entity.WindGenBaseBlockEntity} does).
 */
public class WindGenMainMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 1;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final WindGenMainBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public WindGenMainMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (WindGenMainBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public WindGenMainMenu(int containerId, Inventory playerInventory, WindGenMainBlockEntity blockEntity) {
        super(ModMenus.WINDGEN_MAIN_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), WindGenMainBlockEntity.SLOT_FAN, 80, 9));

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

    public BlockPos getBlockEntityPos() {
        return blockEntity.getBlockPos();
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.WINDGEN_MAIN.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == WindGenMainBlockEntity.SLOT_FAN) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_START && index < INV_SLOT_END) {
                if (!moveItemStackTo(stackInSlot, WindGenMainBlockEntity.SLOT_FAN, WindGenMainBlockEntity.SLOT_FAN + 1, false)) {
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
