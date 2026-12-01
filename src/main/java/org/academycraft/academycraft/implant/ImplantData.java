package org.academycraft.academycraft.implant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Installed implants (attachment IMPLANT_DATA, synced, kept on death). Saved by slot/implant NAME. Also the time the
 * electronic implants come back online after an electric disruption (synced: the client hides the scanner).
 */
public final class ImplantData {

    public static final Codec<ImplantData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("installed", Map.of()).forGetter(ImplantData::names),
            Codec.LONG.optionalFieldOf("adrenal_ready", 0L).forGetter(d -> d.adrenalReadyAt)
    ).apply(i, ImplantData::fromNames));

    public static final StreamCodec<ByteBuf, ImplantData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), ImplantData::names,
            ByteBufCodecs.VAR_LONG, d -> d.disruptedUntil,
            (names, disrupted) -> {
                ImplantData d = fromNames(names, 0L);
                d.disruptedUntil = disrupted;
                return d;
            });

    private final EnumMap<ImplantSlot, Implant> installed = new EnumMap<>(ImplantSlot.class);
    private long disruptedUntil;
    private long adrenalReadyAt;

    public ImplantData() {
    }

    private static ImplantData fromNames(Map<String, String> names, long adrenal) {
        ImplantData d = new ImplantData();
        names.forEach((slot, imp) -> {
            Implant implant = Implant.byName(imp);
            try {
                ImplantSlot s = ImplantSlot.valueOf(slot);
                if (implant != null && implant.slot == s) {
                    d.installed.put(s, implant);
                }
            } catch (IllegalArgumentException ignored) {
                // unknown slot from a newer/older version: dropped
            }
        });
        d.adrenalReadyAt = adrenal;
        return d;
    }

    private Map<String, String> names() {
        Map<String, String> m = new HashMap<>();
        installed.forEach((s, i) -> m.put(s.name(), i.name()));
        return m;
    }

    @Nullable
    public Implant get(ImplantSlot slot) {
        return installed.get(slot);
    }

    public boolean has(Implant implant) {
        return installed.get(implant.slot) == implant;
    }

    public Map<ImplantSlot, Implant> installed() {
        return java.util.Collections.unmodifiableMap(installed);
    }

    public boolean isEmpty() {
        return installed.isEmpty();
    }

    public void install(Implant implant) {
        installed.put(implant.slot, implant);
    }

    @Nullable
    public Implant remove(ImplantSlot slot) {
        return installed.remove(slot);
    }

    public void clear() {
        installed.clear();
    }

    public int electronicCount() {
        return (int) installed.values().stream().filter(i -> i.electronic).count();
    }

    public boolean disrupted(long gameTime) {
        return gameTime < disruptedUntil;
    }

    public long disruptedUntil() {
        return disruptedUntil;
    }

    public void setDisruptedUntil(long t) {
        disruptedUntil = t;
    }

    public long adrenalReadyAt() {
        return adrenalReadyAt;
    }

    public void setAdrenalReadyAt(long t) {
        adrenalReadyAt = t;
    }

    /** Is {@code implant} installed and working right now (electronic ones go offline while disrupted)? */
    public boolean active(Implant implant, long gameTime) {
        return has(implant) && !(implant.electronic && disrupted(gameTime));
    }
}
