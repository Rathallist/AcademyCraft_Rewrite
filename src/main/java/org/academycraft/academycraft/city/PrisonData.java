package org.academycraft.academycraft.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * A player's Reformatory state: serving a sentence (remaining ticks, counted only while online), the cell and the
 * Reformatory it's in, and the confiscated items to hand back on release (whatever wasn't seized to pay the fine).
 * Persisted + kept on death; only the "imprisoned / remaining" part is synced (HUD countdown).
 */
public final class PrisonData {

    public static final Codec<PrisonData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("in", false).forGetter(d -> d.imprisoned),
            Codec.INT.optionalFieldOf("left", 0).forGetter(d -> d.remaining),
            Codec.LONG.optionalFieldOf("cell", 0L).forGetter(d -> d.cell),
            Codec.LONG.optionalFieldOf("origin", 0L).forGetter(d -> d.origin),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(d -> d.held)
    ).apply(i, (in, left, cell, origin, items) -> {
        PrisonData d = new PrisonData();
        d.imprisoned = in;
        d.remaining = left;
        d.cell = cell;
        d.origin = origin;
        d.held.addAll(items);
        return d;
    }));

    public static final StreamCodec<ByteBuf, PrisonData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, d -> d.imprisoned, ByteBufCodecs.VAR_INT, d -> d.remaining,
            (in, left) -> {
                PrisonData d = new PrisonData();
                d.imprisoned = in;
                d.remaining = left;
                return d;
            });

    private boolean imprisoned;
    private int remaining;
    private long cell;
    private long origin;
    private final List<ItemStack> held = new ArrayList<>();

    public boolean imprisoned() {
        return imprisoned;
    }

    public int remaining() {
        return remaining;
    }

    public BlockPos cell() {
        return BlockPos.of(cell);
    }

    /** The Reformatory lot origin (road corner, street level). */
    public BlockPos origin() {
        return BlockPos.of(origin);
    }

    public List<ItemStack> held() {
        return held;
    }

    void imprison(int ticks, BlockPos cellPos, BlockPos reformatory, List<ItemStack> keep) {
        imprisoned = true;
        remaining = ticks;
        cell = cellPos.asLong();
        origin = reformatory.asLong();
        held.clear();
        held.addAll(keep);
    }

    /** One tick served; true when the sentence is over. */
    boolean tickServed() {
        return --remaining <= 0;
    }

    void release() {
        imprisoned = false;
        remaining = 0;
        held.clear();
    }
}
