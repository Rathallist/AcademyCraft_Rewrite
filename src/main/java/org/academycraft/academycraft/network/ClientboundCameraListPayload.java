package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> player: the Cameras app list (same order as the player's links). */
public record ClientboundCameraListPayload(List<Entry> entries) implements CustomPacketPayload {

    /** A linked camera: its name ("" = default), where it is, whether it can be watched now, whether it was hacked. */
    public record Entry(String name, int x, int y, int z, String dimension, boolean online, boolean hacked) {
        static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(128), Entry::name,
                ByteBufCodecs.VAR_INT, Entry::x,
                ByteBufCodecs.VAR_INT, Entry::y,
                ByteBufCodecs.VAR_INT, Entry::z,
                ByteBufCodecs.stringUtf8(128), Entry::dimension,
                ByteBufCodecs.VAR_INT, e -> (e.online() ? 1 : 0) | (e.hacked() ? 2 : 0),
                (n, x, y, z, d, f) -> new Entry(n, x, y, z, d, (f & 1) != 0, (f & 2) != 0));
    }

    public static final Type<ClientboundCameraListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "camera_list"));

    public static final StreamCodec<ByteBuf, ClientboundCameraListPayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(64)), ClientboundCameraListPayload::entries,
            ClientboundCameraListPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
