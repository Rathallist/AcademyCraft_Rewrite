package org.academycraft.academycraft.block.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.entity.FabricatorBlockEntity;

/**
 * Fabricator menu: the machine's 18 storage slots (2 rows) + battery slot over the standard player
 * inventory. Manufacturing itself is a button on the screen (a serverbound payload), not a slot.
 */
public class FabricatorMenu extends AbstractContainerMenu {

    public static final int STORAGE_X = 8, STORAGE_Y = 66;
    public static final int ENERGY_X = 152, ENERGY_Y = 8;
    public static final int OUTPUT_X = 152, OUTPUT_Y = 44;

    private static final int MACHINE_SLOTS = FabricatorBlockEntity.STORAGE_SLOTS + 2;
    private static final int INV_START = MACHINE_SLOTS, INV_END = INV_START + 27, HOTBAR_END = INV_END + 9;

    private final FabricatorBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public FabricatorMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (FabricatorBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()),
                new SimpleContainerData(3));
    }

    public FabricatorMenu(int containerId, Inventory playerInventory, FabricatorBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, blockEntity.getContainerData());
    }

    private FabricatorMenu(int containerId, Inventory playerInventory, FabricatorBlockEntity blockEntity, ContainerData data) {
        super(ModMenus.FABRICATOR_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());
        for (int i = 0; i < FabricatorBlockEntity.STORAGE_SLOTS; i++) {
            addSlot(new SlotItemHandler(blockEntity.getInventory(), i, STORAGE_X + (i % 9) * 18, STORAGE_Y + (i / 9) * 18));
        }
        addSlot(new SlotItemHandler(blockEntity.getInventory(), FabricatorBlockEntity.SLOT_ENERGY, ENERGY_X, ENERGY_Y));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), FabricatorBlockEntity.SLOT_OUTPUT, OUTPUT_X, OUTPUT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        int invTop = 105;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + col + row * 9, 8 + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, invTop + 58));
        }
        addDataSlots(data);
    }

    public BlockPos getBlockEntityPos() {
        return blockEntity.getBlockPos();
    }

    public FabricatorBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public double getEnergy() {
        return data.get(0);
    }

    public int getProgress() {
        return data.get(1);
    }

    /** 0 when idle. */
    public int getTotal() {
        return data.get(2);
    }

    /** Any click in this menu may have changed the machine's stacks in place (e.g. topping up an
     *  existing stack), which doesn't reach the handler's change callback -- always flag the block
     *  entity for saving, or those items can be lost on relog. */
    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player player) {
        super.clicked(slotId, button, clickType, player);
        blockEntity.setChanged();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        blockEntity.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.FABRICATOR.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < MACHINE_SLOTS) {
                if (!moveItemStackTo(stack, INV_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, FabricatorBlockEntity.STORAGE_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return result;
    }
}
