package org.academycraft.academycraft.ability.vanilla.teleporter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Location Teleport's saved spots (original {@code LocTeleportData}): name, dimension and position. Persisted,
 * synced (the picker screen shows distances and costs), kept on death.
 */
public final class LocTeleportData {

    public static final int MAX_LOCATIONS = 16, MAX_NAME = 16; // original: names cut to 16 chars

    public record Spot(String name, ResourceKey<Level> dimension, double x, double y, double z) {

        static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Spot::name),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dim").forGetter(Spot::dimension),
                Codec.DOUBLE.fieldOf("x").forGetter(Spot::x),
                Codec.DOUBLE.fieldOf("y").forGetter(Spot::y),
                Codec.DOUBLE.fieldOf("z").forGetter(Spot::z)
        ).apply(i, Spot::new));

        static final StreamCodec<ByteBuf, Spot> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(MAX_NAME * 4), Spot::name,
                ResourceLocation.STREAM_CODEC.map(r -> ResourceKey.create(Registries.DIMENSION, r), ResourceKey::location), Spot::dimension,
                ByteBufCodecs.DOUBLE, Spot::x,
                ByteBufCodecs.DOUBLE, Spot::y,
                ByteBufCodecs.DOUBLE, Spot::z,
                Spot::new);

        public Vec3 pos() {
            return new Vec3(x, y, z);
        }
    }

    public static final Codec<LocTeleportData> CODEC = Spot.CODEC.listOf().xmap(LocTeleportData::new, d -> d.spots);
    public static final StreamCodec<ByteBuf, LocTeleportData> STREAM_CODEC = Spot.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LOCATIONS))
            .map(LocTeleportData::new, d -> d.spots);

    private final List<Spot> spots = new ArrayList<>();

    public LocTeleportData() {
    }

    private LocTeleportData(List<Spot> list) {
        list.stream().limit(MAX_LOCATIONS).forEach(spots::add);
    }

    public List<Spot> spots() {
        return List.copyOf(spots);
    }

    public boolean add(Spot spot) {
        if (spots.size() >= MAX_LOCATIONS) {
            return false;
        }
        spots.add(spot);
        return true;
    }

    public void remove(int index) {
        if (index >= 0 && index < spots.size()) {
            spots.remove(index);
        }
    }
}
