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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.ImagFusorBlock;
import org.academycraft.academycraft.block.menu.ImagFusorMenu;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.fluid.ModFluids;
import org.academycraft.academycraft.item.MatterUnitItem;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.recipe.ImagFusorRecipe;
import org.academycraft.academycraft.recipe.ModRecipes;

import java.util.Optional;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileImagFusor}: a 5-slot machine (crystal in/out,
 * matter-unit in/out, battery) that fuses one crystal tier into the next using Imag Phase Liquid
 * stored in an internal tank, plus an always-on "drink a filled Matter Unit into the tank, hand
 * back an empty one" side job independent of the crafting state.
 * <p>
 * Real constants from the original's constructor ({@code super("imag_fusor", 5, 2000,
 * IFConstants.LATENCY_MK1)}) and fields: 2000 max energy, 50 bandwidth (same
 * {@code LATENCY_MK1} as {@link MetalFormerBlockEntity}), 12 energy/tick while working, 120-tick
 * work cycle ({@code WORK_SPEED = 1.0/120}), 8000mB tank, 1000mB per Matter Unit.
 * <p>
 * Unlike the original, which commits to a {@code currentRecipe} object (persisted across ticks and
 * saved/loaded by list index) the moment one is found and only re-checks it every 10 ticks, this
 * port re-derives the matching {@link ImagFusorRecipe} from {@code SLOT_INPUT}'s item via the
 * {@code RecipeManager} every tick -- the same simplification {@link MetalFormerBlockEntity} already
 * makes. Since the original's own {@code updateWork()} aborts (resets progress to 0, drops
 * {@code currentRecipe}) the instant any gate fails, the two are behaviorally equivalent: a match
 * failing for any reason resets progress immediately either way, and there's no persisted state to
 * lose across a save/reload since it's just recomputed from the slot contents.
 */
public class ImagFusorBlockEntity extends BlockEntity implements MenuProvider, IWirelessReceiver, IFluidHandler {

    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_IMAG_INPUT = 2;
    public static final int SLOT_ENERGY_INPUT = 3;
    public static final int SLOT_IMAG_OUTPUT = 4;

    private static final int WORK_TICKS = 120;
    private static final double CONSUME_PER_TICK = 12;
    private static final int TANK_SIZE = 8000;
    private static final int PER_UNIT = 1000;

    public static final double MAX_ENERGY = 2000;
    public static final double BANDWIDTH = 50; // IFConstants.LATENCY_MK1

