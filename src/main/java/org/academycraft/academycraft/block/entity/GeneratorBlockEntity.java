package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.academycraft.academycraft.energy.IWirelessGenerator;

/**
 * Shared base for the two Imag-energy producer machines (Phase Generator, Solar Generator).
 * Mirrors {@code cn.academy.block.tileentity.TileGeneratorBase} exactly: an internal
 * {@code energy} buffer capped at {@code bufferSize}, topped up every tick by
 * {@link #getGeneration(double)} (called with the buffer's current headroom, same as the
 * original's {@code required = bufferSize - energy; energy += getGeneration(required)}), drained
 * either wirelessly through {@link IWirelessGenerator#extractEnergy} (already pulled generically
 * by {@code NodeBlockEntity.tick} for any linked {@code IWirelessGenerator} -- confirmed before
 * writing this, no new wiring needed there) or locally via {@link #tryChargeStack}, the reverse of
 * {@code MetalFormerBlockEntity}/{@code ImagFusorBlockEntity}'s own {@code updateBatteryCharge()}
 * (those pull energy OUT of a held item into a machine; this pushes energy INTO one).
 * <p>
 * Unlike the original's own {@code TileGeneratorBase}, which is an abstract base directly
 * implementing {@code ITickable} and driving its own per-tick update, this port's subclasses each
 * define their own static {@code tick(Level, BlockPos, BlockState, T)} method (the
 * {@code BlockEntityTicker} convention every machine in this project already follows) and call
 * {@link #updateGeneration()} from within it -- a shared base can't itself be the ticker target
 * since {@code createTickerHelper} matches on the exact {@link BlockEntityType}.
 */
public abstract class GeneratorBlockEntity extends BlockEntity implements IWirelessGenerator {

    private final double bufferSize;
    private final double bandwidth;
    private double energy;

    protected GeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, double bufferSize, double bandwidth) {
        super(type, pos, state);
        this.bufferSize = bufferSize;
        this.bandwidth = bandwidth;
    }

    public double getEnergy() {
        return energy;
    }

    public double getBufferSize() {
        return bufferSize;
    }

    public double getBandwidth() {
        return bandwidth;
    }

    /** How much energy this generator can produce right now given {@code required} headroom --
     *  each subclass's own real formula (liquid-drain rate for Phase Gen, daylight/rain for Solar). */
    protected abstract double getGeneration(double required);

    /** Call once per server tick from the subclass's own {@code tick()}. Matches
     *  {@code TileGeneratorBase.update()}'s buffer top-up exactly, including only calling
     *  {@link #getGeneration(double)} when there's headroom (the original still calls it
     *  unconditionally with a possibly-zero/negative {@code required}, but every real
     *  implementation just returns 0 for that case -- skipping the call is behaviorally identical
     *  and avoids a formula evaluation every tick once the buffer is full).
     *  @return the amount generated this tick, for subclasses that want to display a live rate. */
    protected final double updateGeneration() {
        double required = bufferSize - energy;
        double generated = required > 0 ? getGeneration(required) : 0;
        if (generated > 0) {
            energy = Math.min(bufferSize, energy + generated);
            setChanged();
        }
        return generated;
    }

    /** Matches {@code TileGeneratorBase.tryChargeStack}: charges an item's energy capability from
     *  the buffer, capped by {@link #bandwidth}. @return whether any energy was actually given. */
    protected final boolean tryChargeStack(ItemStack stack) {
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canReceive()) {
            return false;
        }
        int give = (int) Math.min(energy, bandwidth);
        if (give <= 0) {
            return false;
        }
        int accepted = storage.receiveEnergy(give, false);
        if (accepted > 0) {
            energy -= accepted;
            setChanged();
            return true;
        }
        return false;
    }

    @Override
    public double extractEnergy(double maxAmount) {
        double extracted = Math.min(maxAmount, energy);
        if (extracted > 0) {
            energy -= extracted;
            setChanged();
        }
        return extracted;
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
}
