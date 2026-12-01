package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.block.menu.FabricatorMenu;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.recipe.FabricatorRecipe;
import org.academycraft.academycraft.recipe.ModRecipes;

import java.util.ArrayList;
import java.util.List;

/**
 * The Fabricator machine (user design 2026-11-11, rework): no crafting grid. It has its own
 * {@link #STORAGE_SLOTS}-slot storage (fillable by hand or hoppers/pipes) and an energy buffer; the
 * player picks one of their learned schematics and presses Manufacture: the ingredients are taken
 * right away (machine storage first, then the player's inventory) and a job starts. The job takes the
 * recipe's {@code time} ticks (complex items like the tanks take minutes) and draws
 * {@link #ENERGY_PER_INGREDIENT} per ingredient spread over that time -- pausing, not failing, when
 * power runs out. The finished item goes to the {@link #SLOT_OUTPUT output slot}; one job at a time.
 * <p>
 * A later upgraded tier is planned: a craft queue (x times recipe A, then y times recipe B) with an
 * output slot -- not built yet.
 */
public class FabricatorBlockEntity extends BlockEntity implements MenuProvider, IWirelessReceiver {

    public static final int STORAGE_SLOTS = 18;
    public static final int SLOT_ENERGY = STORAGE_SLOTS;
    public static final int SLOT_OUTPUT = STORAGE_SLOTS + 1;
    public static final double MAX_ENERGY = 20000;
    public static final double BANDWIDTH = 100;
    public static final int ENERGY_PER_INGREDIENT = 150;

