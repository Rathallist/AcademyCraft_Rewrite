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
import org.academycraft.academycraft.block.entity.MetalFormerBlockEntity;
import org.academycraft.academycraft.recipe.MetalFormerMode;

/**
 * Mirrors {@code cn.academy.block.container.ContainerMetalFormer} — including its real slot pixel
 * positions ({@code new SlotMFItem(tile, 0, 13, 49)} / {@code SlotMFItem(tile, 1, 143, 49)} /
 * {@code SlotIFItem(tile, 2, 42, 80)} for the battery slot in the original), not invented ones.
 */
public class MetalFormerMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 3;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final MetalFormerBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public MetalFormerMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (MetalFormerBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public MetalFormerMenu(int containerId, Inventory playerInventory, MetalFormerBlockEntity blockEntity) {
        super(ModMenus.METAL_FORMER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), MetalFormerBlockEntity.SLOT_INPUT, 15, 49));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), MetalFormerBlockEntity.SLOT_OUTPUT, 145, 49) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        addSlot(new SlotItemHandler(blockEntity.getInventory(), MetalFormerBlockEntity.SLOT_BATTERY, 44, 80));

        // Must match MetalFormerScreen.INV_SLOTS_Y. Derived from the original's real
        // page_metalformer.xml (176x187 total, same as vanilla furnace's own inventory-area
        // height of 166 plus this mod's 21px-taller custom machine section on top) rather than
        // guessed -- an earlier pass here invented arbitrary numbers and they visibly collided
        // with the content above.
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

    public MetalFormerMode getMode() {
        return blockEntity.getMode();
    }

    public BlockPos getBlockEntityPos() {
        return blockEntity.getBlockPos();
    }

    /** Progress toward completing the current recipe, 0-1. */
    public float getProgress() {
        return blockEntity.getProgress();
    }

    /** Synced via {@link #containerData}[3] -- an int-truncated view is fine for display purposes. */
    public double getEnergy() {
        return blockEntity.getContainerData().get(3);
    }

    public double getMaxEnergy() {
        return MetalFormerBlockEntity.MAX_ENERGY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.METAL_FORMER.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index == MetalFormerBlockEntity.SLOT_OUTPUT) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, result);
            } else if (index == MetalFormerBlockEntity.SLOT_INPUT || index == MetalFormerBlockEntity.SLOT_BATTERY) {
                if (!moveItemStackTo(stackInSlot, INV_SLOT_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= INV_SLOT_START && index < INV_SLOT_END) {
                // Matches the original's transfer rule order (battery slot offered before the input
                // slot): an energy-storage item goes to the battery slot first, everything else (and
                // anything that doesn't fit there) falls through to the input slot.
                IEnergyStorage energy = stackInSlot.getCapability(Capabilities.EnergyStorage.ITEM);
                if (energy != null && energy.canExtract() && moveItemStackTo(stackInSlot, MetalFormerBlockEntity.SLOT_BATTERY, MetalFormerBlockEntity.SLOT_BATTERY + 1, false)) {
                    // handled
                } else if (!moveItemStackTo(stackInSlot, MetalFormerBlockEntity.SLOT_INPUT, MetalFormerBlockEntity.SLOT_INPUT + 1, false)) {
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
