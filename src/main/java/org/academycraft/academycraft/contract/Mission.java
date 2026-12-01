package org.academycraft.academycraft.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One accepted mission. {@code target} = target chunk (packed {@link net.minecraft.world.level.ChunkPos#toLong}) for
 * DELIVER (destination city) and CLEAR_SEMI (the semi-ruin); 0 otherwise. Immutable: progress updates make a copy.
 */
public record Mission(UUID id, Type type, Rank tier, long city, int needed, int progress, long target,
                      int targetX, int targetZ, int credits, int reputation) {

    public enum Type {
        DESTROY_ROBOTS, RETRIEVE, DELIVER, CLEAR_SEMI;

        public String langKey() {
            return "contract.academycraft.type." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final Codec<Mission> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Mission::id),
            Codec.STRING.xmap(Type::valueOf, Type::name).fieldOf("type").forGetter(Mission::type),
            Codec.STRING.xmap(Rank::valueOf, Rank::name).fieldOf("tier").forGetter(Mission::tier),
            Codec.LONG.fieldOf("city").forGetter(Mission::city),
            Codec.INT.fieldOf("needed").forGetter(Mission::needed),
            Codec.INT.fieldOf("progress").forGetter(Mission::progress),
            Codec.LONG.optionalFieldOf("target", 0L).forGetter(Mission::target),
            Codec.INT.optionalFieldOf("tx", 0).forGetter(Mission::targetX),
            Codec.INT.optionalFieldOf("tz", 0).forGetter(Mission::targetZ),
            Codec.INT.fieldOf("credits").forGetter(Mission::credits),
            Codec.INT.fieldOf("rep").forGetter(Mission::reputation)
    ).apply(i, Mission::new));

    public static final StreamCodec<ByteBuf, Mission> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public Mission decode(ByteBuf buf) {
            return new Mission(UUIDUtil.STREAM_CODEC.decode(buf), Type.values()[ByteBufCodecs.VAR_INT.decode(buf)],
                    Rank.values()[ByteBufCodecs.VAR_INT.decode(buf)], ByteBufCodecs.VAR_LONG.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf),
                    ByteBufCodecs.INT.decode(buf), ByteBufCodecs.INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, Mission m) {
            UUIDUtil.STREAM_CODEC.encode(buf, m.id());
            ByteBufCodecs.VAR_INT.encode(buf, m.type().ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, m.tier().ordinal());
            ByteBufCodecs.VAR_LONG.encode(buf, m.city());
            ByteBufCodecs.VAR_INT.encode(buf, m.needed());
            ByteBufCodecs.VAR_INT.encode(buf, m.progress());
            ByteBufCodecs.VAR_LONG.encode(buf, m.target());
            ByteBufCodecs.INT.encode(buf, m.targetX());
            ByteBufCodecs.INT.encode(buf, m.targetZ());
            ByteBufCodecs.VAR_INT.encode(buf, m.credits());
            ByteBufCodecs.VAR_INT.encode(buf, m.reputation());
        }
    };

    public boolean isDone() {
        return progress >= needed;
    }

    public Mission withProgress(int p) {
        return new Mission(id, type, tier, city, needed, Math.min(p, needed), target, targetX, targetZ, credits, reputation);
    }
}
