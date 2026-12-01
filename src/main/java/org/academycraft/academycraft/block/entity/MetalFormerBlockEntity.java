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
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.menu.MetalFormerMenu;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.recipe.MetalFormerMode;
import org.academycraft.academycraft.recipe.MetalFormerRecipe;
import org.academycraft.academycraft.recipe.ModRecipes;

import java.util.Optional;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileMetalFormer} from the original: a 3-slot
 * (input/output/battery) machine that reprocesses one item into another according to its current
 * {@link MetalFormerMode}, gated on real energy ({@code TileReceiverBase}/{@code TileMetalFormer}'s
 * exact numbers: 3000 capacity, {@code IFConstants.LATENCY_MK1}=50 bandwidth, 13.3 energy/tick while
 * processing, 60-tick (not the earlier placeholder 100-tick) work cycle). Energy comes from two
 * sources, same as the original: wirelessly from a linked Node via {@link IWirelessReceiver} (same
 * contract {@link NodeBlockEntity}/{@link AbilityDeveloperBlockEntity} already use), or directly
 * from a held energy-storage item in {@link #SLOT_BATTERY} (real position (42,80) from
 * {@code ContainerMetalFormer}'s {@code SlotIFItem}) via NeoForge's per-item {@link IEnergyStorage}
 * capability -- the modern equivalent of the original's {@code EnergyItemHelper}, same pattern
 * {@link NodeBlockEntity}'s own charge slots already use.
 */
public class MetalFormerBlockEntity extends BlockEntity implements MenuProvider, IWirelessReceiver {

    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_BATTERY = 2;
    private static final int WORK_TICKS = 60;

    public static final double MAX_ENERGY = 3000;
    public static final double BANDWIDTH = 50; // IFConstants.LATENCY_MK1
    private static final double CONSUME_PER_TICK = 13.3;

    private final ItemStackHandler inventory = new ItemStackHandler(3) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == SLOT_INPUT || slot == SLOT_BATTERY;
        }
    };

    private MetalFormerMode mode = MetalFormerMode.PLATE;
    private int progress;
    private double energy;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> WORK_TICKS;
                case 2 -> mode.ordinal();
                case 3 -> (int) energy;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                progress = value;
            } else if (index == 2) {
                mode = MetalFormerMode.values()[value];
            } else if (index == 3) {
                energy = value;
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public MetalFormerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.METAL_FORMER.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public MetalFormerMode getMode() {
        return mode;
    }

    /** Progress toward completing the current recipe, 0-1. Kept in sync via {@link #containerData}. */
    public float getProgress() {
        return (float) progress / WORK_TICKS;
    }

    public double getEnergy() {
        return energy;
    }

    public double getMaxEnergy() {
        return MAX_ENERGY;
    }

    // Matches AbilityDeveloperBlockEntity.receiveEnergy -- only caps by headroom, not BANDWIDTH,
    // since this project's re-derived IWirelessReceiver has no getBandwidth() for the pusher (Node)
    // to consult; the Node's own bandwidth is already the real-world throttle on transfer rate.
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

    /** Matches TileMetalFormer.update()'s battery-slot handling: pulls energy from a held item, capped by bandwidth/headroom. */
    private boolean updateBatteryCharge() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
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

    public void cycleMode(int direction) {
        mode = direction < 0 ? mode.previous() : mode.next();
        progress = 0;
        setChanged();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MetalFormerBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }

        if (entity.updateBatteryCharge()) {
            entity.setChanged();
        }

        ItemStack input = entity.inventory.getStackInSlot(SLOT_INPUT);
        Optional<RecipeHolder<MetalFormerRecipe>> match = input.isEmpty()
                ? Optional.empty()
                : level.getRecipeManager()
                        .getRecipeFor(ModRecipes.METAL_FORMER_TYPE.get(), new SingleRecipeInput(input), level)
                        .filter(holder -> holder.value().mode() == entity.mode);

        if (match.isEmpty()) {
            if (entity.progress != 0) {
                entity.progress = 0;
                entity.setChanged();
            }
            return;
        }

        MetalFormerRecipe recipe = match.get().value();
        ItemStack result = recipe.getResultItem(level.registryAccess());
        ItemStack output = entity.inventory.getStackInSlot(SLOT_OUTPUT);
        boolean canOutput = output.isEmpty()
                || (ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize());
        if (!canOutput) {
            if (entity.progress != 0) {
                entity.progress = 0;
                entity.setChanged();
            }
            return;
        }

        // Matches TileMetalFormer.update(): each tick of progress costs real energy pulled from the
        // internal buffer (fed wirelessly by a linked Node); if there isn't enough, the job resets
        // instead of stalling, same as an unmet recipe/output-full check above.
        if (!entity.tryConsumeEnergy(CONSUME_PER_TICK)) {
            if (entity.progress != 0) {
                entity.progress = 0;
                entity.setChanged();
            }
            return;
        }

        entity.progress++;
        if (entity.progress >= WORK_TICKS) {
            entity.progress = 0;
            entity.inventory.extractItem(SLOT_INPUT, recipe.inputCount(), false);
            if (output.isEmpty()) {
                entity.inventory.setStackInSlot(SLOT_OUTPUT, result.copy());
            } else {
                output.grow(result.getCount());
            }
        }
        entity.setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.metal_former");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MetalFormerMenu(containerId, playerInventory, this);
    }

    // No saveAdditional/loadAdditional existed before the energy field was added -- inventory/mode/
    // progress weren't persisted either (a pre-existing gap, not introduced here), so all four are
    // saved together now rather than leaving energy persisted but items lost on reload.
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        tag.putInt("Progress", progress);
        tag.putInt("Mode", mode.ordinal());
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        progress = tag.getInt("Progress");
        mode = MetalFormerMode.values()[tag.getInt("Mode")];
        if (tag.contains("Inventory")) {
            CompoundTag invTag = tag.getCompound("Inventory");
            // ItemStackHandler.deserializeNBT trusts its own saved "Size" field unconditionally
            // (setSize(nbt.getInt("Size"))) -- a world with an existing Metal Former saved before
            // the battery slot was added has Size=2 in its NBT, which would resize the handler back
            // down to 2 and crash the very next tick when updateBatteryCharge() reads slot 2
            // ("Slot 2 not in valid range - [0,2)"). Patching the stored size up first (not calling
            // setSize ourselves, which would wipe the just-about-to-load items) keeps slots 0/1's
            // saved contents intact and simply leaves the new slot 2 empty.
            if (!invTag.contains("Size") || invTag.getInt("Size") < 3) {
                invTag.putInt("Size", 3);
            }
            inventory.deserializeNBT(registries, invTag);
        }
    }
}
