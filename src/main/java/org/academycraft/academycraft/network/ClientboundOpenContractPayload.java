package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> player: open the Contract app on {@code city}'s board (talking to a mission giver). */
public record ClientboundOpenContractPayload(long city) implements CustomPacketPayload {

    public static final Type<ClientboundOpenContractPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "open_contract"));

    public static final StreamCodec<ByteBuf, ClientboundOpenContractPayload> STREAM_CODEC =
            ByteBufCodecs.VAR_LONG.map(ClientboundOpenContractPayload::new, ClientboundOpenContractPayload::city);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
