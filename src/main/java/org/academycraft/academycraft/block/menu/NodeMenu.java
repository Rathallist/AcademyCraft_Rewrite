package org.academycraft.academycraft.block.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;

/**
 * The Node's real 2-slot charge-item inventory (slot 0 charges the Node from a held energy item,
 * slot 1 charges a held item from the Node) — see {@link NodeBlockEntity} for the actual transfer
 * logic. Positions (42,10)/(42,80) are the original's real {@code ContainerNode} coordinates.
 */
public class NodeMenu extends AbstractContainerMenu {

    private static final int SLOT_COUNT = 2;
    private static final int INV_SLOT_START = SLOT_COUNT;
    private static final int INV_SLOT_END = INV_SLOT_START + 27;
    private static final int HOTBAR_END = INV_SLOT_END + 9;

    private final NodeBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public NodeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, (NodeBlockEntity) playerInventory.player.level().getBlockEntity(buf.readBlockPos()));
    }

    public NodeMenu(int containerId, Inventory playerInventory, NodeBlockEntity blockEntity) {
        super(ModMenus.NODE_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        addSlot(new SlotItemHandler(blockEntity.getInventory(), NodeBlockEntity.SLOT_CHARGE_IN, 44, 10));
        addSlot(new SlotItemHandler(blockEntity.getInventory(), NodeBlockEntity.SLOT_CHARGE_OUT, 44, 80));

        // Matches vanilla's own furnace inventory-area spacing, shifted down by this screen's
        // extra-tall custom header -- same derivation as MetalFormerMenu/MatrixMenu, since all
        // three share the identical 176x187 ui_inventory.png base texture.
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

    public NodeBlockEntity getBlockEntity() {
        return blockEntity;
    }

    // The inherited stillValid(access, player, Block) helper checks the BlockState at pos against
    // one specific Block -- fine for single-block machines, but NODE_BASIC/STANDARD/ADVANCED are 3
    // distinct Blocks sharing this one menu (see NodeBlock's class doc), so hardcoding any one of
    // them here made the menu instantly invalid -- and therefore auto-close -- for the other two
    // tiers. Check for a NodeBlockEntity of any tier instead, same distance gate the helper used.
    @Override
    public boolean stillValid(Player player) {
        return access.evaluate(
                (level, pos) -> level.getBlockEntity(pos) instanceof NodeBlockEntity && player.canInteractWithBlock(pos, 4.0),
                true
        );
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