    private final ItemStackHandler inventory = new ItemStackHandler(5) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                // SlotCrystal(slot==0): valid iff some ImagFusorRecipe's ingredient matches.
                case SLOT_INPUT -> hasRecipeFor(ImagFusorBlockEntity.this, stack);
                // SlotMatterUnit(MAT_PHASE_LIQUID): both matter-unit slots only accept filled
                // units, matching ContainerImagFusor's real (if slightly odd -- the output slot
                // technically accepts manual filled-unit insertion too) slot validity.
                case SLOT_IMAG_INPUT, SLOT_IMAG_OUTPUT -> MatterUnitItem.isFilled(stack);
                case SLOT_ENERGY_INPUT -> stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
                default -> false;
            };
        }
    };

    private int progress;
    private double energy;
    private int liquidAmount;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> WORK_TICKS;
                case 2 -> (int) energy;
                case 3 -> liquidAmount;
                case 4 -> currentRequiredLiquid();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                progress = value;
            } else if (index == 2) {
                energy = value;
            } else if (index == 3) {
                liquidAmount = value;
            }
        }

        @Override
        public int getCount() {
            return 5;
        }
    };

    public ImagFusorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IMAG_FUSOR.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public float getProgress() {
        return (float) progress / WORK_TICKS;
    }

    public double getEnergy() {
        return energy;
    }

    public double getMaxEnergy() {
        return MAX_ENERGY;
    }

    public int getLiquidAmount() {
        return liquidAmount;
    }

    public int getTankSize() {
        return TANK_SIZE;
    }

    /** 0 if idle (no recipe matches the current SLOT_INPUT item) -- backs the "IDLE"/mB-needed label. */
    private int currentRequiredLiquid() {
        ItemStack input = inventory.getStackInSlot(SLOT_INPUT);
        if (input.isEmpty() || level == null) {
            return 0;
        }
        return level.getRecipeManager()
                .getRecipeFor(ModRecipes.IMAG_FUSOR_TYPE.get(), new SingleRecipeInput(input), level)
                .map(holder -> holder.value().liquidAmount())
                .orElse(0);
    }

    /** Matches SlotCrystal's isItemValid(slot==0): true if ANY ImagFusorRecipe's ingredient
     *  matches, not just the one implied by what's already in the slot. */
    private static boolean hasRecipeFor(BlockEntity entity, ItemStack stack) {
        Level level = entity.getLevel();
        if (level == null) {
            return false;
        }
        return level.getRecipeManager().getAllRecipesFor(ModRecipes.IMAG_FUSOR_TYPE.get()).stream()
                .anyMatch(holder -> holder.value().ingredient().test(stack));
    }

    // Same headroom-only cap as MetalFormerBlockEntity.receiveEnergy -- see its class doc.
    @Override
    public double receiveEnergy(double maxAmount) {
        double accepted = Math.min(maxAmount, MAX_ENERGY - energy);
        if (accepted > 0) {
            energy += accepted;
            setChanged();
        }
        return accepted;
    }

    private boolean tryConsumeEnergy(double amount) {
        if (energy < amount) {
            return false;
        }
        energy -= amount;
        return true;
    }

    /** Matches TileImagFusor.update()'s battery-slot handling: pulls energy from a held item, capped by bandwidth/headroom. */
    private boolean updateBatteryCharge() {
        ItemStack stack = inventory.getStackInSlot(SLOT_ENERGY_INPUT);
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canExtract()) {
            return false;
        }
        int headroom = (int) Math.min(BANDWIDTH, MAX_ENERGY - energy);
        if (headroom <= 0) {
            return false;
        }
        int extracted = storage.extractEnergy(headroom, false);
        if (extracted > 0) {
            energy += extracted;
            return true;
        }
        return false;
    }

    /** Always-on side job (independent of crafting): drink a filled Matter Unit into the tank,
     *  hand back an empty one. Matches TileImagFusor.update()'s "Update liquid" block exactly,
     *  including gating on both output-slot room AND tank headroom before consuming the input. */
    private void updateMatterUnitFill() {
        ItemStack imagInput = inventory.getStackInSlot(SLOT_IMAG_INPUT);
        ItemStack imagOutput = inventory.getStackInSlot(SLOT_IMAG_OUTPUT);
        boolean outputHasRoom = imagOutput.isEmpty()
                || (ItemStack.isSameItemSameComponents(imagOutput, emptyMatterUnit()) && imagOutput.getCount() < imagOutput.getMaxStackSize());
        if (MatterUnitItem.isFilled(imagInput) && outputHasRoom && liquidAmount + PER_UNIT <= TANK_SIZE) {
            liquidAmount += PER_UNIT;
            inventory.extractItem(SLOT_IMAG_INPUT, 1, false);
            if (imagOutput.isEmpty()) {
                inventory.setStackInSlot(SLOT_IMAG_OUTPUT, emptyMatterUnit());
            } else {
                imagOutput.grow(1);
            }
            setChanged();
        }
    }

    private static ItemStack emptyMatterUnit() {
        return new ItemStack(ModItems.MATTER_UNIT.get());
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ImagFusorBlockEntity entity) {
        if (level.isClientSide) {
            org.academycraft.academycraft.client.ImagFusorSounds.update(level, pos, state.getValue(ImagFusorBlock.LIT));
            return;
        }

        if (entity.updateBatteryCharge()) {
            entity.setChanged();
        }
        entity.updateMatterUnitFill();

        boolean working = entity.updateWork(level);
        if (state.getValue(ImagFusorBlock.LIT) != working) {
            level.setBlockAndUpdate(pos, state.setValue(ImagFusorBlock.LIT, working));
        }
    }

    /** @return whether progress advanced this tick (drives the LIT blockstate / light level). */
    private boolean updateWork(Level level) {
        ItemStack input = inventory.getStackInSlot(SLOT_INPUT);
        if (input.isEmpty()) {
            resetProgress();
            return false;
        }

        Optional<RecipeHolder<ImagFusorRecipe>> match = level.getRecipeManager()
                .getRecipeFor(ModRecipes.IMAG_FUSOR_TYPE.get(), new SingleRecipeInput(input), level);
        if (match.isEmpty()) {
            resetProgress();
            return false;
        }

        ImagFusorRecipe recipe = match.get().value();
        ItemStack result = recipe.getResultItem(level.registryAccess());
        ItemStack output = inventory.getStackInSlot(SLOT_OUTPUT);
        boolean canOutput = output.isEmpty()
                || (ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize());
        if (!canOutput || liquidAmount < recipe.liquidAmount() || !tryConsumeEnergy(CONSUME_PER_TICK)) {
            resetProgress();
            return false;
        }

        progress++;
        if (progress >= WORK_TICKS) {
            progress = 0;
            liquidAmount -= recipe.liquidAmount();
            inventory.extractItem(SLOT_INPUT, recipe.inputCount(), false);
            if (output.isEmpty()) {
                inventory.setStackInSlot(SLOT_OUTPUT, result.copy());
            } else {
                output.grow(result.getCount());
            }
        }
        setChanged();
        return true;
    }

    private void resetProgress() {
        if (progress != 0) {
            progress = 0;
            setChanged();
        }
    }

    // --- IFluidHandler (single tank, this fluid only -- matches TileImagFusor.fill/drain's gate)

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
        return Component.translatable("block.academycraft.imag_fusor");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ImagFusorMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        tag.putInt("Progress", progress);
        tag.putInt("Liquid", liquidAmount);
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        progress = tag.getInt("Progress");
        liquidAmount = tag.getInt("Liquid");
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }
}