    private final ItemStackHandler inventory = new ItemStackHandler(STORAGE_SLOTS + 2) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot == SLOT_OUTPUT) {
                return false; // Take-only.
            }
            return slot != SLOT_ENERGY || stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
        }
    };

    private double energy;
    // Current job (none when jobResult is empty).
    private ItemStack jobResult = ItemStack.EMPTY;
    private int progress;
    private int total;
    private double energyPerTick;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> (int) energy;
                case 1 -> progress;
                case 2 -> jobResult.isEmpty() ? 0 : total;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                energy = value;
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public ItemStack getJobResult() {
        return jobResult;
    }

    // Client needs the current job's item for the screen icon.
    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (!jobResult.isEmpty()) {
            tag.put("JobResult", jobResult.save(registries));
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        jobResult = tag.contains("JobResult") ? ItemStack.parseOptional(registries, tag.getCompound("JobResult")) : ItemStack.EMPTY;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt,
                             HolderLookup.Provider registries) {
        handleUpdateTag(pkt.getTag(), registries);
    }

    public FabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FABRICATOR.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    @Override
    public double receiveEnergy(double maxAmount) {
        double accepted = Math.min(maxAmount, MAX_ENERGY - energy);
        if (accepted > 0) {
            energy += accepted;
            setChanged();
        }
        return accepted;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, FabricatorBlockEntity fab) {
        fab.tickJob(level);
        IEnergyStorage storage = fab.inventory.getStackInSlot(SLOT_ENERGY).getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage != null && storage.canExtract()) {
            int headroom = (int) Math.min(BANDWIDTH, MAX_ENERGY - fab.energy);
            if (headroom > 0) {
                int extracted = storage.extractEnergy(headroom, false);
                if (extracted > 0) {
                    fab.energy += extracted;
                    fab.setChanged();
                }
            }
        }
    }

    private void tickJob(Level level) {
        if (jobResult.isEmpty()) {
            return;
        }
        if (progress < total) {
            if (energy >= energyPerTick) {
                energy -= energyPerTick;
                progress++;
                setChanged();
            }
            return;
        }
        // Done: deliver into the output slot (waits while it's full of something else).
        ItemStack out = inventory.getStackInSlot(SLOT_OUTPUT);
        if (out.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUTPUT, jobResult.copy());
        } else if (ItemStack.isSameItemSameComponents(out, jobResult) && out.getCount() + jobResult.getCount() <= out.getMaxStackSize()) {
            out.grow(jobResult.getCount());
            inventory.setStackInSlot(SLOT_OUTPUT, out);
        } else {
            return;
        }
        jobResult = ItemStack.EMPTY;
        progress = total = 0;
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5f, 1.6f);
    }

    /** The non-empty ingredient cells of a recipe (one item each). */
    public static List<Ingredient> ingredientsOf(FabricatorRecipe recipe) {
        List<Ingredient> list = new ArrayList<>();
        for (Ingredient ingredient : recipe.pattern().ingredients()) {
            if (!ingredient.isEmpty()) {
                list.add(ingredient);
            }
        }
        return list;
    }

    public static int energyCost(FabricatorRecipe recipe) {
        return ingredientsOf(recipe).size() * ENERGY_PER_INGREDIENT;
    }

    /** Server: try to manufacture {@code recipeId} for {@code player}; reports failures to them. */
    public void manufacture(ServerPlayer player, ResourceLocation recipeId) {
        if (level == null) {
            return;
        }
        RecipeHolder<?> holder = level.getRecipeManager().byKey(recipeId).orElse(null);
        if (holder == null || !(holder.value() instanceof FabricatorRecipe recipe)
                || holder.value().getType() != ModRecipes.FABRICATOR_TYPE.get()) {
            return;
        }
        if (!player.getData(ModAttachments.SCHEMATIC_DATA).isUnlocked(recipe.schematic())) {
            player.displayClientMessage(Component.translatable("gui.academycraft.fabricator.locked"), true);
            return;
        }
        if (!jobResult.isEmpty()) {
            player.displayClientMessage(Component.translatable("gui.academycraft.fabricator.busy"), true);
            return;
        }
        int cost = energyCost(recipe);
        List<Ingredient> needed = ingredientsOf(recipe);
        List<ItemStack> sources = sources(player);
        int[] taken = new int[sources.size()];
        for (Ingredient ingredient : needed) {
            boolean found = false;
            for (int i = 0; i < sources.size(); i++) {
                ItemStack stack = sources.get(i);
                if (stack.getCount() - taken[i] > 0 && ingredient.test(stack)) {
                    taken[i]++;
                    found = true;
                    break;
                }
            }
            if (!found) {
                player.displayClientMessage(Component.translatable("gui.academycraft.fabricator.missing"), true);
                return;
            }
        }
        // All present: consume (keeping crafting remainders) and hand over the result.
        for (int i = 0; i < sources.size(); i++) {
            if (taken[i] == 0) {
                continue;
            }
            ItemStack stack = sources.get(i);
            ItemStack remainder = stack.getCraftingRemainingItem();
            stack.shrink(taken[i]);
            if (!remainder.isEmpty()) {
                remainder.setCount(taken[i]);
                give(player, remainder);
            }
        }
        player.getInventory().setChanged();
        jobResult = recipe.assemble(null, level.registryAccess());
        total = Math.max(1, recipe.time());
        progress = 0;
        energyPerTick = (double) cost / total;
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5f, 1.4f);
    }

    /** Machine storage first, then the player's main inventory -- live stacks, shrunk in place. */
    private List<ItemStack> sources(Player player) {
        List<ItemStack> list = new ArrayList<>();
        for (int i = 0; i < STORAGE_SLOTS; i++) {
            list.add(inventory.getStackInSlot(i));
        }
        list.addAll(player.getInventory().items);
        return list;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.fabricator");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new FabricatorMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        tag.put("Inventory", inventory.serializeNBT(registries));
        if (!jobResult.isEmpty()) {
            tag.put("JobResult", jobResult.save(registries));
            tag.putInt("JobProgress", progress);
            tag.putInt("JobTotal", total);
            tag.putDouble("JobEnergyPerTick", energyPerTick);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
            // Saves from before the output slot existed have fewer slots: grow back, keeping the items.
            int wanted = STORAGE_SLOTS + 2;
            if (inventory.getSlots() != wanted) {
                java.util.List<ItemStack> old = new java.util.ArrayList<>();
                for (int i = 0; i < inventory.getSlots(); i++) {
                    old.add(inventory.getStackInSlot(i));
                }
                inventory.setSize(wanted);
                for (int i = 0; i < Math.min(old.size(), wanted); i++) {
                    inventory.setStackInSlot(i, old.get(i));
                }
            }
        }
        jobResult = tag.contains("JobResult") ? ItemStack.parseOptional(registries, tag.getCompound("JobResult")) : ItemStack.EMPTY;
        progress = tag.getInt("JobProgress");
        total = tag.getInt("JobTotal");
        energyPerTick = tag.getDouble("JobEnergyPerTick");
    }
}
