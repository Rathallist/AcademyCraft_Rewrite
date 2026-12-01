package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server -> caster: Threatening Teleport's target marker (the original's EntityMarker, only the caster sees it).
 * {@code targetId} >= 0: brackets around that entity; else a 0.5 box at (x, y, z). {@code flags}: {@link #THREAT} =
 * a creature is targeted (yellow), {@link #CLEAR} = remove the marker. Sent every tick while the key is held.
 */
public record ClientboundTpMarkerPayload(int targetId, double x, double y, double z, int flags) implements CustomPacketPayload {

    public static final int THREAT = 1, CLEAR = 2;
    /** Mark Teleport's ghost figure (original EntityTPMarking) at (x, y, z) = landing feet; {@link #AVAILABLE} = the
     *  jump is valid (white), else red. With {@link #CLEAR}: removes the mark only (not the threat marker). */
    public static final int MARK = 4, AVAILABLE = 8;
    /** Replace's LOCKED first target (a second, independent marker); with {@link #CLEAR}: removes only that one. */
    public static final int LOCK = 32;
    /** With MARK: Penetrate Teleport's mark -- the client sends mouse-wheel input while it's shown. */
    public static final int PENETRATE = 64;
    /** Matter Annihilation's cube: wireframe cube centred on (x, y, z), edge = {@code targetId} blocks. */
    public static final int CUBE = 128;
    /** With CUBE: fully charged (red); bits DECAY_SHIFT..+3 = how far it has broken down (0..15) before it fires. */
    public static final int READY = 256, DECAY_SHIFT = 9;
    /** Flesh Ripping's marker colours (original FRContextC): dark grey (74,74,74) / blood red (185,25,25) on a target. */
    public static final int RED = 1 << 13;

    public static final Type<ClientboundTpMarkerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp_marker"));

    public static final StreamCodec<ByteBuf, ClientboundTpMarkerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundTpMarkerPayload::targetId,
            ByteBufCodecs.DOUBLE, ClientboundTpMarkerPayload::x,
            ByteBufCodecs.DOUBLE, ClientboundTpMarkerPayload::y,
            ByteBufCodecs.DOUBLE, ClientboundTpMarkerPayload::z,
            ByteBufCodecs.VAR_INT, ClientboundTpMarkerPayload::flags,
            ClientboundTpMarkerPayload::new);

    public static ClientboundTpMarkerPayload clear() {
        return new ClientboundTpMarkerPayload(-1, 0, 0, 0, CLEAR);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
