package org.academycraft.academycraft.block.entity;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.SupercomputerCoreBlock;
import org.academycraft.academycraft.energy.IWirelessReceiver;

/**
 * Vector Manipulation L5 supercomputer (user design 2026-11-17): a FREE-FORM multiblock -- this core plus any Server
 * Racks and Cooling Units touching it or each other (flood fill, at most {@link #MAX_BLOCKS} blocks). Each cooling unit
 * keeps {@link #RACKS_PER_COOLER} racks cool; extra racks overheat and don't count. It runs on wireless energy from a
 * Node ({@link #DRAIN_BASE} + {@link #DRAIN_PER_RACK} x working racks IF / tick); out of energy = offline. ALL tuning
 * here; the choker link / CP bonus is ability.vanilla.vecmanip.VecLink.
 * <p>
 * Online cores are listed in {@link #ONLINE} (dimension + pos -> working racks) so VecLink can check a player's link
 * without loading anything.
 */
public class SupercomputerBlockEntity extends BlockEntity implements IWirelessReceiver {

    public static final int MAX_BLOCKS = 64, RACKS_PER_COOLER = 4, SCAN_INTERVAL = 20;
    public static final double MAX_ENERGY = 20000, DRAIN_BASE = 5, DRAIN_PER_RACK = 3;

    /** Online cores: where -> working racks. Server side only. */
    private static final Map<GlobalPos, Integer> ONLINE = new HashMap<>();

    private double energy;
    private int racks, coolers, working;
    private boolean online;

    public SupercomputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUPERCOMPUTER.get(), pos, state);
    }

    /** Working racks of the online core at {@code where}; -1 = not online (destroyed, unpowered, unloaded...). */
    public static int workingRacks(GlobalPos where) {
        Integer n = ONLINE.get(where);
        return n == null ? -1 : n;
    }

    public static void clearAll() {
        ONLINE.clear();
    }

    @Override
    public double receiveEnergy(double maxAmount) {
        double accepted = Math.min(maxAmount, MAX_ENERGY - energy);
        if (accepted > 0) {
            energy += accepted;
            setChanged();
        }
        return Math.max(0, accepted);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SupercomputerBlockEntity be) {
        if (level.isClientSide) {
            return;
        }
        if (level.getGameTime() % SCAN_INTERVAL == 0 || be.racks + be.coolers == 0 && level.getGameTime() % 5 == 0) {
            be.scan();
        }
        double drain = DRAIN_BASE + DRAIN_PER_RACK * be.working;
        boolean powered = be.energy >= drain;
        if (powered) {
            be.energy -= drain;
            be.setChanged();
        }
        be.setOnline(level, pos, state, powered && be.working > 0);
    }

    /** Flood fill over racks / coolers touching the core (or each other). */
    private void scan() {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(worldPosition);
        queue.add(worldPosition);
        int r = 0, c = 0;
        while (!queue.isEmpty() && seen.size() < MAX_BLOCKS) {
            BlockPos at = queue.poll();
            for (Direction dir : Direction.values()) {
                BlockPos next = at.relative(dir);
                if (seen.contains(next) || !level.isLoaded(next)) {
                    continue;
                }
                BlockState st = level.getBlockState(next);
                boolean rack = st.is(ModBlocks.SERVER_RACK.get()), cooler = st.is(ModBlocks.COOLING_UNIT.get());
                if (!rack && !cooler) {
                    continue;
                }
                seen.add(next);
                queue.add(next);
                if (rack) {
                    r++;
                } else {
                    c++;
                }
                if (seen.size() >= MAX_BLOCKS) {
                    break;
                }
            }
        }
        racks = r;
        coolers = c;
        working = Math.min(r, c * RACKS_PER_COOLER);
    }

    private void setOnline(Level level, BlockPos pos, BlockState state, boolean on) {
        GlobalPos key = GlobalPos.of(level.dimension(), pos);
        if (on) {
            ONLINE.put(key, working);
        } else {
            ONLINE.remove(key);
        }
        if (online != on) {
            online = on;
            if (state.hasProperty(SupercomputerCoreBlock.ONLINE)) {
                level.setBlock(pos, state.setValue(SupercomputerCoreBlock.ONLINE, on), 3);
            }
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) {
            ONLINE.remove(GlobalPos.of(level.dimension(), worldPosition));
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) {
            ONLINE.remove(GlobalPos.of(level.dimension(), worldPosition));
        }
    }

    public int getRacks() {
        return racks;
    }

    public int getCoolers() {
        return coolers;
    }

    public int getWorking() {
        return working;
    }

    public double getEnergy() {
        return energy;
    }

    public boolean isOnline() {
        return online;
    }

    public double drainPerTick() {
        return DRAIN_BASE + DRAIN_PER_RACK * working;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
    }

    @Nullable
    public static SupercomputerBlockEntity at(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SupercomputerBlockEntity be ? be : null;
    }
}
