package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.energy.IWirelessGenerator;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileCatEngine} — the original's own infinite/no-fuel
 * test generator (2000 capacity, generates up to 500/tick unconditionally). Deliberately
 * uncraftable (no recipe registered), matching the original exactly — it's a debug/testing block
 * even in the source material.
 */
public class CatEngineBlockEntity extends BlockEntity implements IWirelessGenerator {

    public static final double CAPACITY = 2000;
    private static final double GENERATION_PER_TICK = 500;

    // Matches TileGeneratorBase.update()'s own updateTicker: broadcast the current draw rate to
    // nearby clients once a second rather than every tick.
    private static final int SYNC_INTERVAL = 20;

    private double energy;

    // Synced to the client — a snapshot of TileCatEngine.thisTickGen's exact original formula
    // (getGeneration(required) = min(required, 500), where required is the buffer's own headroom):
    // nonzero exactly while this generator is topping its buffer back up, i.e. while something is
    // actively draining it through extractEnergy(). Read by CatEngineBlockEntityRenderer to drive
    // the cat sprite's spin speed. A plain snapshot rather than an average, same as the original
    // (TileGeneratorBase broadcasts writeToNBT(), whatever thisTickGen happens to be that tick).
    private double generationRate;
    private int syncTicker = SYNC_INTERVAL;

    // Client-only intrusive render state, mutated exclusively by CatEngineBlockEntityRenderer —
    // mirrors the original TileCatEngine's own public `rotation`/`lastRender` fields, which the
    // TESR accumulated into every frame rather than recomputing from a pure function of time
    // (needed because the spin rate itself changes over time with generationRate).
    public double clientRotation;
    public long lastRenderMillis;

    public CatEngineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CAT_ENGINE.get(), pos, state);
    }

    public double getEnergy() {
        return energy;
    }

    public double getGenerationRate() {
        return generationRate;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, CatEngineBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }
        double headroom = CAPACITY - entity.energy;
        double generated = 0;
        if (headroom > 0) {
            generated = Math.min(GENERATION_PER_TICK, headroom);
            entity.energy += generated;
            entity.setChanged();
        }
        if (--entity.syncTicker <= 0) {
            entity.syncTicker = SYNC_INTERVAL;
            entity.generationRate = generated;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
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

    // getUpdateTag() defaults to an empty tag and BlockEntity's default getUpdatePacket() is null
    // -- without overriding both, generationRate never reaches a client that hasn't reloaded the
    // chunk, and the cat sprite would never spin (see CatEngineBlockEntityRenderer).
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putDouble("GenerationRate", generationRate);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (tag.contains("GenerationRate")) {
            generationRate = tag.getDouble("GenerationRate");
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
    }

    // The standalone update packet sent by getUpdatePacket() is applied client-side via
    // IBlockEntityExtension's default onDataPacket(), which calls loadWithComponents() ->
    // loadAdditional() -- NOT handleUpdateTag() (that path is only taken for the chunk's own
    // initial-load update tag). generationRate has to be read here too, or it silently never
    // reaches a client that was already standing nearby when the sync packet arrives.
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        if (tag.contains("GenerationRate")) {
            generationRate = tag.getDouble("GenerationRate");
        }
    }
}
