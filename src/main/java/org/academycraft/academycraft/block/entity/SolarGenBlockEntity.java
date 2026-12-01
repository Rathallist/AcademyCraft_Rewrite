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
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.menu.SolarGenMenu;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileSolarGen}: a single-battery-slot generator whose
 * output depends purely on the world's own daylight/weather state, no fuel input at all. Real
 * formula from {@code getGeneration}/{@code canGenerate} (ported verbatim, including the literal
 * time-of-day check rather than a vanilla {@code isDay()} helper -- the original's own {@code time
 * &gt;= 0 && time &lt;= 12500} window, not vanilla's slightly different day/night boundary):
 * clear daytime sky = 3.0 IF/tick, rain cuts that to 0.6 (×0.2), night or no sky = 0.
 * <p>
 * The original ({@code IMultiTile}/{@code InfoBlockMulti}) turned out to be a single block with
 * render-bounding-box/rotation-pivot support for an oversized OBJ model via a custom TESR that was
 * never actually built (commented out in the source, {@code RenderSolarGen} unused) -- the real
 * shipped asset dump's own blockstate/model is a plain single-variant {@code cube_all}. This port
 * matches what actually rendered, a normal single {@link org.academycraft.academycraft.block.SolarGenBlock},
 * not a multiblock.
 */
public class SolarGenBlockEntity extends GeneratorBlockEntity implements MenuProvider {

    public static final int SLOT_BATTERY = 0;

    public static final double BUFFER_SIZE = 1000;
    public static final double BANDWIDTH = 100; // IFConstants.LATENCY_MK2

    public enum SolarStatus {
        STOPPED, WEAK, STRONG
    }

    private final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
        }
    };

    private SolarStatus status = SolarStatus.STOPPED;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> (int) getEnergy();
                case 1 -> (int) BUFFER_SIZE;
                case 2 -> status.ordinal();
                // Scaled x100 for 2-decimal display precision through an int-only ContainerData
                // (matches the original's own "%.2f IF/T" gen_speed label).
                case 3 -> (int) Math.round(currentRate() * 100);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 2) {
                status = SolarStatus.values()[value];
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public SolarGenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_GEN.get(), pos, state, BUFFER_SIZE, BANDWIDTH);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public SolarStatus getStatus() {
        return status;
    }

    private boolean canGenerate(Level level) {
        long time = level.getDayTime() % 24000;
        boolean isDay = time >= 0 && time <= 12500;
        return isDay && level.canSeeSky(getBlockPos().above());
    }

    /** Pure function of world state (no side effects, unlike Phase Gen's tank-draining
     *  {@code getGeneration}) -- safe to call again here purely for the GUI's rate display,
     *  matching the original's own {@code tile.getGeneration(1024)} in {@code GuiSolarGen}. */
    private double currentRate() {
        if (level == null) {
            return 0;
        }
        double brightLev = canGenerate(level) ? 1.0 : 0.0;
        brightLev *= level.isRaining() ? 0.2 : 1.0;
        return brightLev * 3.0;
    }

    @Override
    protected double getGeneration(double required) {
        return Math.min(required, currentRate());
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SolarGenBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }

        entity.updateGeneration();
        entity.status = !entity.canGenerate(level) ? SolarStatus.STOPPED : level.isRaining() ? SolarStatus.WEAK : SolarStatus.STRONG;

        ItemStack battery = entity.inventory.getStackInSlot(SLOT_BATTERY);
        if (!battery.isEmpty()) {
            entity.tryChargeStack(battery);
        }

        entity.setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.solar_gen");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SolarGenMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
    }
}
