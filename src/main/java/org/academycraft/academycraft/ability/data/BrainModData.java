package org.academycraft.academycraft.ability.data;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Brain Modding tuning (which modules are enabled), persisted, synced (the client needs it for the FOV
 * widening / awareness outlines and the tuning screen), kept on death. A bitmask of {@link Module}s; all
 * on by default.
 */
public final class BrainModData {

    public enum Module {
        PAIN_REDUCTION, WIDER_FOV, FAST_COOLDOWN, OVERLOAD_TOLERANCE;

        public int bit() {
            return 1 << ordinal();
        }

        public String langKey() {
            return "gui.academycraft.brain_modding.module." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final int ALL = (1 << Module.values().length) - 1;

    public static final Codec<BrainModData> CODEC = Codec.INT.xmap(BrainModData::new, BrainModData::getMask);
    public static final StreamCodec<ByteBuf, BrainModData> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(BrainModData::new, BrainModData::getMask);

    private int mask;

    public BrainModData() {
        this(ALL);
    }

    public BrainModData(int mask) {
        this.mask = mask & ALL;
    }

    public int getMask() {
        return mask;
    }

    public void setMask(int mask) {
        this.mask = mask & ALL;
    }

    public boolean has(Module module) {
        return (mask & module.bit()) != 0;
    }

    public int count() {
        return Integer.bitCount(mask);
    }
}
