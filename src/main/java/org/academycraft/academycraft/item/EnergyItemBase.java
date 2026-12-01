package org.academycraft.academycraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

/**
 * Port of {@code cn.academy.item.ItemEnergyBase} — a plain handheld energy-storage item, shared by
 * {@link EnergyUnitItem} (a real, generic battery, {@code ACItems.energy_unit = new
 * ItemEnergyBase(10000, 20)}) and {@link DeveloperPortableItem} (which adds a GUI on top). Stored
 * charge is a {@link ModDataComponents#ENERGY} int on the stack, exposed through the standard
 * NeoForge {@link IEnergyStorage} item capability (see each subclass's {@code createEnergyStorage}
 * registration) so it plugs straight into every generic charge slot this port already has —
 * {@code NodeBlockEntity}'s {@code SLOT_CHARGE_IN}/{@code OUT} and {@code MetalFormerBlockEntity}'s
 * battery slot, both already read/write any item's {@code IEnergyStorage} capability and were built
 * before this port had a single real energy-item to test them with.
 * <p>
 * Unlike the original's damage-value-driven empty/half/full icon (13 damage steps mapped through an
 * {@code IItemPropertyGetter}), this port shows charge via the standard inventory durability-style
 * bar ({@link #isBarVisible}/{@link #getBarWidth}) plus a numeric tooltip — the same simplification
 * already made for {@link DeveloperPortableItem} (see its class doc).
 */
public abstract class EnergyItemBase extends Item {

    private final int capacity;
    private final int bandwidth;

    protected EnergyItemBase(Properties properties, int capacity, int bandwidth) {
        super(properties.stacksTo(1).component(ModDataComponents.ENERGY.get(), 0));
        this.capacity = capacity;
        this.bandwidth = bandwidth;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getBandwidth() {
        return bandwidth;
    }

    public int getEnergy(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.ENERGY.get(), 0);
    }

    public void setEnergy(ItemStack stack, int amount) {
        stack.set(ModDataComponents.ENERGY.get(), Mth.clamp(amount, 0, capacity));
    }

    /** Backs each subclass's {@code Capabilities.EnergyStorage.ITEM} registration. Every transfer
     *  is capped by {@link #bandwidth} on top of the usual headroom/available checks, matching the
     *  original's {@code getBandwidth()} contract on {@code ImagEnergyItem}. */
    public IEnergyStorage createEnergyStorage(ItemStack stack) {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int maxReceive, boolean simulate) {
                int current = getEnergy(stack);
                int accepted = Math.min(Math.min(maxReceive, bandwidth), capacity - current);
                if (accepted > 0 && !simulate) {
                    setEnergy(stack, current + accepted);
                }
                return accepted;
            }

            @Override
            public int extractEnergy(int maxExtract, boolean simulate) {
                int current = getEnergy(stack);
                int removed = Math.min(Math.min(maxExtract, bandwidth), current);
                if (removed > 0 && !simulate) {
                    setEnergy(stack, current - removed);
                }
                return removed;
            }

            @Override
            public int getEnergyStored() {
                return getEnergy(stack);
            }

            @Override
            public int getMaxEnergyStored() {
                return capacity;
            }

            @Override
            public boolean canExtract() {
                return true;
            }

            @Override
            public boolean canReceive() {
                return true;
            }
        };
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getEnergy(stack) < capacity;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * getEnergy(stack) / capacity);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFCC532; // same power-bar color AbilityDeveloperScreen's machine panel uses
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.academycraft.energy_item.tooltip", getEnergy(stack), capacity));
    }
}
