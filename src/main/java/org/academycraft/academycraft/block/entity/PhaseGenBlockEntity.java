package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.menu.PhaseGenMenu;
import org.academycraft.academycraft.fluid.ModFluids;
import org.academycraft.academycraft.item.MatterUnitItem;
import org.academycraft.academycraft.item.ModItems;

/**
 * Mirrors {@code cn.academy.block.tileentity.TilePhaseGen}: "squeezes" Imag Energy out of Imag
 * Phase Liquid. 3 slots (liquid-in, liquid-out, battery-out), an 8000mB tank fed by filled
 * {@code MatterUnitItem}s (same always-on fill job as {@code ImagFusorBlockEntity}, but here it's
 * the ONLY input -- there's no crafting job, the liquid itself IS the fuel), and
 * {@code getGeneration} draining the tank at up to 100mB/tick and converting it to Imag Energy at
 * 0.5 IF/mB (real {@code CONSUME_PER_TICK}/{@code GEN_PER_MB} constants).
 */
public class PhaseGenBlockEntity extends GeneratorBlockEntity implements MenuProvider, IFluidHandler {

    public static final int SLOT_LIQUID_IN = 0;
    public static final int SLOT_LIQUID_OUT = 1;
    public static final int SLOT_OUTPUT = 2;

    private static final int CONSUME_PER_TICK = 100;
    private static final double GEN_PER_MB = 0.5;
    private static final int TANK_SIZE = 8000;
    private static final int PER_UNIT = 1000;

    public static final double BUFFER_SIZE = 6000;
    public static final double BANDWIDTH = 50; // IFConstants.LATENCY_MK1

    private final ItemStackHandler inventory = new ItemStackHandler(3) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                // SlotMatterUnit(MAT_PHASE_LIQUID) for both slots, matching ContainerPhaseGen's
                // real (if slightly odd -- same quirk as ImagFusorBlockEntity's IMAG_OUTPUT) filter.
                case SLOT_LIQUID_IN, SLOT_LIQUID_OUT -> MatterUnitItem.isFilled(stack);
                case SLOT_OUTPUT -> stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
                default -> false;
            };
        }
    };

    private int liquidAmount;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> (int) getEnergy();
                case 1 -> (int) BUFFER_SIZE;
                case 2 -> liquidAmount;
                case 3 -> TANK_SIZE;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 2) {
                liquidAmount = value;
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public PhaseGenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PHASE_GEN.get(), pos, state, BUFFER_SIZE, BANDWIDTH);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public int getLiquidAmount() {
        return liquidAmount;
    }

    public int getTankSize() {
        return TANK_SIZE;
    }

    @Override
    protected double getGeneration(double required) {
        int maxDrain = (int) Math.min(CONSUME_PER_TICK, required / GEN_PER_MB);
        int drained = Math.min(maxDrain, liquidAmount);
        liquidAmount -= drained;
        return drained * GEN_PER_MB;
    }

    private static ItemStack emptyMatterUnit() {
        return new ItemStack(ModItems.MATTER_UNIT.get());
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PhaseGenBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }

        entity.updateGeneration();

        // Sink liquid: matches TilePhaseGen.update()'s real gate, INCLUDING its strict '>' (not
        // '>=') -- the tank effectively never fills past 7000mB through this path even though its
        // capacity is 8000, since 8000 - 7000 == PER_UNIT is not > PER_UNIT. A genuine original
        // quirk, not a typo here.
        ItemStack liquidIn = entity.inventory.getStackInSlot(SLOT_LIQUID_IN);
        ItemStack liquidOut = entity.inventory.getStackInSlot(SLOT_LIQUID_OUT);
        boolean outputHasRoom = liquidOut.isEmpty()
                || (ItemStack.isSameItemSameComponents(liquidOut, emptyMatterUnit()) && liquidOut.getCount() < liquidOut.getMaxStackSize());
        if (MatterUnitItem.isFilled(liquidIn) && outputHasRoom && TANK_SIZE - entity.liquidAmount > PER_UNIT) {
            entity.liquidAmount += PER_UNIT;
            entity.inventory.extractItem(SLOT_LIQUID_IN, 1, false);
            if (liquidOut.isEmpty()) {
                entity.inventory.setStackInSlot(SLOT_LIQUID_OUT, emptyMatterUnit());
            } else {
                liquidOut.grow(1);
            }
        }

        ItemStack output = entity.inventory.getStackInSlot(SLOT_OUTPUT);
        if (!output.isEmpty()) {
            entity.tryChargeStack(output);
        }

        entity.setChanged();
    }

    // --- IFluidHandler (single tank, this fluid only -- matches TilePhaseGen.fill/drain's gate)

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return liquidAmount <= 0 ? FluidStack.EMPTY : new FluidStack(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get(), liquidAmount);
    }

    @Override
    public int getTankCapacity(int tank) {
        return TANK_SIZE;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack.getFluid() == ModFluids.IMAG_PHASE_LIQUID_SOURCE.get();
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (!isFluidValid(0, resource)) {
            return 0;
        }
        int accepted = Math.min(resource.getAmount(), TANK_SIZE - liquidAmount);
        if (accepted > 0 && action.execute()) {
            liquidAmount += accepted;
            setChanged();
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (!isFluidValid(0, resource)) {
            return FluidStack.EMPTY;
        }
        return drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        int drained = Math.min(maxDrain, liquidAmount);
        if (drained <= 0) {
            return FluidStack.EMPTY;
        }
        if (action.execute()) {
            liquidAmount -= drained;
            setChanged();
        }
        return new FluidStack(ModFluids.IMAG_PHASE_LIQUID_SOURCE.get(), drained);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.phase_gen");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PhaseGenMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Liquid", liquidAmount);
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        liquidAmount = tag.getInt("Liquid");
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }
}
