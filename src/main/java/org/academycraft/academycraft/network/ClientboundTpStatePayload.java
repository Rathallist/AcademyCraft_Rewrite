package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> player: Teleporter client state. {@link #FLASHING}: Flashing mode on ({@code value} 1) / off (0) --
 * W/A/S/D/Space become blink aims.
 */
public record ClientboundTpStatePayload(int kind, int value) implements CustomPacketPayload {

    public static final int FLASHING = 1;
    /** Asport: open the held map full screen ({@code value} = hand: 0 main, 1 off). */
    public static final int ASPORT_MAP = 2;
    /** Asport aiming started (1) / ended (0): the client draws the mark and streams the aimed spot. */
    public static final int ASPORT_AIM = 3;

    public static final Type<ClientboundTpStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp_state"));

    public static final StreamCodec<ByteBuf, ClientboundTpStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundTpStatePayload::kind,
            ByteBufCodecs.VAR_INT, ClientboundTpStatePayload::value,
            ClientboundTpStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
