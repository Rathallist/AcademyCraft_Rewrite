package org.academycraft.academycraft.ability.develop;

import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.item.DeveloperPortableItem;

/**
 * {@link IDeveloper} wrapper around a held {@code DeveloperPortableItem} stack -- resolved fresh
 * each tick by {@link DeveloperRef.OfPortable} rather than held onto, since the stack it wraps can
 * be dropped, moved between hands, or destroyed mid-develop (see {@link DeveloperRef}'s class doc).
 */
public final class PortableDeveloper implements IDeveloper {

    private final ItemStack stack;
    private final DeveloperPortableItem item;

    public PortableDeveloper(ItemStack stack, DeveloperPortableItem item) {
        this.stack = stack;
        this.item = item;
    }

    @Override
    public DeveloperTier tier() {
        return DeveloperTier.PORTABLE;
    }

    @Override
    public boolean tryPullEnergy(double amount) {
        int energy = item.getEnergy(stack);
        if (energy < amount) {
            return false;
        }
        item.setEnergy(stack, (int) (energy - amount));
        return true;
    }
}
