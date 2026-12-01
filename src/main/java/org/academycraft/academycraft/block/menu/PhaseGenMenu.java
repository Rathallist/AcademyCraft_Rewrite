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
import org.academycraft.academycraft.block.entity.PhaseGenBlockEntity;
import org.academycraft.academycraft.item.MatterUnitItem;

/**
 * Mirrors {@code cn.academy.block.container.ContainerPhaseGen} -- same real slot pixel positions
 * as the original ({@code SlotMatterUnit(0, 45, 12)}/{@code SlotMatterUnit(1, 112, 51)}/
 * {@code SlotIFItem(2, 42, 80)}), with the same +2px x adjustment {@link MetalFormerMenu}/
 * {@link ImagFusorMenu} already apply to their own real coordinates.
 * <p>
 * Shift-click routing mirrors {@code ContainerPhaseGen.initInventory}'s real transfer rules: a
 * filled Matter Unit goes to {@code SLOT_LIQUID_IN}, an energy-storage item to
 * {@code SLOT_OUTPUT} (charged FROM the buffer, not drained -- see
 * {@code GeneratorBlockEntity.tryChargeStack}).
 */
public class PhaseGenMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 3;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final PhaseGenBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public PhaseGenMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (PhaseGenBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public PhaseGenMenu(int containerId, Inventory playerInventory, PhaseGenBlockEntity blockEntity) {
        super(ModMenus.PHASE_GEN_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), PhaseGenBlockEntity.SLOT_LIQUID_IN, 47, 12));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), PhaseGenBlockEntity.SLOT_LIQUID_OUT, 114, 51));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), PhaseGenBlockEntity.SLOT_OUTPUT, 44, 80));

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

    public int getLiquidAmount() {
        return blockEntity.getContainerData().get(2);
    }

    public int getTankSize() {
        return blockEntity.getContainerData().get(3);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.PHASE_GEN.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == PhaseGenBlockEntity.SLOT_LIQUID_OUT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, result);
            } else if (index == PhaseGenBlockEntity.SLOT_LIQUID_IN || index == PhaseGenBlockEntity.SLOT_OUTPUT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_START && index < INV_SLOT_END) {
                if (MatterUnitItem.isFilled(stackInSlot)
                        && moveItemStackTo(stackInSlot, PhaseGenBlockEntity.SLOT_LIQUID_IN, PhaseGenBlockEntity.SLOT_LIQUID_IN + 1, false)) {
                    // handled
                } else {
                    IEnergyStorage energy = stackInSlot.getCapability(Capabilities.EnergyStorage.ITEM);
                    if (energy != null && moveItemStackTo(stackInSlot, PhaseGenBlockEntity.SLOT_OUTPUT, PhaseGenBlockEntity.SLOT_OUTPUT + 1, false)) {
                        // handled
                    } else {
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
