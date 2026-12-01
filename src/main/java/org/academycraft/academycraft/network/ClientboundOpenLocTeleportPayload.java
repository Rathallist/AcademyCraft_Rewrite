package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> player: open Location Teleport's spot picker (the spots themselves are the synced LOC_TELEPORT_DATA). */
public record ClientboundOpenLocTeleportPayload() implements CustomPacketPayload {

    public static final Type<ClientboundOpenLocTeleportPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "open_loc_teleport"));

    public static final StreamCodec<ByteBuf, ClientboundOpenLocTeleportPayload> STREAM_CODEC =
            StreamCodec.unit(new ClientboundOpenLocTeleportPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
