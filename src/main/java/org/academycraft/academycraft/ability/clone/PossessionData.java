package org.academycraft.academycraft.ability.clone;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;

/**
 * Persisted player attachment holding the real body's state while the player controls a clone:
 * inventory, position/dimension/rotation, health, food, CP, plus the clone's saved NBT and the
 * vacant body's UUID. Persisted (not a static map) so a crash mid-possession loses nothing: on the
 * next login {@link PossessionManager} sees the stash and swaps back. Empty tag = not possessing.
 */
public final class PossessionData {

    public static final Codec<PossessionData> CODEC = CompoundTag.CODEC.xmap(PossessionData::new, d -> d.stash);

    private CompoundTag stash;

    public PossessionData() {
        this(new CompoundTag());
    }

    private PossessionData(CompoundTag stash) {
        this.stash = stash;
    }

    public boolean isActive() {
        return !stash.isEmpty();
    }

    @Nullable
    public CompoundTag getStash() {
        return isActive() ? stash : null;
    }

    void setStash(CompoundTag stash) {
        this.stash = stash;
    }

    void clear() {
        this.stash = new CompoundTag();
    }
}
