package org.academycraft.academycraft.block.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.entity.ImagFusorBlockEntity;
import org.academycraft.academycraft.item.MatterUnitItem;

/**
 * Mirrors {@code cn.academy.block.container.ContainerImagFusor} -- same real slot pixel positions
 * as the original ({@code SlotCrystal(0, 13, 49)}/{@code SlotCrystal(1, 143, 49)}/
 * {@code SlotMatterUnit(2, 13, 10)}/{@code SlotMatterUnit(4, 143, 10)}/{@code SlotIFItem(3, 42,
 * 80)}), with the same +2px x adjustment {@link MetalFormerMenu} already applies to its own
 * identical INPUT/OUTPUT/battery coordinates (15/145/44 instead of 13/143/42) -- both machines
 * share the same TechUI panel template, so the same correction applies here.
 * <p>
 * Shift-click routing mirrors {@code ContainerImagFusor.initInventory}'s real transfer rule order:
 * a filled Matter Unit goes to {@code SLOT_IMAG_INPUT} first, an energy-storage item to
 * {@code SLOT_ENERGY_INPUT} next, everything else falls through to {@code SLOT_INPUT}.
 */
public class ImagFusorMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 5;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final ImagFusorBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public ImagFusorMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (ImagFusorBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public ImagFusorMenu(int containerId, Inventory playerInventory, ImagFusorBlockEntity blockEntity) {
        super(ModMenus.IMAG_FUSOR_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), ImagFusorBlockEntity.SLOT_INPUT, 15, 49));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), ImagFusorBlockEntity.SLOT_OUTPUT, 145, 49) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        addSlot(new SlotItemHandler(blockEntity.getInventory(), ImagFusorBlockEntity.SLOT_IMAG_INPUT, 15, 10));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), ImagFusorBlockEntity.SLOT_ENERGY_INPUT, 44, 80));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), ImagFusorBlockEntity.SLOT_IMAG_OUTPUT, 145, 10));

        // Matches MetalFormerMenu.INV_SLOTS_Y's derivation off the real page XML.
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

    public float getProgress() {
        return blockEntity.getProgress();
    }

    public double getEnergy() {
        return blockEntity.getContainerData().get(2);
    }

    public double getMaxEnergy() {
        return ImagFusorBlockEntity.MAX_ENERGY;
    }

    public int getLiquidAmount() {
        return blockEntity.getContainerData().get(3);
    }

    public int getTankSize() {
        return blockEntity.getTankSize();
    }

    /** 0 if idle -- backs the "IDLE"/mB-needed label. */
    public int getRequiredLiquid() {
        return blockEntity.getContainerData().get(4);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.IMAG_FUSOR.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == ImagFusorBlockEntity.SLOT_OUTPUT || index == ImagFusorBlockEntity.SLOT_IMAG_OUTPUT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, result);
            } else if (index == ImagFusorBlockEntity.SLOT_INPUT || index == ImagFusorBlockEntity.SLOT_IMAG_INPUT
                    || index == ImagFusorBlockEntity.SLOT_ENERGY_INPUT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_START && index < INV_SLOT_END) {
                if (MatterUnitItem.isFilled(stackInSlot)
                        && moveItemStackTo(stackInSlot, ImagFusorBlockEntity.SLOT_IMAG_INPUT, ImagFusorBlockEntity.SLOT_IMAG_INPUT + 1, false)) {
                    // handled
                } else {
                    IEnergyStorage energy = stackInSlot.getCapability(Capabilities.EnergyStorage.ITEM);
                    if (energy != null && energy.canExtract()
                            && moveItemStackTo(stackInSlot, ImagFusorBlockEntity.SLOT_ENERGY_INPUT, ImagFusorBlockEntity.SLOT_ENERGY_INPUT + 1, false)) {
                        // handled
                    } else if (!moveItemStackTo(stackInSlot, ImagFusorBlockEntity.SLOT_INPUT, ImagFusorBlockEntity.SLOT_INPUT + 1, false)) {
                        return ItemStack.EMPTY;
                    }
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
