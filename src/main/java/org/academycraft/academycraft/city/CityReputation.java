package org.academycraft.academycraft.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A player's standing with Academy City (user design): BAD reputation is global (every city knows a criminal)
 * and drives the per-player {@link AlertCode}; GOOD reputation is per city (keyed by the city's structure start
 * chunk) and is earned in Phase 4 (missions). Persisted, kept on death, synced (only bad rep is needed client
 * side, for the alert HUD).
 */
public final class CityReputation {

    public static final Codec<CityReputation> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("bad", 0).forGetter(r -> r.bad),
            Codec.BOOL.optionalFieldOf("major", false).forGetter(r -> r.major),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("good", Map.of()).forGetter(r -> {
                Map<String, Integer> m = new HashMap<>();
                r.good.forEach((k, v) -> m.put(Long.toString(k), v));
                return m;
            })
    ).apply(i, (bad, major, good) -> {
        CityReputation r = new CityReputation();
        r.bad = bad;
        r.major = major;
        good.forEach((k, v) -> r.good.put(Long.parseLong(k), v));
        return r;
    }));

    /** Synced: bad reputation (alert HUD) + per-city good reputation (Contract app rank). */
    public static final StreamCodec<ByteBuf, CityReputation> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, r -> r.bad,
            ByteBufCodecs.BOOL, r -> r.major,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_LONG, ByteBufCodecs.VAR_INT), r -> new HashMap<>(r.good),
            (bad, major, good) -> {
                CityReputation r = new CityReputation();
                r.bad = bad;
                r.major = major;
                r.good.putAll(good);
                return r;
            });

    private int bad;
    /** A MAJOR crime on record (murder, destroying a security robot, stealing dangerous items, escaping): no halved sentence on surrender. */
    private boolean major;

    public boolean majorCrime() {
        return major;
    }

    public void markMajorCrime() {
        major = true;
    }

    public void clearMajorCrime() {
        major = false;
    }
    private final Map<Long, Integer> good = new HashMap<>();

    public int bad() {
        return bad;
    }

    public void setBad(int value) {
        bad = Math.max(0, value);
    }

    public AlertCode code() {
        return AlertCode.of(bad);
    }

    public int good(long cityId) {
        return good.getOrDefault(cityId, 0);
    }

    public void addGood(long cityId, int amount) {
        good.merge(cityId, amount, Integer::sum);
    }

    /** Best good reputation with any city -- drives the Network Terminal Security Rank. */
    public int bestGood() {
        return good.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }
}
