package org.academycraft.academycraft.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Port of {@code ACItems.energy_unit = new ItemEnergyBase(10000, 20)} -- a plain, generic battery
 * with no special right-click behavior (unlike {@link DeveloperPortableItem}, nothing overrides
 * {@code use()}). Charge it in a Node's {@code SLOT_CHARGE_IN} or the Metal Former's battery slot,
 * carry it to another machine's discharge slot -- both already read/write any item's
 * {@code IEnergyStorage} capability generically (see {@link EnergyItemBase}'s class doc), so this
 * is the first real thing that exercises that path.
 * <p>
 * <b>Real 3-tier icon</b> (real user feedback -- the original's own empty/half/full sprite swap
 * was dropped when {@link EnergyItemBase} was first written, then restored here): mirrors the
 * original {@code ItemEnergyBase}'s damage-value predicate (damage&lt;3/13 -&gt; full,
 * damage&gt;10/13 -&gt; empty, else half) translated to this port's direct energy fraction instead
 * of a damage value, using the same {@code custom_model_data} override mechanism {@link
 * MatterUnitItem} already established as the real 1.21.1 mechanism (predates the 1.21.4+
 * data-driven item model system -- see that class's own doc). Only this item gets it, not every
 * {@link EnergyItemBase} subclass -- {@code DeveloperPortableItem}'s original counterpart
 * ({@code ItemDeveloper}) inherited the same base class but never wired up texture overrides for
 * it either (its own appearance is a fixed 3D model, not a flat swapped icon).
 */
public class EnergyUnitItem extends EnergyItemBase {

    public static final int CAPACITY = 10000; // ACItems.energy_unit's ItemEnergyBase(10000, ...)
    public static final int BANDWIDTH = 20; // ACItems.energy_unit's ItemEnergyBase(..., 20)

    // Real original thresholds (ItemEnergyBase's property getter: damage<3 -> full, damage>10 ->
    // empty, out of maxDamage=13), expressed as the equivalent charge-fraction cutoffs.
    private static final float FULL_THRESHOLD = 10f / 13f;
    private static final float EMPTY_THRESHOLD = 3f / 13f;

    public EnergyUnitItem(Properties properties) {
        super(properties, CAPACITY, BANDWIDTH);
    }

    @Override
    public void setEnergy(ItemStack stack, int amount) {
        super.setEnergy(stack, amount);
        float fraction = (float) getEnergy(stack) / getCapacity();
        if (fraction > FULL_THRESHOLD) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(2));
        } else if (fraction < EMPTY_THRESHOLD) {
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        }
    }
}
