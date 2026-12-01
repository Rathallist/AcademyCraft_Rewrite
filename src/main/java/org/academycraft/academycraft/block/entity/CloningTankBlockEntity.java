package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.CloningTankBlock;
import org.academycraft.academycraft.block.menu.CloningTankMenu;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.item.BloodSampleItem;
import org.academycraft.academycraft.item.ModDataComponents;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Cloning Tank logic. Put {@link #MEAT_COST} raw meat (item tag {@code academycraft:clone_organic_matter})
 * and a Blood Sample in, and the tank takes them and starts incubating a clone of the blood's owner;
 * incubation then needs a steady energy feed (Node wireless link or a battery in the energy slot) and
 * <i>pauses</i> -- never resets -- when power runs out, since it's a long job. When it completes, the
 * clone (level 1, or 2 from the advanced tank) steps out on top of the tank in Stay mode.
 * <p>
 * All numbers are new content and tunable.
 */
public class CloningTankBlockEntity extends BlockEntity implements MenuProvider, IWirelessReceiver {

    public static final int SLOT_MEAT = 0;
    public static final int SLOT_BLOOD = 1;
    public static final int SLOT_ENERGY = 2;

    public static final int MEAT_COST = 32;
    // NB: progress/total reach the screen through menu data slots, which sync as shorts -- keep
    // incubation times under 32767 ticks (~27 min) or the screen's numbers wrap.
    private static final int INCUBATION_TICKS_BASIC = 12000;     // 10 minutes
    private static final int INCUBATION_TICKS_ADVANCED = 18000;  // 15 minutes
    private static final double ENERGY_PER_TICK_BASIC = 10;
    private static final double ENERGY_PER_TICK_ADVANCED = 16;

    public static final double MAX_ENERGY = 20000;
    public static final double BANDWIDTH = 100;

    public static final TagKey<Item> ORGANIC_MATTER =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "clone_organic_matter"));

    private final ItemStackHandler inventory = new ItemStackHandler(3) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case SLOT_MEAT -> stack.is(ORGANIC_MATTER);
                case SLOT_BLOOD -> stack.getItem() instanceof BloodSampleItem && BloodSampleItem.ownerOf(stack) != null;
                case SLOT_ENERGY -> stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
                default -> false;
            };
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == SLOT_MEAT ? 64 : 1;
        }
    };

    private double energy;
    private int progress;
    @Nullable
    private UUID incubatingFor;
    private String incubatingName = "";

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> incubationTicks();
                case 2 -> (int) energy;
                case 3 -> incubatingFor != null ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                progress = value;
            } else if (index == 2) {
                energy = value;
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public CloningTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CLONING_TANK.get(), pos, state);
    }

    public boolean isAdvanced() {
        return getBlockState().getBlock() instanceof CloningTankBlock tank && tank.isAdvanced();
    }

    private int cloneLevel() {
        return isAdvanced() ? 2 : 1;
    }

    private int incubationTicks() {
        return isAdvanced() ? INCUBATION_TICKS_ADVANCED : INCUBATION_TICKS_BASIC;
    }

    private double energyPerTick() {
        return isAdvanced() ? ENERGY_PER_TICK_ADVANCED : ENERGY_PER_TICK_BASIC;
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

    private void chargeFromBattery() {
        IEnergyStorage storage = inventory.getStackInSlot(SLOT_ENERGY).getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canExtract()) {
            return;
        }
        int headroom = (int) Math.min(BANDWIDTH, MAX_ENERGY - energy);
        if (headroom > 0) {
            int extracted = storage.extractEnergy(headroom, false);
            if (extracted > 0) {
                energy += extracted;
                setChanged();
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, CloningTankBlockEntity tank) {
        tank.chargeFromBattery();
        if (tank.incubatingFor == null) {
            tank.tryStart();
        }
        if (level.getGameTime() % 20 == 0 && tank.incubatingFor != null) {
            tank.syncToClient(); // Drives the growing-clone renderer.
        }
        boolean working = false;
        if (tank.incubatingFor != null && tank.energy >= tank.energyPerTick()) {
            tank.energy -= tank.energyPerTick();
            tank.progress++;
            working = true;
            if (tank.progress >= tank.incubationTicks()) {
                tank.finish((ServerLevel) level);
            }
            tank.setChanged();
        }
        boolean lit = tank.incubatingFor != null;
        if (state.getValue(CloningTankBlock.LIT) != lit) {
            level.setBlockAndUpdate(pos, state.setValue(CloningTankBlock.LIT, lit));
        }
        if (working && level.getGameTime() % 80 == 0) {
            level.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.4f, 0.7f);
        }
    }

    /** Takes the meat + blood and starts incubating, if both are there. */
    private void tryStart() {
        ItemStack meat = inventory.getStackInSlot(SLOT_MEAT);
        ItemStack blood = inventory.getStackInSlot(SLOT_BLOOD);
        ModDataComponents.BloodOwner owner = BloodSampleItem.ownerOf(blood);
        if (owner == null || meat.getCount() < MEAT_COST) {
            return;
        }
        inventory.extractItem(SLOT_MEAT, MEAT_COST, false);
        inventory.extractItem(SLOT_BLOOD, 1, false);
        incubatingFor = owner.id();
        incubatingName = owner.name();
        progress = 0;
        setChanged();
        syncToClient();
    }

    private void finish(ServerLevel level) {
        UUID owner = incubatingFor;
        incubatingFor = null;
        progress = 0;
        syncToClient();
        if (owner == null) {
            return;
        }
        Vec3 spawn = exitSpot(level);
        CloneEntity clone = CloneEntity.create(level, owner, cloneLevel(), spawn,
                getBlockState().getValue(CloningTankBlock.FACING).toYRot());
        clone.setMode(CloneEntity.Mode.STAY);
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 0.6f);
        ServerPlayer ownerPlayer = level.getServer().getPlayerList().getPlayer(owner);
        if (ownerPlayer != null) {
            ownerPlayer.displayClientMessage(Component.translatable("gui.academycraft.cloning_tank.done",
                    cloneLevel(), worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()), false);
        }
    }

    /** Where the finished clone steps out: the front, else any side, with two free blocks of headroom;
     *  else on top of the 3-tall tank; else the front anyway. */
    private Vec3 exitSpot(Level level) {
        net.minecraft.core.Direction front = getBlockState().getValue(CloningTankBlock.FACING);
        java.util.List<net.minecraft.core.Direction> order = new java.util.ArrayList<>(java.util.List.of(front,
                front.getClockWise(), front.getCounterClockWise(), front.getOpposite()));
        for (net.minecraft.core.Direction dir : order) {
            BlockPos feet = worldPosition.relative(dir);
            if (isFree(level, feet) && isFree(level, feet.above())) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        BlockPos top = worldPosition.above(3);
        if (isFree(level, top) && isFree(level, top.above())) {
            return Vec3.atBottomCenterOf(top);
        }
        return Vec3.atBottomCenterOf(worldPosition.relative(front));
    }

    private static boolean isFree(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** Energy needed per tick to make progress (the screen shows "paused" below this). */
    public double requiredEnergyPerTick() {
        return energyPerTick();
    }

    public String getIncubatingName() {
        return incubatingName;
    }

    // ---- client sync for CloningTankRenderer (owner skin + growth) ----

    @Nullable
    public UUID getIncubatingFor() {
        return incubatingFor;
    }

    /** 0..1 incubation progress (client: as of the last sync). */
    public float getGrowth() {
        return incubatingFor == null ? 0f : Math.min(1f, (float) progress / incubationTicks());
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("Progress", progress);
        if (incubatingFor != null) {
            tag.putUUID("IncubatingFor", incubatingFor);
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        progress = tag.getInt("Progress");
        incubatingFor = tag.hasUUID("IncubatingFor") ? tag.getUUID("IncubatingFor") : null;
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

    @Override
    public Component getDisplayName() {
        return Component.translatable(isAdvanced() ? "block.academycraft.cloning_tank_advanced" : "block.academycraft.cloning_tank");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CloningTankMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        tag.putInt("Progress", progress);
        if (incubatingFor != null) {
            tag.putUUID("IncubatingFor", incubatingFor);
            tag.putString("IncubatingName", incubatingName);
        }
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        progress = tag.getInt("Progress");
        incubatingFor = tag.hasUUID("IncubatingFor") ? tag.getUUID("IncubatingFor") : null;
        incubatingName = tag.getString("IncubatingName");
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }
}
