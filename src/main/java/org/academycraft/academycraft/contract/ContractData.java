package org.academycraft.academycraft.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A player's Contract app state (Phase 4): virtual credit balance (user decision: money = virtual balance),
 * linked city networks (linked at a city's Network Terminal), active missions, and the board offers already taken
 * (so a daily offer can't be accepted twice). Persisted, synced, kept on death.
 */
public final class ContractData {

    public static final int MAX_ACTIVE = 3;

    /** A city whose network this player linked at its terminal. */
    public record LinkedCity(long id, int x, int y, int z) {
        static final Codec<LinkedCity> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("id").forGetter(LinkedCity::id),
                Codec.INT.fieldOf("x").forGetter(LinkedCity::x),
                Codec.INT.fieldOf("y").forGetter(LinkedCity::y),
                Codec.INT.fieldOf("z").forGetter(LinkedCity::z)
        ).apply(i, LinkedCity::new));
        static final StreamCodec<ByteBuf, LinkedCity> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, LinkedCity::id, ByteBufCodecs.INT, LinkedCity::x,
                ByteBufCodecs.INT, LinkedCity::y, ByteBufCodecs.INT, LinkedCity::z, LinkedCity::new);
    }

    /** One Bank-app history line: amount (+/-), a lang key + one argument (e.g. the mission type key), game time. */
    public record Transaction(long amount, String key, String arg, long time) {
        static final Codec<Transaction> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("a").forGetter(Transaction::amount),
                Codec.STRING.fieldOf("k").forGetter(Transaction::key),
                Codec.STRING.optionalFieldOf("x", "").forGetter(Transaction::arg),
                Codec.LONG.fieldOf("t").forGetter(Transaction::time)
        ).apply(i, Transaction::new));
        static final StreamCodec<ByteBuf, Transaction> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, Transaction::amount, ByteBufCodecs.STRING_UTF8, Transaction::key,
                ByteBufCodecs.STRING_UTF8, Transaction::arg, ByteBufCodecs.VAR_LONG, Transaction::time, Transaction::new);
    }

    public static final int MAX_HISTORY = 50;

    public static final Codec<ContractData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.optionalFieldOf("credits", 0L).forGetter(d -> d.credits),
            LinkedCity.CODEC.listOf().optionalFieldOf("cities", List.of()).forGetter(d -> List.copyOf(d.cities.values())),
            Mission.CODEC.listOf().optionalFieldOf("missions", List.of()).forGetter(d -> d.missions),
            Codec.LONG.listOf().optionalFieldOf("taken", List.of()).forGetter(d -> List.copyOf(d.taken)),
            Codec.INT.optionalFieldOf("completed", 0).forGetter(d -> d.completed),
            Transaction.CODEC.listOf().optionalFieldOf("history", List.of()).forGetter(d -> d.history)
    ).apply(i, ContractData::new));

    public static final StreamCodec<ByteBuf, ContractData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, d -> d.credits,
            LinkedCity.STREAM_CODEC.apply(ByteBufCodecs.list()), d -> List.copyOf(d.cities.values()),
            Mission.STREAM_CODEC.apply(ByteBufCodecs.list()), d -> d.missions,
            ByteBufCodecs.VAR_INT, d -> d.completed,
            Transaction.STREAM_CODEC.apply(ByteBufCodecs.list()), d -> d.history,
            (credits, cities, missions, completed, history) -> new ContractData(credits, cities, missions, List.of(), completed, history));

    private long credits;
    private final Map<Long, LinkedCity> cities = new LinkedHashMap<>();
    private final List<Mission> missions = new ArrayList<>();
    private final Set<Long> taken = new HashSet<>();
    private int completed;
    /** Newest first. */
    private final List<Transaction> history = new ArrayList<>();

    public ContractData() {
    }

    private ContractData(long credits, List<LinkedCity> cities, List<Mission> missions, List<Long> taken, int completed,
                         List<Transaction> history) {
        this.history.addAll(history);
        this.credits = credits;
        cities.forEach(c -> this.cities.put(c.id(), c));
        this.missions.addAll(missions);
        this.taken.addAll(taken);
        this.completed = completed;
    }

    public long credits() {
        return credits;
    }

    /** Changes the balance and records it in the Bank history. */
    public void addCredits(long amount, String key, String arg, long gameTime) {
        credits = credits + amount; // may go negative: DEBT (unpaid Reformatory fine)
        history.add(0, new Transaction(amount, key, arg, gameTime));
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
    }

    public List<Transaction> history() {
        return List.copyOf(history);
    }

    public List<LinkedCity> cities() {
        return List.copyOf(cities.values());
    }

    public boolean isLinked(long cityId) {
        return cities.containsKey(cityId);
    }

    public boolean link(LinkedCity city) {
        return cities.put(city.id(), city) == null;
    }

    public List<Mission> missions() {
        return List.copyOf(missions);
    }

    public Mission mission(UUID id) {
        return missions.stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
    }

    public void addMission(Mission m) {
        missions.add(m);
    }

    public void replace(Mission m) {
        missions.replaceAll(old -> old.id().equals(m.id()) ? m : old);
    }

    public void remove(UUID id) {
        missions.removeIf(m -> m.id().equals(id));
    }

    public boolean isTaken(long offerId) {
        return taken.contains(offerId);
    }

    /** Remember a taken offer; old days' ids are pruned (offers are per day). */
    public void markTaken(long offerId, long day) {
        if (taken.size() > 64) {
            taken.clear();
        }
        taken.add(offerId);
    }

    public int completed() {
        return completed;
    }

    public void countCompleted() {
        completed++;
    }

    /** Canon touch: Academy City has 23 school districts. */
    public static String districtName(long cityId) {
        return "District " + (Math.floorMod(cityId * 0x9E3779B97F4A7C15L, 23) + 1);
    }
}
