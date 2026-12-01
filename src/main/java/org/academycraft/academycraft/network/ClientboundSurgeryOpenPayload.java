package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> player: open the surgery screen of surgeon {@code entityId}; {@code institute} = Affiliation ordinal, -1 = hospital. */
public record ClientboundSurgeryOpenPayload(int entityId, int institute) implements CustomPacketPayload {

    public static final Type<ClientboundSurgeryOpenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "surgery_open"));

    public static final StreamCodec<ByteBuf, ClientboundSurgeryOpenPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundSurgeryOpenPayload::entityId,
            ByteBufCodecs.VAR_INT, ClientboundSurgeryOpenPayload::institute,
            ClientboundSurgeryOpenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
