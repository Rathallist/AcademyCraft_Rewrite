package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> player: Asport's camera remote view. Non-empty {@code cameraIds}: enter (or refresh) the view through
 * these linked cameras (entity ids, all loaded on your client); empty: leave the view.
 */
public record ClientboundAsportCamerasPayload(List<Integer> cameraIds) implements CustomPacketPayload {

    public static final Type<ClientboundAsportCamerasPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "asport_cameras"));

    public static final StreamCodec<ByteBuf, ClientboundAsportCamerasPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), ClientboundAsportCamerasPayload::cameraIds,
            ClientboundAsportCamerasPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
