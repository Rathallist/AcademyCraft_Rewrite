package org.academycraft.academycraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Spills an {@link IItemHandler}'s contents into the world, the NeoForge-capability equivalent of
 * vanilla's {@code Containers.dropContents(Level, BlockPos, Container)} (which only accepts a
 * vanilla {@code Container}, not an item-handler capability) — for the machine blocks whose
 * inventory is an {@code ItemStackHandler} (Metal Former, Node, Matrix) rather than a vanilla
 * container. None of those blocks' {@code onRemove} previously spilled contents at all, so breaking
 * one while it held items silently deleted them instead of dropping them.
 */
final class BlockEntityDrops {

    private BlockEntityDrops() {
    }

    static void dropContents(Level level, BlockPos pos, IItemHandler inventory) {
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), inventory.getStackInSlot(slot));
        }
    }
}
