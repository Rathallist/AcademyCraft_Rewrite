package org.academycraft.academycraft.recipe;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Which operation the Metal Former performs on its input. Mirrors the original's
 * {@code cn.academy.block.tileentity.TileMetalFormer.Mode}.
 */
public enum MetalFormerMode {
    INCISE,
    ETCH,
    PLATE,
    REFINE;

    public static final Codec<MetalFormerMode> CODEC = Codec.STRING.xmap(MetalFormerMode::valueOf, MetalFormerMode::name);

    public static final StreamCodec<ByteBuf, MetalFormerMode> STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> MetalFormerMode.values()[i], MetalFormerMode::ordinal);

    public MetalFormerMode next() {
        MetalFormerMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public MetalFormerMode previous() {
        MetalFormerMode[] values = values();
        return values[(ordinal() - 1 + values.length) % values.length];
    }
}
