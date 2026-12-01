package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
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
import org.academycraft.academycraft.block.WindGenBaseBlock;
import org.academycraft.academycraft.block.WindGeneratorConsts;
import org.academycraft.academycraft.block.menu.WindGenBaseMenu;

import javax.annotation.Nullable;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileWindGenBase}: master position of the base
 * multiblock (1 part above it), a real energy producer whose output scales with altitude, gated by
 * a variable-height pillar stack topped by a {@link WindGenMainBlockEntity}. Real numbers:
 * bufferSize=20000, bandwidth={@code IFConstants.LATENCY_MK3}=300, MAX_GENERATION_SPEED=15.
 * <p>
 * {@code mainTile}/{@code noObstacle}/{@code completeness} are cached, non-persisted, server-only
 * scan results (re-derived every 10 ticks by {@link #updateMainTile()}, exactly matching the
 * original's {@code TickScheduler.every(10)} -- nothing here needs saving, a reload just re-scans).
 */
public class WindGenBaseBlockEntity extends GeneratorBlockEntity implements MenuProvider {

    public static final int SLOT_BATTERY = 0;

    public static final double BUFFER_SIZE = 20000;
    public static final double BANDWIDTH = 300; // IFConstants.LATENCY_MK3
    public static final double MAX_GENERATION_SPEED = 15;

    public enum Completeness {
        BASE_ONLY, NO_TOP, COMPLETE, COMPLETE_NOT_WORKING
    }

    @Nullable
    private WindGenMainBlockEntity mainTile;
    private boolean noObstacle;
    private Completeness completeness = Completeness.BASE_ONLY;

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

    // Client-side storage for the synced values below -- addDataSlots wraps each index in a DataSlot
    // that the SERVER reads via get() (computed live from this entity's own fields) and the CLIENT
    // writes via set() once a change is broadcast. Without somewhere for the client's set() to land,
    // the client's own get() calls keep recomputing from ITS copy of this entity's fields (energy
    // always 0, completeness always BASE_ONLY, mainTile always null -- a client-side block entity has
    // no reason to ever see those become non-default) -- the GUI would show 0 energy and a stuck
    // BASE_ONLY icon stack forever regardless of real server-side generation.
    private final int[] clientData = new int[3];

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            if (level != null && level.isClientSide) {
                return index >= 0 && index < clientData.length ? clientData[index] : 0;
            }
            return switch (index) {
                case 0 -> (int) getEnergy();
                case 1 -> (int) BUFFER_SIZE;
                case 2 -> getCompleteness().ordinal();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index >= 0 && index < clientData.length) {
                clientData[index] = value;
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public WindGenBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WINDGEN_BASE.get(), pos, state, BUFFER_SIZE, BANDWIDTH);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    /** Drives the disabled-texture blockstate flip ({@code te.isComplete()} in the original). */
    public boolean isComplete() {
        return completeness == Completeness.COMPLETE;
    }

    /** Drives the GUI's 3-icon alpha fade -- {@code TileWindGenBase.getCompleteness()} verbatim. */
    public Completeness getCompleteness() {
        if (completeness == Completeness.COMPLETE) {
            return shouldGenerate() ? Completeness.COMPLETE : Completeness.COMPLETE_NOT_WORKING;
        }
        return completeness;
    }

    private boolean shouldGenerate() {
        return completeness == Completeness.COMPLETE && mainTile != null && mainTile.isNoObstacle() && mainTile.isFanInstalled();
    }

    @Override
    protected double getGeneration(double required) {
        return Math.min(required, getSimulatedGeneration());
    }

    /** {@code TileWindGenBase.getSimulatedGeneration} verbatim, including the real height-factor
     *  formula ({@code Mth.lerp(t, a, b)} takes the interpolation factor FIRST, unlike the
     *  original's {@code MathUtils.lerp(a, b, t)} -- transposing the arguments here would silently
     *  wreck the curve). Uses the MAIN tile's Y, not the base's own. */
    private double getSimulatedGeneration() {
        if (!shouldGenerate()) {
            return 0.0;
        }
        int y = mainTile.getBlockPos().getY();
        double heightFactor = Mth.lerp(Mth.clamp((y - 70.0) / 90.0, 0.0, 1.0), 0.5, 1.0);
        return heightFactor * MAX_GENERATION_SPEED;
    }

    /** {@code TileWindGenBase.updateMainTile} verbatim: scans straight up from this base looking
     *  for a pillar stack (8-40 tall) topped by a {@link WindGenMainBlockEntity}'s master position. */
    private void updateMainTile(Level level) {
        WindGenMainBlockEntity found = null;
        Completeness comp;
        int pillars = 0;

        BlockPos p = getBlockPos();
        for (int y = p.getY() + 2; ; ++y) {
            BlockPos pos = new BlockPos(p.getX(), y, p.getZ());
            var block = level.getBlockState(pos).getBlock();

            if (block instanceof org.academycraft.academycraft.block.WindGenPillarBlock) {
                ++pillars;
                if (pillars > WindGeneratorConsts.MAX_PILLARS) {
                    comp = Completeness.NO_TOP;
                    found = null;
                    break;
                }
            } else if (level.getBlockEntity(pos) instanceof WindGenMainBlockEntity gen) {
                if (pillars >= WindGeneratorConsts.MIN_PILLARS) {
                    found = gen;
                    comp = Completeness.COMPLETE;
                } else {
                    comp = Completeness.NO_TOP;
                }
                break;
            } else {
                comp = pillars < WindGeneratorConsts.MIN_PILLARS ? Completeness.BASE_ONLY : Completeness.NO_TOP;
                break;
            }
        }

        this.mainTile = found;
        this.completeness = comp;
    }

    private void updateChargeOut() {
        ItemStack stack = inventory.getStackInSlot(SLOT_BATTERY);
        if (!stack.isEmpty()) {
            tryChargeStack(stack);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WindGenBaseBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }

        if (level.getGameTime() % 10 == 0) {
            entity.updateMainTile(level);
            entity.noObstacle = entity.mainTile != null && entity.mainTile.isNoObstacle();

            boolean working = entity.isComplete();
            if (state.getValue(WindGenBaseBlock.WORKING) != working) {
                level.setBlockAndUpdate(pos, state.setValue(WindGenBaseBlock.WORKING, working));
            }
        }

        entity.updateGeneration();
        entity.updateChargeOut();
        entity.setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.windgen_base");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WindGenBaseMenu(containerId, playerInventory, this);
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
