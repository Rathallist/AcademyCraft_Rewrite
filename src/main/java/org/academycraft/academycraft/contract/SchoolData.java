package org.academycraft.academycraft.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Academic ranks earned through school exams (user design 2026-12-01): one rank per SCHOOL (D..S, null = no exam
 * passed yet), kept when the player leaves so re-enrolling restores it. Separate from the reputation {@link Rank}.
 * Also the last {@link #MAX_HISTORY} exam attempts (School app). Persisted, synced, kept on death.
 */
public final class SchoolData {

    /**
     * One exam attempt (kept for the School app; newest first, at most {@link #MAX_HISTORY}). {@code course} = the
     * skill id of an ability course exam (Teleporter Theory...), "" for an academic rank exam.
     */
    public record Attempt(Affiliation school, Rank rank, int score, int total, boolean passed, long gameTime, String course) {

        static final Codec<Attempt> CODEC = RecordCodecBuilder.create(i -> i.group(
                enumCodec(Affiliation.class).fieldOf("school").forGetter(Attempt::school),
                enumCodec(Rank.class).fieldOf("rank").forGetter(Attempt::rank),
                Codec.INT.fieldOf("score").forGetter(Attempt::score),
                Codec.INT.fieldOf("total").forGetter(Attempt::total),
                Codec.BOOL.fieldOf("passed").forGetter(Attempt::passed),
                Codec.LONG.fieldOf("time").forGetter(Attempt::gameTime),
                Codec.STRING.optionalFieldOf("course", "").forGetter(Attempt::course)
        ).apply(i, Attempt::new));

        static final StreamCodec<ByteBuf, Attempt> STREAM_CODEC = StreamCodec.of((buf, a) -> {
            ByteBufCodecs.VAR_INT.encode(buf, a.school.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, a.rank.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, a.score);
            ByteBufCodecs.VAR_INT.encode(buf, a.total);
            ByteBufCodecs.BOOL.encode(buf, a.passed);
            ByteBufCodecs.VAR_LONG.encode(buf, a.gameTime);
            ByteBufCodecs.STRING_UTF8.encode(buf, a.course);
        }, buf -> new Attempt(Affiliation.values()[ByteBufCodecs.VAR_INT.decode(buf)], Rank.values()[ByteBufCodecs.VAR_INT.decode(buf)],
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.BOOL.decode(buf),
                ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

        public boolean isCourse() {
            return !course.isEmpty();
        }
    }

    public static final int MAX_HISTORY = 20;

    private static <E extends Enum<E>> Codec<E> enumCodec(Class<E> type) {
        return Codec.STRING.comapFlatMap(n -> {
            try {
                return com.mojang.serialization.DataResult.success(Enum.valueOf(type, n));
            } catch (IllegalArgumentException e) {
                return com.mojang.serialization.DataResult.error(() -> "Unknown " + type.getSimpleName() + " " + n);
            }
        }, Enum::name);
    }

    public static final Codec<SchoolData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("ranks", Map.of()).forGetter(d -> {
                Map<String, String> m = new HashMap<>();
                d.ranks.forEach((a, r) -> m.put(a.name(), r.name()));
                return m;
            }),
            // A bad history (removed school / rank) is dropped instead of failing the whole attachment.
            Attempt.CODEC.listOf().lenientOptionalFieldOf("history", List.of()).forGetter(d -> d.history)
    ).apply(i, (m, h) -> {
        SchoolData d = new SchoolData();
        m.forEach((school, rank) -> {
            try {
                Affiliation a = Affiliation.valueOf(school);
                if (a.kind == Affiliation.Kind.SCHOOL) {
                    d.ranks.put(a, Rank.valueOf(rank));
                }
            } catch (IllegalArgumentException ignored) {
                // removed school / rank: dropped
            }
        });
        h.stream().limit(MAX_HISTORY).forEach(d.history::add);
        return d;
    }));

    public static final StreamCodec<ByteBuf, SchoolData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_INT, ByteBufCodecs.VAR_INT), d -> {
                HashMap<Integer, Integer> m = new HashMap<>();
                d.ranks.forEach((a, r) -> m.put(a.ordinal(), r.ordinal()));
                return m;
            },
            Attempt.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_HISTORY)), d -> d.history,
            (m, h) -> {
                SchoolData d = new SchoolData();
                m.forEach((a, r) -> d.ranks.put(Affiliation.values()[a], Rank.values()[r]));
                d.history.addAll(h);
                return d;
            });

    private final EnumMap<Affiliation, Rank> ranks = new EnumMap<>(Affiliation.class);
    private final List<Attempt> history = new ArrayList<>();

    public List<Attempt> history() {
        return List.copyOf(history);
    }

    public void record(Attempt attempt) {
        history.add(0, attempt);
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
    }

    /** Academic rank at {@code school}, null when no exam was passed there. */
    @Nullable
    public Rank rank(@Nullable Affiliation school) {
        return school == null ? null : ranks.get(school);
    }

    /** The rank the next exam at {@code school} awards, null when already S. */
    @Nullable
    public Rank nextRank(Affiliation school) {
        Rank r = ranks.get(school);
        return r == null ? Rank.D : r == Rank.S ? null : r.next();
    }

    public void setRank(Affiliation school, @Nullable Rank rank) {
        if (rank == null) {
            ranks.remove(school);
        } else {
            ranks.put(school, rank);
        }
    }
}
