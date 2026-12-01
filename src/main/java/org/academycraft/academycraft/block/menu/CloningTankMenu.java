package org.academycraft.academycraft.block.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.entity.CloningTankBlockEntity;

/** Cloning Tank menu: meat, blood sample and battery slots over the standard player inventory. */
public class CloningTankMenu extends AbstractContainerMenu {

    public static final int MEAT_X = 26, MEAT_Y = 30;
    public static final int BLOOD_X = 26, BLOOD_Y = 56;
    public static final int ENERGY_X = 44, ENERGY_Y = 80;

    private static final int SLOT_COUNT = 3;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final CloningTankBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    /** Synced status values. Server: the block entity's live data. Client: a plain mirror the data
     *  slots write into -- reading the client block entity directly was the "always Idle" bug, since
     *  its incubation state is never synced. */
    private final net.minecraft.world.inventory.ContainerData data;

    public CloningTankMenu(int containerId, Inventory playerInventory, net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (CloningTankBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()),
                new net.minecraft.world.inventory.SimpleContainerData(4));
    }

    public CloningTankMenu(int containerId, Inventory playerInventory, CloningTankBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, blockEntity.getContainerData());
    }

    private CloningTankMenu(int containerId, Inventory playerInventory, CloningTankBlockEntity blockEntity,
                            net.minecraft.world.inventory.ContainerData data) {
        super(ModMenus.CLONING_TANK_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), CloningTankBlockEntity.SLOT_MEAT, MEAT_X, MEAT_Y));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), CloningTankBlockEntity.SLOT_BLOOD, BLOOD_X, BLOOD_Y));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), CloningTankBlockEntity.SLOT_ENERGY, ENERGY_X, ENERGY_Y));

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

    public int getProgress() {
        return data.get(0);
    }

    public int getTotal() {
        return data.get(1);
    }

    public double getEnergy() {
        return data.get(2);
    }

    public boolean isIncubating() {
        return data.get(3) != 0;
    }

    public boolean isAdvanced() {
        return blockEntity.isAdvanced();
    }

    public int getMeatCount() {
        return blockEntity.getInventory().getStackInSlot(CloningTankBlockEntity.SLOT_MEAT).getCount();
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
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) == blockEntity
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64, true);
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
