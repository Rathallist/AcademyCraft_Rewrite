package org.academycraft.academycraft.ability.vanilla.vecmanip;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Vector Manipulation state (attachment ModAttachments.VECMANIP_DATA): analysis progress 0..1 per {@link VectorKind}
 * (saved, synced, kept on death like abilities; reset with the category), and the toggles the client needs too
 * (Deviation on, Redirection on, Tactile Telekinesis on -- the client handles the super jump / dash input).
 */
public final class VecManipData {

    private final EnumMap<VectorKind, Float> progress = new EnumMap<>(VectorKind.class);
    private boolean deviation, tactile, redirection;

    public static final Codec<VecManipData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("analysis", Map.of()).forGetter(VecManipData::progressByName),
            Codec.BOOL.optionalFieldOf("deviation", false).forGetter(d -> d.deviation),
            Codec.BOOL.optionalFieldOf("tactile", false).forGetter(d -> d.tactile),
            Codec.BOOL.optionalFieldOf("redirection", false).forGetter(d -> d.redirection)
    ).apply(i, (m, dev, tac, red) -> {
        VecManipData d = new VecManipData();
        m.forEach((k, v) -> {
            VectorKind kind = VectorKind.byName(k); // old MELEE / BULLET map onto their new kinds; unknown = dropped
            if (kind != null) {
                d.progress.merge(kind, Math.max(0f, Math.min(1f, v)), Math::max);
            }
        });
        d.deviation = dev;
        d.tactile = tac;
        d.redirection = red;
        return d;
    }));

    public static final StreamCodec<ByteBuf, VecManipData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.FLOAT), VecManipData::progressByName,
            ByteBufCodecs.BOOL, d -> d.deviation,
            ByteBufCodecs.BOOL, d -> d.tactile,
            ByteBufCodecs.BOOL, d -> d.redirection,
            (m, dev, tac, red) -> {
                VecManipData d = new VecManipData();
                m.forEach((k, v) -> {
                    VectorKind kind = VectorKind.byName(k);
                    if (kind != null) {
                        d.progress.put(kind, v);
                    }
                });
                d.deviation = dev;
                d.tactile = tac;
                d.redirection = red;
                return d;
            });

    private Map<String, Float> progressByName() {
        Map<String, Float> m = new HashMap<>();
        progress.forEach((k, v) -> m.put(k.name(), v));
        return m;
    }

    public float progress(VectorKind kind) {
        return progress.getOrDefault(kind, 0f);
    }

    public boolean fullyAnalysed(VectorKind kind) {
        return progress(kind) >= 1f;
    }

    /** Adds analysis; returns the new value. */
    public float add(VectorKind kind, float amount) {
        float v = Math.min(1f, progress(kind) + amount);
        progress.put(kind, v);
        return v;
    }

    public void set(VectorKind kind, float value) {
        progress.put(kind, Math.max(0f, Math.min(1f, value)));
    }

    public void clear() {
        progress.clear();
        deviation = false;
        tactile = false;
        redirection = false;
    }

    /**
     * Average analysis over every kind, 0..1 -- what makes the other skills cheaper. SPACE (level-5 only, folded
     * Teleporter damage) is left out so adding it didn't make everyone's skills dearer.
     */
    public float overall() {
        float sum = 0;
        int n = 0;
        for (VectorKind k : VectorKind.values()) {
            if (k == VectorKind.SPACE) {
                continue;
            }
            sum += progress(k);
            n++;
        }
        return sum / n;
    }

    public boolean deviation() {
        return deviation;
    }

    public void setDeviation(boolean on) {
        deviation = on;
    }

    public boolean tactile() {
        return tactile;
    }

    public void setTactile(boolean on) {
        tactile = on;
    }

    public boolean redirection() {
        return redirection;
    }

    public void setRedirection(boolean on) {
        redirection = on;
    }
}
